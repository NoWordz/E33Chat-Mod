"""Publish verified GitHub Release JARs and English notes to CurseForge or Modrinth."""
import argparse
from dataclasses import dataclass
from hashlib import file_digest
import json
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
from time import monotonic, sleep
import tomllib
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from zipfile import ZipFile

# Adapted from NoWordz/AtomChat-Mod tools/publish_curseforge.py (MIT, 2026 E33EPUS).
ROOT = Path(__file__).resolve().parents[1]
PROPS = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text(encoding="utf8").splitlines()
             if "=" in line and not line.startswith("#"))
VERSION = PROPS["mod_version"]
CF = int(PROPS["curseforge_project_id"])
MR = PROPS["modrinth_project_id"]
REQUIRED_PROJECTS = {"fabric-api": 306612}
AUTHOR_API = "https://minecraft.curseforge.com/api"
PUBLIC_SITE = "https://www.curseforge.com"
PUBLIC_API = f"{PUBLIC_SITE}/api/v1/mods"
MODRINTH_API = "https://api.modrinth.com/v2"
TAG = re.compile(r"v\d+\.\d+\.\d+(?:-[\w.]+(?:-[\w.]+)*)?", re.ASCII)


@dataclass(frozen=True)
class Asset:
    mod: str
    tag: str
    name: str
    loader: str
    minecraft: str
    digest: str | None

    @property
    def target(self):
        return f"{self.minecraft}-{self.loader.lower()}"


def metadata(asset, path, changelog):
    with ZipFile(path) as jar:
        if asset.loader == "Fabric":
            descriptor = json.loads(jar.read("fabric.mod.json"))
            mod = descriptor
            dependencies = descriptor.get("depends", {})
            required = set(dependencies)
            if not {"fabricloader", "fabric-api"} <= required:
                raise ValueError("Missing Fabric dependencies")
            if descriptor.get("environment") == "server":
                raise ValueError(f"{asset.name} is a server-only JAR")
            minecraft = dependencies.get("minecraft", "")
        else:
            filename = "neoforge.mods.toml" if asset.loader == "NeoForge" else "mods.toml"
            descriptor = tomllib.loads(jar.read(f"META-INF/{filename}").decode("utf-8"))
            mod = next((entry for entry in descriptor["mods"] if entry["modId"] == asset.mod), {})
            dependencies = {entry["modId"]: entry
                            for entry in descriptor.get("dependencies", {}).get(asset.mod, [])}
            if asset.loader.lower() not in dependencies:
                raise ValueError(f"{asset.name} does not declare {asset.loader}")
            required = {name for name, entry in dependencies.items()
                        if entry.get("mandatory") is True or entry.get("type") == "required"}
            minecraft = dependencies.get("minecraft", {}).get("versionRange", "")
        if mod.get("id", mod.get("modId")) != asset.mod or mod.get("version") != asset.tag[1:]:
            raise ValueError(f"JAR project/version does not match {asset.name}")
        if not any(v == asset.minecraft for v in re.findall(r"\d+(?:\.\d+)+", str(minecraft))):
            raise ValueError(f"JAR Minecraft version does not match {asset.name}")

    versions = [asset.minecraft, asset.loader, "Client"]
    if (asset.loader != "Fabric" or descriptor.get("environment") != "client"):
        versions.append("Server")
    relations = [{"slug": slug, "projectID": project, "type": "requiredDependency"}
                 for slug, project in REQUIRED_PROJECTS.items() if slug in required]
    return {
        "displayName": f"{asset.loader}-{asset.tag}",
        "releaseType": "release",
        "gameVersionNames": versions,
        "relations": {"projects": relations},
        "changelog": changelog,
        "changelogType": "markdown",
    }


def version_ids(names, types, versions):
    categories = {item["id"]: item["slug"] for item in types}
    minecraft, _, *environment = names
    minecraft_type = "minecraft-" + "-".join(minecraft.split(".")[:2])
    slugs = [minecraft_type, "modloader", *("environment" for _ in environment)]
    ids = []
    for name, slug in zip(names, slugs, strict=True):
        matches = [item["id"] for item in versions
                   if item["name"] == name and categories.get(item["gameVersionTypeID"]) == slug]
        if len(matches) != 1:
            raise ValueError(f"CurseForge version category {slug!r} has no unique match for {name!r}")
        ids.append(matches[0])
    return ids


