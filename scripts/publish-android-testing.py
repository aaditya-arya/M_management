"""Publish a validated testing APK and its public web-download manifest.

Authentication stays in memory: GITHUB_TOKEN or the existing Git credential helper.
Run only after Android checks/build and a source commit have been pushed.
Existing assets are never silently replaced.
"""
import argparse
import hashlib
import json
import os
import re
from pathlib import Path
import subprocess
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
REPO = 'aaditya-arya/M_management'
API = 'https://api.github.com/repos/' + REPO


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--version', required=True)
    parser.add_argument('--apksigner', type=Path, required=True, help='Android build-tools apksigner executable')
    parser.add_argument('--apk', type=Path, default=ROOT / 'android/app/build/outputs/apk/sideload/app-sideload.apk')
    args = parser.parse_args()
    if not args.apk.is_file():
        raise SystemExit('Build and validate the APK first.')
    metadata_path = args.apk.parent / 'output-metadata.json'
    if not metadata_path.is_file():
        raise SystemExit('Gradle output-metadata.json is required beside the APK to verify its version.')
    metadata = json.loads(metadata_path.read_text(encoding='utf-8'))
    output = next((item for item in metadata.get('elements', []) if item.get('outputFile') == args.apk.name), None)
    if metadata.get('applicationId') != 'com.ipoledger.app' or not output or output.get('versionName') != args.version:
        raise SystemExit('APK build metadata does not match the Ledger package and requested version.')
    if subprocess.check_output(['git', 'diff', '--name-only', 'HEAD', '--', 'android'], cwd=ROOT, text=True).strip():
        raise SystemExit('Commit and push Android source changes before publishing.')
    verified = subprocess.check_output([str(args.apksigner), 'verify', '--print-certs', str(args.apk)], text=True)
    certificate = re.search(r'Signer #1 certificate SHA-256 digest: ([a-fA-F0-9]{64})', verified)
    if not certificate:
        raise SystemExit('Could not verify the APK signing certificate.')
    certificate = certificate.group(1).lower()
    previous_manifest = json.loads((ROOT / 'public/android-release.json').read_text(encoding='utf-8'))
    previous_certificate = previous_manifest.get('signingCertificateSha256')
    if not previous_certificate:
        raise SystemExit('Record the verified previous APK certificate in the manifest before publishing.')
    fresh_install = certificate != previous_certificate
    installation_note = ('Testing certificate changed. Android cannot update an installed ' + previous_manifest['version'] +
                         ' build in place. Before removing the older app, confirm your records are synced to the website; '
                         'uninstalling clears its saved sign-in and offline copies.') if fresh_install else ''
    token = os.environ.get('GITHUB_TOKEN')
    if not token:
        credential = subprocess.run(['git', 'credential', 'fill'], input='protocol=https\nhost=github.com\n\n',
                                    capture_output=True, text=True, cwd=ROOT, check=True)
        token = dict(line.split('=', 1) for line in credential.stdout.splitlines() if '=' in line).get('password')
    if not token:
        raise SystemExit('No GitHub credential available.')
    headers = {'Authorization': 'Bearer ' + token, 'Accept': 'application/vnd.github+json', 'User-Agent': 'Ledger-release'}

    def request(url, data=None, content_type='application/json'):
        req = urllib.request.Request(url, data=data, headers={**headers, 'Content-Type': content_type})
        with urllib.request.urlopen(req, timeout=900 if content_type == 'application/vnd.android.package-archive' else 45) as response:
            return json.load(response)

    commit = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    remote = subprocess.check_output(['git', 'ls-remote', 'origin', 'refs/heads/main'], cwd=ROOT, text=True).split()[0]
    if commit != remote:
        raise SystemExit('Local HEAD must match pushed main before publishing.')
    content = args.apk.read_bytes()
    digest = hashlib.sha256(content).hexdigest()
    tag = 'android-v' + args.version + '-testing'
    name = 'Ledger-' + args.version + '-testing.apk'
    try:
        release = request(API + '/releases/tags/' + tag)
    except urllib.error.HTTPError as error:
        if error.code != 404:
            raise SystemExit('GitHub release lookup failed: HTTP ' + str(error.code))
        release = request(API + '/releases', json.dumps({
            'tag_name': tag, 'target_commitish': commit, 'name': 'Android ' + args.version + ' - Testing build',
            'prerelease': True, 'draft': False,
            'body': 'Ledger testing build. Android 9+. Opens https://m-management-eta.vercel.app by default.\n\n'
                    + (installation_note + '\n\n' if installation_note else 'Compatible testing signing certificate.\n\n') +
                    'Source: ' + commit + '\nSHA-256: `' + digest + '`\n\n'
                    'Signing certificate SHA-256: `' + certificate + '`\n\n'
                    'This is not a Google Play or production-signed release. Physical-device acceptance remains required.'
        }).encode())
    asset = next((asset for asset in release.get('assets', []) if asset['name'] == name), None)
    if asset:
        raise SystemExit('This APK asset already exists. Verify it or publish a new version; it was not replaced.')
    print('Uploading validated testing APK...', flush=True)
    asset = request(release['upload_url'].split('{')[0] + '?name=' + urllib.parse.quote(name), content, 'application/vnd.android.package-archive')
    manifest = {'version': args.version, 'url': '/downloads/' + name, 'sourceUrl': asset['browser_download_url'], 'sha256': digest,
                'sizeBytes': len(content), 'minimumAndroid': '9', 'sourceCommit': commit,
                'signingCertificateSha256': certificate, 'requiresFreshInstall': fresh_install,
                'installationNote': installation_note}
    (ROOT / 'public/android-release.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
    print('Release: ' + release['html_url'])
    print('Download manifest written. Validate the web download, then commit and push the manifest.')


if __name__ == '__main__':
    main()
