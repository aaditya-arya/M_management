import { useEffect, useState } from 'react';
import { Check, Copy, Download, Smartphone } from 'lucide-react';
import { Dialog } from './forms';

type AndroidRelease = { version: string; url: string; sourceUrl: string; sha256: string; sizeBytes: number; minimumAndroid: string; requiresFreshInstall?: boolean; installationNote?: string };

export function AndroidDownload({ onClose }: { onClose: () => void }) {
  const [release, setRelease] = useState<AndroidRelease | null>(null);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);
  const [downloadStarted, setDownloadStarted] = useState(false);
  const address = window.location.origin;
  const local = ['localhost', '127.0.0.1'].includes(window.location.hostname);
  useEffect(() => {
    const controller = new AbortController();
    fetch('/android-release.json', { signal: controller.signal, cache: 'no-store' }).then(async response => {
      if (!response.ok) throw new Error('The Android download is unavailable. Please try again.');
      const value: AndroidRelease = await response.json();
      if (!/^\/downloads\/Ledger-\d+\.\d+\.\d+-testing\.apk$/.test(value.url) ||
          !value.sourceUrl?.startsWith('https://github.com/aaditya-arya/M_management/releases/download/') ||
          !/^[a-f0-9]{64}$/.test(value.sha256) || !Number.isSafeInteger(value.sizeBytes) || value.sizeBytes <= 0) {
        throw new Error('The Android release could not be verified.');
      }
      setRelease(value);
    }).catch(error => { if (error.name !== 'AbortError') setError(error.message); });
    return () => controller.abort();
  }, []);
  async function copy() {
    try { await navigator.clipboard.writeText(address); setCopied(true); }
    catch { setError('Copy the workspace address below and paste it into the app.'); }
  }
  return <Dialog title="Your capital desk, on Android." subtitle="Install or update Ledger and stay connected to this workspace." onClose={onClose}>
    <div className="android-install">
      <div className="android-release"><span className="android-emblem"><Smartphone size={32}/></span><div><h3>Ledger for Android</h3><p>{release ? `Version ${release.version} · Android ${release.minimumAndroid}+ · ${Math.ceil(release.sizeBytes / 1024 / 1024)} MB` : 'Checking the latest build…'}</p><span className="badge">Testing build</span></div></div>
      {release && <a className="button primary android-download" href={release.url} download onClick={() => setDownloadStarted(true)}><Download size={18}/>Download Android app</a>}
      {release?.requiresFreshInstall && <p className="install-note" role="note">{release.installationNote}</p>}
      {downloadStarted && <p role="status" className="install-note">Download requested. Check your browser’s Downloads for the APK, then tap it to install. If it stays pending, cancel that download and use the release page below.</p>}
      {release && <p className="install-note">The APK downloads directly from this website. <a href={release.sourceUrl} target="_blank" rel="noreferrer">Download from GitHub instead</a> or <a href={release.sourceUrl.slice(0, release.sourceUrl.lastIndexOf('/')).replace('/releases/download/', '/releases/tag/')} target="_blank" rel="noreferrer">Open GitHub release page</a> if needed.</p>}
      <ol className="install-steps">
        <li><strong>Download and install{release?.requiresFreshInstall ? '' : ' or update'}</strong><p>Open the APK on your phone. Android may ask you to allow installation from your browser. {release?.requiresFreshInstall ? 'If an earlier testing app is already installed, read the certificate note above before replacing it.' : 'Compatible builds update in place and retain your saved workspace.'}</p></li>
        <li><strong>Connect your workspace</strong><p>Open Connection settings on the app’s sign-in screen and set Shared API URL to the workspace address below. Then sign in.</p><div className="workspace-address"><code>{address}</code><button className="icon-button" aria-label="Copy workspace address" onClick={copy}>{copied ? <Check size={18}/> : <Copy size={18}/>}</button></div>{local && <p className="install-note">Open this page at your deployed website address to connect from your phone. A localhost address only works on this computer.</p>}</li>
        <li><strong>Sign in and start your ledger</strong><p>Use the same email and password as the website. Your records stay in sync.</p></li>
      </ol>
      {error && <p role="alert" className="error">{error}</p>}
      {release && <details className="download-integrity"><summary>Verify this download</summary><p>SHA-256</p><code>{release.sha256}</code></details>}
      <p role="status" className="install-copy-status">{copied ? 'Workspace address copied.' : ''}</p>
    </div>
  </Dialog>;
}