def fetch_json(url, token=None, *, user_agent="E33Chat-CurseForge-Publisher/1.0"):
    request = Request(url, headers={"User-Agent": user_agent})
    if token:
        request.add_unredirected_header("X-Api-Token", token)
    with urlopen(request, timeout=30) as response:
        return json.load(response)


def public_files(project):
    page = 0
    seen = 0
    while True:
        response = fetch_json(f"{PUBLIC_API}/{project}/files?pageIndex={page}&pageSize=50")
        records = response["data"]
        yield from records
        page += 1
        seen += len(records)
        if not records or seen >= response["pagination"]["totalCount"]:
            return


def check_public_file(project, path, digest, payload, record, *, check_bytes):
    if (record["fileName"] != path.name or record["displayName"] != payload["displayName"]
            or record["releaseType"] != 1
            or not set(payload["gameVersionNames"]).issubset(record["gameVersions"])):
        raise ValueError(f"CurseForge file {record['id']} has different metadata for {path.name}")
    relation_url = f"{PUBLIC_API}/{project}/files/{record['id']}/dependencies"
    relations = fetch_json(relation_url)["data"]
    required = {entry["id"] for entry in relations if entry["type"] == "RequiredDependency"}
    expected = {entry["projectID"] for entry in payload["relations"]["projects"]}
    if expected != required:
        raise ValueError(f"CurseForge file {record['id']} has different required dependencies for {path.name}")
    if check_bytes:
        url = f"{PUBLIC_API}/{project}/files/{record['id']}/download"
        with urlopen(url, timeout=60) as response:
            existing_digest = file_digest(response, "sha256").hexdigest()
        if digest != existing_digest:
            raise ValueError(f"CurseForge file {record['id']} has different bytes for {path.name}")


class UploadRejected(ValueError):
    """The server returned a client error before accepting the file."""


def upload(project, path, payload, token):
    # Keep the credential out of process arguments and restrict the POST to the author endpoint.
    curl_config = f"header = {json.dumps('X-Api-Token: ' + token)}\n"
    metadata_file = path.parent / "curseforge-metadata.json"
    metadata_file.write_text(json.dumps(payload, separators=(",", ":")), encoding="utf-8")
    result = subprocess.run([
        "curl", "--silent", "--show-error", "--max-time", "240",
        "--config", "-", "--write-out", "\n%{http_code}",
        "--form", f'metadata=<"{metadata_file}";type=application/json',
        "--form", f'file=@"{path}";type=application/java-archive',
        f"{AUTHOR_API}/projects/{project}/upload-file",
    ], input=curl_config, encoding="utf-8", capture_output=True, check=False)
    if result.returncode:
        raise ValueError(f"Upload result unknown for {path.name}. Check CurseForge before retrying (curl {result.returncode})")
    body, _, status = result.stdout.rpartition("\n")
    try:
        data = json.loads(body)
    except json.JSONDecodeError:
        data = {}
    if status not in {"200", "201"} or not isinstance(data, dict) or not isinstance(data.get("id"), int):
        error = data.get("errorMessage", "") if isinstance(data, dict) else ""
        message = f"CurseForge upload failed for {path.name} (HTTP {status}) {error}"
        if status.isdigit() and 400 <= int(status) < 500:
            raise UploadRejected(message.replace(token, "[redacted]"))
        raise ValueError((message + ". Check the upload status before retrying.").replace(token, "[redacted]"))
    return data["id"]


def report(message):
    print(message, flush=True)
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(summary, "a", encoding="utf-8") as output:
            print(message, file=output)


def file_link(asset, file_id):
    return f"[{asset.name}]({PUBLIC_SITE}/minecraft/mc-mods/{asset.mod}/files/{file_id})"


def save_receipt(receipt, submitted):
    if receipt:
        update = receipt.with_suffix(".tmp")
        update.write_text(json.dumps(submitted, indent=2) + "\n", encoding="utf-8")
        update.replace(receipt)


