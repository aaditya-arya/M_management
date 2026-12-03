"""Verify the pinned release APK and stage it for the website's static CDN.

Run before the web build. No GitHub account or runtime proxy is needed.
Use --apk to stage an already downloaded copy with the same checksum.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import tempfile
import time
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DOWNLOAD_PATH = re.compile(r'/downloads/Ledger-[0-9]+\.[0-9]+\.[0-9]+-testing\.apk')
SOURCE_PREFIX = 'https://github.com/aaditya-arya/M_management/releases/download/'


def validate_manifest(release):
    if not DOWNLOAD_PATH.fullmatch(release.get('url', '')):
        raise ValueError('Expected a versioned, same-origin Android download path')
    if not release.get('sourceUrl', '').startswith(SOURCE_PREFIX):
        raise ValueError('Expected a public Ledger GitHub release source')
    if not re.fullmatch(r'[a-f0-9]{64}', release.get('sha256', '')):
        raise ValueError('Expected a SHA-256 checksum')
    size = release.get('sizeBytes')
    if type(size) is not int or not 0 < size <= 200 * 1024 * 1024:
        raise ValueError('Invalid APK size')
    return release


def verify_apk(path, release):
    if path.stat().st_size != release['sizeBytes']:
        raise ValueError('APK size does not match the published release')
    with path.open('rb') as stream:
        if hashlib.file_digest(stream, 'sha256').hexdigest() != release['sha256']:
            raise ValueError('APK SHA-256 does not match the published release')
    with zipfile.ZipFile(path) as archive:
        if not {'AndroidManifest.xml', 'classes.dex'}.issubset(archive.namelist()):
            raise ValueError('Downloaded file is not an Android APK')
        if archive.testzip() is not None:
            raise ValueError('APK archive is corrupt')


def stage(release, public_dir, apk=None):
    validate_manifest(release)
    destination = public_dir / release['url'].lstrip('/')
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.is_file():
        verify_apk(destination, release)
        return destination
    # The temporary file is on the same filesystem for an atomic final rename.
    with tempfile.TemporaryDirectory(dir=destination.parent) as temporary:
        candidate = Path(temporary) / 'download.apk'
        if apk is not None:
            shutil.copyfile(apk, candidate)
        else:
            for attempt in range(3):
                try:
                    request = urllib.request.Request(release['sourceUrl'], headers={'User-Agent': 'Ledger-static-download'})
                    with urllib.request.urlopen(request, timeout=45) as response, candidate.open('wb') as output:
                        # Bound downloads even if the upstream sends HTML or incorrect headers.
                        remaining = release['sizeBytes'] + 1
                        while remaining:
                            chunk = response.read(min(1024 * 1024, remaining))
                            if not chunk:
                                break
                            output.write(chunk)
                            remaining -= len(chunk)
                    verify_apk(candidate, release)
                    break
                except (OSError, ValueError, zipfile.BadZipFile):
                    if attempt == 2:
                        raise
                    time.sleep(attempt + 1)
        verify_apk(candidate, release)
        candidate.replace(destination)
    return destination


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', type=Path)
    args = parser.parse_args()
    release = json.loads((ROOT / 'public/android-release.json').read_text(encoding='utf-8'))
    destination = stage(release, ROOT / 'public', args.apk)
    print(f"Verified Android {release['version']}: {destination.name} ({release['sizeBytes']} bytes)")


if __name__ == '__main__':
    main()
