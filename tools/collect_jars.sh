#!/usr/bin/env bash
# 把各平台刚构建出的发布 jar 收进仓库根的 dist/<版本号>/，供手动分发。
#
# 【与 D:\e33chat-dist 的关系】仓库外的 D:\e33chat-dist 是历史发版归档，本脚本
# 不写它 —— 已交付的 jar 不该被后来的构建悄悄覆盖。这里的 dist/ 是工作区暂存，
# 进 .gitignore，不入库。
#
# 用法：先跑 tools/build_all.sh，再跑 bash tools/collect_jars.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

VERSION="$(grep '^mod_version=' gradle.properties | cut -d= -f2 | tr -d '\r')"
DEST="$ROOT/dist/$VERSION"
mkdir -p "$DEST"

MATRIX="$(mktemp)"
trap 'rm -f "$MATRIX"' EXIT
python tools/verify_targets.py --matrix-out "$MATRIX" > /dev/null
python - "$MATRIX" "$DEST" <<'PY'
import json, pathlib, shutil, sys
matrix = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding='utf8'))
for target in matrix:
    jar = pathlib.Path(target['project']) / 'build/libs' / target['jar']
    shutil.copy2(jar, sys.argv[2])
    print(jar.name)
PY