def publish(plans, token, wait_seconds, receipt):
    submitted = json.loads(receipt.read_text(encoding="utf-8")) if receipt and receipt.exists() else {}
    types = fetch_json(f"{AUTHOR_API}/game/version-types", token)
    versions = fetch_json(f"{AUTHOR_API}/game/versions", token)
    files = {}
    for mod in dict.fromkeys(asset.mod for asset, *_ in plans):
        project = CF
        files[mod] = {item["fileName"]: item for item in public_files(project)}

    pending = []
    prepared = []
    for asset, path, digest, payload in plans:
        project = CF
        ids = version_ids(payload["gameVersionNames"], types, versions)
        key = f"{project}/{path.name}"
        if record := files[asset.mod].get(path.name):
            check_public_file(project, path, digest, payload, record, check_bytes=True)
            report(f"- Already public: {file_link(asset, record['id'])}")
        elif previous := submitted.get(key):
            if previous["sha256"] != digest:
                raise ValueError(f"GitHub asset changed after CurseForge submission: {path.name}")
            if previous["id"] is None:
                raise ValueError(f"The previous upload outcome for {path.name} is unknown. "
                                 "Check the CurseForge dashboard before resubmitting.")
            pending.append((asset, path, digest, payload, project, previous["id"]))
            report(f"- Previously submitted: {file_link(asset, previous['id'])}")
        else:
            body = {**payload, "gameVersions": ids}
            del body["gameVersionNames"]
            if not body["relations"]["projects"]:
                del body["relations"]
            prepared.append((asset, path, digest, payload, project, body))

    for asset, path, digest, payload, project, body in prepared:
        key = f"{project}/{path.name}"
        submitted[key] = {"id": None, "sha256": digest}
        save_receipt(receipt, submitted)
        try:
            file_id = upload(project, path, body, token)
        except UploadRejected:
            del submitted[key]
            save_receipt(receipt, submitted)
            raise
        submitted[key]["id"] = file_id
        save_receipt(receipt, submitted)
        report(f"- Submitted: {file_link(asset, file_id)}")
        pending.append((asset, path, digest, payload, project, file_id))

    deadline = monotonic() + wait_seconds
    while pending:
        remaining = []
        for asset, path, digest, payload, project, file_id in pending:
            try:
                record = fetch_json(f"{PUBLIC_API}/{project}/files/{file_id}")["data"]
            except HTTPError as error:
                if error.code != 404:
                    raise
                record = None
            if record is None:
                remaining.append((asset, path, digest, payload, project, file_id))
            else:
                check_public_file(project, path, digest, payload, record, check_bytes=True)
                report(f"- Public and metadata verified: {file_link(asset, file_id)}")
        pending = remaining
        delay = min(15, deadline - monotonic())
        if not pending or delay <= 0:
            break
        sleep(delay)
    for asset, _, _, _, _, file_id in pending:
        report(f"- Awaiting public visibility: {file_link(asset, file_id)}")
    if pending:
        report("\nCheck the listed file IDs for approval. Re-run this same workflow run to recheck submissions.")


