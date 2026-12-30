"""Offline release contract and retry tests. No network or store credentials."""
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import publish_stores as pub
from receipt_source import source


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.receipt = self.root / 'receipt.json'
        self.notes = pub.notes('v' + pub.VERSION)
        self.jar = self.root / 'fabric.jar'
        with ZipFile(self.jar, 'w') as jar:
            jar.writestr('fabric.mod.json', json.dumps(dict(id='e33chat', version=pub.VERSION,
                         environment='*', depends={'fabric-api': '*', 'fabricloader': '*', 'minecraft': '1.21.1'})))
        self.matrix = [dict(jar=self.jar.name, buildable=True, loader='Fabric', minecraft='1.21.1', target='1.21.1-fabric')]
        self.a, self.p, self.d, self.payloads = pub.plans(self.matrix, self.root, self.notes)[0]

    def test_recovery_before_submission(self):
        jobs = [dict(steps=[dict(name='Verify and submit curseforge', conclusion='failure')])]
        self.assertEqual(source('curseforge', '42', '', []), '')
        self.assertEqual(source('modrinth', '42', '31', jobs), '31')
        self.assertEqual(source('curseforge', '42', '31', jobs), '42')
        with self.assertRaises(ValueError):
            source('curseforge', '42', 'bad input', [])

    def test_notes(self):
        self.assertEqual(self.notes, pub.notes('v' + pub.VERSION + '-rc1'))
        with self.assertRaises(ValueError):
            pub.notes('v999.999.999')
        for body in ('no separator', 'missing\n----\n', self.notes + '\n----\nextra'):
            with self.assertRaises(ValueError):
                pub.english(body)

    def test_metadata(self):
        mr, cf = self.payloads['modrinth'], self.payloads['curseforge']
        self.assertEqual(mr['version_number'], pub.VERSION)
        self.assertEqual(mr['name'], cf['displayName'])
        self.assertEqual(mr['dependencies'][0]['project_id'], 'P7dR8mSH')
        self.assertEqual(cf['relations']['projects'][0]['projectID'], 306612)
        self.assertEqual(mr['changelog'], cf['changelog'])
        self.assertNotIn('----', mr['changelog'])

    def test_matrix(self):
        for hashes in ({}, {'fabric.jar': 'sha256:wrong'}, {'extra.jar': '', 'fabric.jar': ''}):
            with self.assertRaises(ValueError):
                pub.plans(self.matrix, self.root, self.notes, hashes)
        for matrix in (self.matrix * 2, [dict(self.matrix[0], minecraft='1.20.1')]):
            with self.assertRaises(ValueError):
                pub.plans(matrix, self.root, self.notes)

    @patch.object(pub, 'fetch_json', return_value=[])
    @patch.object(pub, 'urlopen', side_effect=TimeoutError)
    def test_unknown_modrinth_result_blocks_retry(self, post, fetch):
        for _ in range(2):
            with self.assertRaisesRegex(ValueError, 'unknown'):
                pub.publish_modrinth([(self.a, self.p, self.d, self.payloads['modrinth'])], 'test', self.receipt)
        self.assertEqual(post.call_count, 1)

    @patch.object(pub, 'fetch_json', return_value={'data': None})
    @patch.object(pub, 'public_files', return_value=[])
    @patch.object(pub, 'version_ids', return_value=[1, 2, 3, 4])
    @patch.object(pub, 'upload', return_value=123)
    def test_pending_curseforge_is_not_uploaded_twice(self, upload, *_):
        for _ in range(2):
            pub.publish([(self.a, self.p, self.d, self.payloads['curseforge'])], 'test', 0, self.receipt)
        self.assertEqual(upload.call_count, 1)
        self.assertEqual(next(iter(json.loads(self.receipt.read_text()).values()))['id'], 123)


if __name__ == '__main__':
    unittest.main()
