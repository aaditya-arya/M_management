import { useEffect, useRef, useState } from 'react';
import { Check, Copy, Download, Smartphone, X } from 'lucide-react';
import { Dialog } from './forms';

type AndroidRelease = { version: string; url: string; sourceUrl: string; sha256: string; sizeBytes: number; minimumAndroid: string; requiresFreshInstall?: boolean; installationNote?: string };

function formatMb(bytes: number): string {
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

async function sha256Hex(buffer: Uint8Array<ArrayBuffer>): Promise<string> {
  const digest = await window.crypto.subtle.digest('SHA-256', buffer);
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('');
}

export function AndroidDownload({ onClose }: { onClose: () => void }) {
  const [release, setRelease] = useState<AndroidRelease | null>(null);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);
  const [copiedDirectLink, setCopiedDirectLink] = useState(false);
  const [downloadStarted, setDownloadStarted] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [progress, setProgress] = useState<{ received: number; total: number } | null>(null);
  const [savedFileName, setSavedFileName] = useState('');
  const streamControllerRef = useRef<AbortController | null>(null);
  const address = window.location.origin;
  const directUrl = release ? `${address}${release.url}` : '';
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
    }).catch(err => { if (err.name !== 'AbortError') setError(err.message); });
    return () => {
      controller.abort();
      streamControllerRef.current?.abort();
    };
  }, []);

  async function copy() {
    try { await navigator.clipboard.writeText(address); setCopied(true); setCopiedDirectLink(false); }
    catch { setError('Copy the workspace address below and paste it into the app.'); }
  }

  async function copyDirectLink() {
    if (!directUrl) return;
    try { await navigator.clipboard.writeText(directUrl); setCopiedDirectLink(true); setCopied(false); }
    catch { setError('Copy the direct APK link below to open it in your mobile browser.'); }
  }

  async function downloadInBrowser() {
    if (!release || downloading) return;
    const controller = new AbortController();
    streamControllerRef.current = controller;
    setError('');
    setSavedFileName('');
    setDownloading(true);
    setProgress({ received: 0, total: release.sizeBytes });
    try {
      const response = await fetch(release.url, { signal: controller.signal, cache: 'no-store' });
      if (!response.ok) throw new Error(`Direct CDN download failed (HTTP ${response.status}).`);
      const headerTotal = Number(response.headers.get('content-length'));
      const total = Number.isFinite(headerTotal) && headerTotal > 0 ? headerTotal : release.sizeBytes;
      let combined: Uint8Array<ArrayBuffer>;
      if (response.body) {
        const reader = response.body.getReader();
        const chunks: Uint8Array[] = [];
        let received = 0;
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (value) {
            chunks.push(value);
            received += value.byteLength;
            setProgress({ received, total: Math.max(total, received) });
          }
        }
        combined = new Uint8Array(received);
        let offset = 0;
        for (const chunk of chunks) {
          combined.set(chunk, offset);
          offset += chunk.byteLength;
        }
      } else {
        const buffer = await response.arrayBuffer();
        combined = new Uint8Array(buffer);
        setProgress({ received: combined.byteLength, total: combined.byteLength });
      }
      if (combined.byteLength !== release.sizeBytes) {
        throw new Error('Downloaded APK size did not match the verified release. Please retry.');
      }
      if (window.crypto?.subtle) {
        const digest = await sha256Hex(combined);
        if (digest !== release.sha256) {
          throw new Error('Downloaded APK checksum verification failed. Please retry.');
        }
      }
      const filename = release.url.split('/').pop() || `Ledger-${release.version}-testing.apk`;
      const objectUrl = URL.createObjectURL(new Blob([combined], { type: 'application/vnd.android.package-archive' }));
      const anchor = document.createElement('a');
      anchor.href = objectUrl;
      anchor.download = filename;
      anchor.style.display = 'none';
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
      setSavedFileName(filename);
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setError((err as Error).message || 'Could not download the APK in the browser.');
      }
    } finally {
      streamControllerRef.current = null;
      setDownloading(false);
    }
  }

  function cancelInBrowserDownload() {
    streamControllerRef.current?.abort();
    setDownloading(false);
    setProgress(null);
  }

  const percent = progress && progress.total > 0 ? Math.min(100, Math.round((progress.received / progress.total) * 100)) : 0;

  return <Dialog title="Your capital desk, on Android." subtitle="Install or update Ledger and stay connected to this workspace." onClose={onClose}>
    <div className="android-install">
      <div className="android-release"><span className="android-emblem"><Smartphone size={32}/></span><div><h3>Ledger for Android</h3><p>{release ? `Version ${release.version} · Android ${release.minimumAndroid}+ · ${Math.ceil(release.sizeBytes / 1024 / 1024)} MB` : 'Checking the latest build…'}</p><span className="badge">Testing build</span></div></div>
      {release && <a className="button primary android-download" href={release.url} download onClick={() => setDownloadStarted(true)}><Download size={18}/>Download Android app</a>}
      {release && !downloading && <button type="button" className="button secondary android-stream-download" onClick={downloadInBrowser}><Download size={18}/>Direct in-browser download</button>}
      {release && downloading && progress && <div className="download-progress-card" role="status">
        <div className="download-progress-row">
          <span>Downloading {formatMb(progress.received)} / {formatMb(progress.total)} ({percent}%)…</span>
          <button type="button" className="icon-button" aria-label="Cancel download" onClick={cancelInBrowserDownload}><X size={16}/></button>
        </div>
        <div className="download-progress" role="progressbar" aria-valuenow={percent} aria-valuemin={0} aria-valuemax={100}><div style={{ width: `${percent}%` }}/></div>
      </div>}
      {savedFileName && <p role="status" className="install-note">Verified and saved {savedFileName}. Open it from Downloads to install.</p>}
      {release?.requiresFreshInstall && <p className="install-note" role="note">{release.installationNote}</p>}
      {downloadStarted && <p role="status" className="install-note">Download requested. Check your browser’s Downloads for the APK, then tap it to install. If your browser leaves it pending, use Direct in-browser download above.</p>}
      {release && <p className="install-note">Downloads directly from this website’s CDN — no GitHub download required. <a href={release.sourceUrl.slice(0, release.sourceUrl.lastIndexOf('/')).replace('/releases/download/', '/releases/tag/')} target="_blank" rel="noreferrer">Open GitHub release page</a> for release archive.</p>}
      {release && <div className="direct-apk-link-wrap">
        <span className="direct-apk-label">Direct CDN link (copy for Chrome / download manager)</span>
        <div className="direct-apk-link"><code>{directUrl}</code><button type="button" className="icon-button" aria-label="Copy direct APK link" onClick={copyDirectLink}>{copiedDirectLink ? <Check size={18}/> : <Copy size={18}/>}</button></div>
      </div>}
      <ol className="install-steps">
        <li><strong>Download and install{release?.requiresFreshInstall ? '' : ' or update'}</strong><p>Open the APK on your phone. Android may ask you to allow installation from your browser. {release?.requiresFreshInstall ? 'If an earlier testing app is already installed, read the certificate note above before replacing it.' : 'Compatible builds update in place and retain your saved workspace.'}</p></li>
        <li><strong>Connect your workspace</strong><p>Open Connection settings on the app’s sign-in screen and set Shared API URL to the workspace address below. Then sign in.</p><div className="workspace-address"><code>{address}</code><button className="icon-button" aria-label="Copy workspace address" onClick={copy}>{copied ? <Check size={18}/> : <Copy size={18}/>}</button></div>{local && <p className="install-note">Open this page at your deployed website address to connect from your phone. A localhost address only works on this computer.</p>}</li>
        <li><strong>Sign in and start your ledger</strong><p>Use the same email and password as the website. Your records stay in sync.</p></li>
      </ol>
      {error && <p role="alert" className="error">{error}</p>}
      {release && <details className="download-integrity"><summary>Verify this download</summary><p>SHA-256</p><code>{release.sha256}</code></details>}
      <p role="status" className="install-copy-status">{copied ? 'Workspace address copied.' : copiedDirectLink ? 'Direct APK link copied.' : ''}</p>
    </div>
  </Dialog>;
}