def publish_modrinth(plans, token, receipt):
    submitted = json.loads(receipt.read_text(encoding="utf-8")) if receipt and receipt.exists() else {}
    public = fetch_json(f"{MODRINTH_API}/project/{MR}/version")
    for asset, path, digest, payload in plans:
        project_id = payload["project_id"]
        key = f"{project_id}/{path.name}"
        previous = submitted.get(key)
        matches = [row for row in public if any(f["filename"] == path.name for f in row["files"])
                   or (row["version_number"] == payload["version_number"] and
                       row["loaders"] == payload["loaders"] and row["game_versions"] == payload["game_versions"])]
        if len(matches) > 1:
            raise ValueError(f"Ambiguous Modrinth versions for {path.name}")
        if matches:
            previous = {"sha256": digest, "id": matches[0]["id"]}
        if previous:
            if previous["sha256"] != digest:
                raise ValueError(f"GitHub asset changed after Modrinth submission: {path.name}")
            version_id = previous["id"]
            if not version_id:
                raise ValueError(f"The previous Modrinth upload outcome for {path.name} is unknown. "
                                 "Check the project dashboard before retrying.")
            try:
                record = fetch_json(f"{MODRINTH_API}/version/{version_id}", user_agent="E33Chat-Mod-Publisher/1.0 (github.com/NoWordz/E33Chat-Mod)")
            except HTTPError as error:
                if error.code != 404:
                    raise
                report(f"- Previously submitted; Modrinth version {version_id} is not public yet: {asset.name}")
                continue
            expected = {
                "project_id": payload["project_id"],
                "name": payload["name"],
                "version_number": payload["version_number"],
                "version_type": payload["version_type"],
                "game_versions": payload["game_versions"],
                "loaders": payload["loaders"],
            }
            if any(record.get(key) != value for key, value in expected.items()):
                raise ValueError(f"Modrinth version {version_id} has different metadata for {path.name}")
            required = {d["project_id"] for d in record["dependencies"] if d["dependency_type"] == "required"}
            if required != {d["project_id"] for d in payload["dependencies"]}:
                raise ValueError(f"Modrinth dependencies differ for {path.name}")
            files = record.get("files")
            if not isinstance(files, list):
                raise ValueError(f"Modrinth version {version_id} has no verifiable file list for {path.name}")
            matching = [item for item in files if item.get("filename") == path.name]
            with path.open("rb") as stream:
                expected_sha512 = file_digest(stream, "sha512").hexdigest()
            if not any(item.get("hashes", {}).get("sha512") == expected_sha512 for item in matching):
                raise ValueError(f"Modrinth version {version_id} has different file bytes for {path.name}")
            report(f"- Already public: https://modrinth.com/mod/{project_id}/version/{version_id}")
            continue
        submitted[key] = {"id": None, "sha256": digest}
        save_receipt(receipt, submitted)
        boundary = "----E33ChatModrinthBoundary7MA4YWxkTrZu0gW"
        metadata_part = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        file_bytes = path.read_bytes()
        body = (
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"data\"\r\nContent-Type: application/json; charset=utf-8\r\n\r\n".encode()
            + metadata_part + f"\r\n--{boundary}\r\nContent-Disposition: form-data; name=\"{asset.name}\"; filename=\"{asset.name}\"\r\nContent-Type: application/java-archive\r\n\r\n".encode()
            + file_bytes + f"\r\n--{boundary}--\r\n".encode()
        )
        request = Request(f"{MODRINTH_API}/version", data=body, method="POST", headers={
            "User-Agent": "E33Chat-Mod-Publisher/1.0 (github.com/NoWordz/E33Chat-Mod)",
            "Content-Type": f"multipart/form-data; boundary={boundary}",
        })
        request.add_unredirected_header("Authorization", token)
        try:
            with urlopen(request, timeout=240) as response:
                result = json.load(response)
        except HTTPError as error:
            message = error.read().decode("utf-8", errors="replace").replace(token, "[redacted]")
            if 400 <= error.code < 500:
                submitted.pop(key, None)
                save_receipt(receipt, submitted)
                raise UploadRejected(f"Modrinth upload rejected for {path.name} (HTTP {error.code}): {message}") from error
            raise ValueError(f"Modrinth upload outcome unknown for {path.name} (HTTP {error.code}); check the project before retrying") from error
        except Exception as error:
            raise ValueError(f"Modrinth upload outcome unknown for {path.name} ({type(error).__name__}); check the project before retrying") from error
        version_id = result.get("id") if isinstance(result, dict) else None
        if not version_id:
            raise ValueError(f"Modrinth returned no version ID for {path.name}; check the project before retrying")
        submitted[key]["id"] = version_id
        save_receipt(receipt, submitted)
        report(f"- Submitted: https://modrinth.com/mod/{project_id}/version/{version_id}")


def english(body):
    parts = body.replace("\r\n", "\n").split("\n----\n")
    if len(parts) != 2 or not all(p.strip() for p in parts) or not re.search('[A-Za-z]', parts[1]):
        raise ValueError("Expected bilingual release notes separated by ----")
    return parts[1].strip()


def notes(tag):
    if not TAG.fullmatch(tag) or tag.split('-')[0] != 'v' + VERSION:
        raise ValueError(f"Tag {tag!r} does not match mod_version {VERSION}")
    text = (ROOT / 'RELEASE_NOTES.md').read_text(encoding='utf8')
    sections = re.findall(rf'(?ms)^## v{re.escape(VERSION)}\n(.*?)(?=^## |\Z)', text)
    if len(sections) != 1:
        raise ValueError('Expected one version section')
    english(sections[0])
    return sections[0].strip()


