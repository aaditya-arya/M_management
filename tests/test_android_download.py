import hashlib
import importlib.util
from io import BytesIO
from pathlib import Path
import tempfile
import tomllib
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location('stage_android', Path(__file__).parents[1] / 'scripts/stage-android-download.py')
stage_android = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stage_android)


class AndroidDownloadTests(unittest.TestCase):
    def test_cdn_configuration_preserves_locked_backend_dependencies(self):
        root = Path(__file__).parents[1]
        config = tomllib.loads((root / 'pyproject.toml').read_text(encoding='utf-8'))
        expected = set(config['project']['dependencies'])
        for relative in ('requirements.txt', 'backend/requirements.lock.txt'):
            actual = {line.strip() for line in (root / relative).read_text().splitlines()
                      if line.strip() and not line.startswith('#')}
            self.assertEqual(expected, actual)
        self.assertTrue(config['tool']['vercel']['fastapi']['static']['cdn'])

    def setUp(self):
        buffer = BytesIO()
        with zipfile.ZipFile(buffer, 'w') as archive:
            archive.writestr('AndroidManifest.xml', b'manifest fixture')
            archive.writestr('classes.dex', b'dex fixture')
        self.apk = buffer.getvalue()
        self.release = {
            'url': '/downloads/Ledger-0.3.1-testing.apk',
            'sourceUrl': stage_android.SOURCE_PREFIX + 'android-v0.3.1-testing/Ledger-0.3.1-testing.apk',
            'sizeBytes': len(self.apk), 'sha256': hashlib.sha256(self.apk).hexdigest(),
        }

    def test_verified_download_is_staged_and_reused_without_network(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            with patch.object(stage_android.urllib.request, 'urlopen', return_value=BytesIO(self.apk)) as download:
                result = stage_android.stage(self.release, root)
                self.assertEqual(result.read_bytes(), self.apk)
                self.assertEqual(stage_android.stage(self.release, root), result)
                download.assert_called_once()

    def test_wrong_checksum_or_truncated_apk_is_never_published(self):
        for contents in (self.apk[:-10], self.apk.replace(b'dex fixture', b'bad fixture')):
            with self.subTest(contents=contents[:10]), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                source = root / 'source.apk'
                source.write_bytes(contents)
                with self.assertRaises(ValueError):
                    stage_android.stage(self.release, root / 'public', source)
                self.assertFalse((root / 'public/downloads/Ledger-0.3.1-testing.apk').exists())

    def test_html_response_is_rejected_even_with_matching_digest(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'error.apk'
            contents = b'<html>not an APK</html>'
            path.write_bytes(contents)
            release = {**self.release, 'sizeBytes': len(contents), 'sha256': hashlib.sha256(contents).hexdigest()}
            with self.assertRaises(zipfile.BadZipFile):
                stage_android.verify_apk(path, release)

    def test_paths_and_sources_cannot_escape_the_download_directory(self):
        for update in ({'url': '/downloads/../../private.apk'}, {'url': '//other.example/app.apk'},
                       {'sourceUrl': 'https://other.example/app.apk'}, {'sizeBytes': -1}, {'sha256': 'invalid'}):
            with self.subTest(update=update), self.assertRaises(ValueError):
                stage_android.validate_manifest({**self.release, **update})


if __name__ == '__main__':
    unittest.main()