def plans(matrix, directory, body, digests=None, target='all'):
    changelog = english(body)
    expected = {m['jar'] for m in matrix if m['buildable']}
    if not expected or len(expected) != sum(m['buildable'] for m in matrix):
        raise ValueError('Empty or ambiguous distribution matrix')
    if digests is not None and set(digests) != expected:
        raise ValueError('Release JARs differ from matrix')
    if directory and {p.name for p in directory.glob('*.jar')} != expected:
        raise ValueError('Downloaded JARs differ from matrix')
    result = []
    for m in matrix:
        name = m['jar']
        if not m['buildable']:
            continue
        path = (directory or ROOT / m['project'] / 'build/libs') / name
        with path.open('rb') as stream:
            digest = file_digest(stream, 'sha256').hexdigest()
        if digests is not None and digests[name] != 'sha256:' + digest:
            raise ValueError(f'GitHub digest mismatch for {name}')
        asset = Asset('e33chat', 'v' + VERSION, name, m['loader'], m['minecraft'], digest)
        cf = metadata(asset, path, changelog)
        mr = dict(project_id=MR, name=cf['displayName'], version_number=VERSION,
                  version_type='release', changelog=changelog, game_versions=[asset.minecraft],
                  loaders=[asset.loader.lower()], featured=False, status='listed',
                  file_parts=[name], primary_file=name, environment='client_and_server',
                  dependencies=[dict(project_id='P7dR8mSH', dependency_type='required')]
                  if asset.loader == 'Fabric' else [])
        if target in ('all', m['target']):
            result.append((asset, path, digest, {'curseforge': cf, 'modrinth': mr}))
    if not result:
        raise ValueError(f'Unknown target {target}')
    return result


def release(tag, directory):
    repo = os.environ['GITHUB_REPOSITORY']
    data = json.loads(subprocess.check_output(['gh', 'api', f'repos/{repo}/releases/tags/{tag}']))
    if data['tag_name'] != tag or data['draft'] or data['prerelease'] or '-' in tag:
        raise ValueError('Only stable published releases can go to stores')
    english(data['body'])
    digests = {a['name']: a['digest'] for a in data['assets'] if a['name'].endswith('.jar')}
    subprocess.run(['gh', 'release', 'download', tag, '--repo', repo, '--pattern', '*.jar',
                    '--dir', str(directory)], check=True)
    return data['body'], digests


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--matrix', type=Path, required=True)
    parser.add_argument('--tag', default='v' + VERSION)
    parser.add_argument('--notes', type=Path)
    parser.add_argument('--directory', type=Path)
    parser.add_argument('--store', choices=['curseforge', 'modrinth'])
    parser.add_argument('--target', default='all')
    parser.add_argument('--receipt', type=Path)
    parser.add_argument('--publish', action='store_true')
    parser.add_argument('--automatic', action='store_true')
    args = parser.parse_args()
    if args.publish and not (args.store and args.receipt):
        parser.error('Publishing requires a store and receipt')
    body = notes(args.tag)
    matrix = json.loads(args.matrix.read_text(encoding='utf8'))
    if args.notes:
        args.notes.write_text(body + '\n', encoding='utf8')
    with TemporaryDirectory() as tmp:
        directory, digests = args.directory, None
        if args.store:
            directory = Path(tmp)
            body, digests = release(args.tag, directory)
        batch = plans(matrix, directory, body, digests, args.target)
        for asset, path, digest, payloads in batch:
            report(f'- {asset.name} {digest} · {asset.loader}-{asset.tag} · {asset.minecraft} · '
                   f'Client + Server · release · Fabric API required: {asset.loader == "Fabric"}')
        report(f'CurseForge {CF} / Modrinth {MR}')
        if not args.publish:
            return
        token = os.environ.get(args.store.upper() + '_TOKEN', '').strip()
        if not token:
            if args.automatic:
                report(f'::warning::Skipped {args.store}, missing token')
                return
            raise ValueError(f'Missing {args.store} token')
        selected = [(a, p, d, both[args.store]) for a, p, d, both in batch]
        if args.store == 'curseforge':
            publish(selected, token, 60, args.receipt)
        else:
            publish_modrinth(selected, token, args.receipt)


if __name__ == '__main__':
    main()
