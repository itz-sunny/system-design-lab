import { useEffect, useState, type FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';

type Link = {
  code: string;
  longUrl: string;
  shortPath: string;
  createdAt: string;
  expiresAt: string | null;
  expired: boolean;
};

const KEY = 'linksmith-history-v1';
const getInitialHistory = (): Link[] => {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(KEY) || '[]');
    if (!Array.isArray(parsed)) return [];
    return parsed.filter((link): link is Link => !!link && typeof link.code === 'string' &&
      /^[A-Za-z0-9_-]{3,40}$/.test(link.code) && link.shortPath === '/r/' + link.code &&
      typeof link.longUrl === 'string' && typeof link.createdAt === 'string' &&
      (link.expiresAt === null || typeof link.expiresAt === 'string')).slice(0, 30);
  } catch {
    return [];
  }
};

const absolute = (path: string) => new URL(path, window.location.origin).href;
const isExpired = (link: Link) => !!link.expiresAt && new Date(link.expiresAt).getTime() <= Date.now();
const displayDate = (iso: string) => new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso));

async function readError(response: Response) {
  try {
    const body = await response.json();
    return typeof body.message === 'string' ? body.message : 'Request failed. Please try again.';
  } catch {
    return 'Request failed. Please try again.';
  }
}

function Icon({ name }: { name: 'link' | 'copy' | 'arrow' | 'check' | 'clock' }) {
  const paths = {
    link: <><path d="M10 13a4 4 0 0 0 6 .4l3-3a4 4 0 0 0-6-5l-1.7 1.7"/><path d="M14 11a4 4 0 0 0-6-.4l-3 3a4 4 0 0 0 6 5l1.7-1.7"/></>,
    copy: <><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"/></>,
    arrow: <><path d="M5 12h14M12 5l7 7-7 7"/></>,
    check: <path d="m5 12 4 4 10-10"/>,
    clock: <><circle cx="12" cy="12" r="8"/><path d="M12 8v5l3 2"/></>
  };
  return <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>;
}

function App() {
  const [longUrl, setLongUrl] = useState('');
  const [alias, setAlias] = useState('');
  const [expiry, setExpiry] = useState('never');
  const [customDate, setCustomDate] = useState('');
  const [history, setHistory] = useState<Link[]>(getInitialHistory);
  const [result, setResult] = useState<Link | null>(null);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [search, setSearch] = useState('');
  const [now, setNow] = useState(Date.now());
  const [copiedCode, setCopiedCode] = useState('');
  useEffect(() => { try { localStorage.setItem(KEY, JSON.stringify(history)); } catch {} }, [history]);
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, []);
  useEffect(() => {
    if (!copiedCode) return;
    const timer = window.setTimeout(() => setCopiedCode(''), 2000);
    return () => window.clearTimeout(timer);
  }, [copiedCode]);

  async function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(''); setNotice(''); setResult(null);
    let expiresAt: string | null = null;
    if (expiry === 'custom') {
      const date = new Date(customDate);
      if (!customDate || Number.isNaN(date.valueOf()) || date.valueOf() <= Date.now()) {
        setError('Choose an expiration date and time in the future.');
        return;
      }
      expiresAt = date.toISOString();
    } else if (expiry !== 'never') {
      expiresAt = new Date(Date.now() + Number(expiry) * 3600_000).toISOString();
    }
    setPending(true);
    try {
      const response = await fetch('/api/urls', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ longUrl: longUrl.trim(), customAlias: alias || null, expiresAt }),
      });
      if (!response.ok) throw new Error(await readError(response));
      const created: Link = await response.json();
      setResult(created);
      setHistory(previous => [created, ...previous.filter(link => link.code !== created.code)].slice(0, 30));
      setLongUrl(''); setAlias('');
      setNotice('Your short link is ready.');
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Could not create link.');
    } finally {
      setPending(false);
    }
  }

  async function copy(link: Link) {
    const url = absolute(link.shortPath);
    try {
      await navigator.clipboard.writeText(url);
      setCopiedCode(link.code); setNotice('Short URL copied.');
    } catch {
      setNotice('Clipboard unavailable. Select and copy the short URL manually.');
    }
  }

  async function refreshLink(link: Link) {
    setError(''); setNotice('');
    try {
      const response = await fetch('/api/urls/' + encodeURIComponent(link.code));
      if (!response.ok) throw new Error(await readError(response));
      const fresh: Link = await response.json();
      setHistory(previous => previous.map(item => item.code === fresh.code ? fresh : item));
      setResult(old => old?.code === fresh.code ? fresh : old);
      setNotice('Link status refreshed.');
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Unable to refresh link.');
    }
  }
  const filtered = history.filter(link => (link.code + ' ' + link.longUrl).toLowerCase().includes(search.toLowerCase()));
  const activeCount = history.filter(link => !link.expiresAt || new Date(link.expiresAt).getTime() > now).length;

  return (
    <div className="app">
      <header className="header"><div className="shell nav">
        <a className="brand" href="/"><span className="brand-icon"><Icon name="link"/></span> Linksmith<span className="brand-dot">.</span></a>
        <div className="nav-meta"><a href="/swagger-ui/index.html" target="_blank" rel="noreferrer">Swagger UI ↗</a><a href="https://github.com/itz-sunny/system-design-lab/blob/main/apps/01-url-shortener/docs/interview-revision.md" target="_blank" rel="noreferrer">Revision notes ↗</a><a className="lab-nav" href="https://itz-sunny.github.io/#lab" target="_blank" rel="noreferrer">System Design Lab ↗</a></div>
      </div></header>
      <main className="shell">
        <section className="hero">
          <div className="intro"><p className="kicker">URL SHORTENER</p><h1>Make long links<br/>work smaller<span>.</span></h1><p>Create a short, shareable link with a custom alias and optional expiration. Keep track of links created in this browser.</p></div>
          <div className="hero-art" aria-hidden="true"><div className="art-label">LONG URL</div><div className="art-line"><Icon name="link"/> https://example.com/articles/product/design/...</div><div className="art-arrow">↓</div><div className="art-label">SHORT LINK</div><div className="art-line short"><Icon name="link"/> /r/design-notes</div></div>
        </section>
        <div className="columns">
          <section className="panel create">
            <h2>Create a short link</h2>
            <form onSubmit={create}>
              <label htmlFor="longUrl">Destination URL</label>
              <input id="longUrl" type="url" placeholder="https://example.com/your-long-link" value={longUrl} onChange={event => setLongUrl(event.target.value)} maxLength={2048} required/>
              <label htmlFor="alias">Custom alias <span>optional</span></label>
              <div className="prefix-input"><span>/r/</span><input id="alias" placeholder="my-link" value={alias} onChange={event => setAlias(event.target.value)} minLength={3} maxLength={40} pattern="[A-Za-z0-9_\-]{3,40}" /></div>
              <p className="hint">Leave blank to automatically generate a Base62 code.</p>
              <label htmlFor="expires">Expiration</label>
              <select id="expires" value={expiry} onChange={event => setExpiry(event.target.value)}>
                <option value="never">Never expires</option><option value="1">In 1 hour</option><option value="24">In 24 hours</option><option value="168">In 7 days</option><option value="custom">Custom date and time</option>
              </select>
              {expiry === 'custom' && <div className="custom"><label htmlFor="customDate">Local date and time</label><input id="customDate" type="datetime-local" value={customDate} onChange={event => setCustomDate(event.target.value)} required/></div>}
              <button className="primary" type="submit" disabled={pending}>{pending ? 'Creating link…' : 'Create short link'}<Icon name="arrow"/></button>
            </form>
            {error && <div className="error" role="alert">{error}</div>}
            {result && <div className="result"><span className="result-label"><Icon name="check"/> Link created</span><a className="short-url" href={result.shortPath} target="_blank" rel="noreferrer">{absolute(result.shortPath)}</a><button className="secondary" onClick={() => copy(result)}><Icon name={copiedCode === result.code ? 'check' : 'copy'}/>{copiedCode === result.code ? 'Copied!' : 'Copy link'}</button></div>}
            <p className="notice" role="status">{notice}</p>
          </section>
          <aside className="panel overview">
            <h2>Link overview</h2>
            <div className="counts"><div><span>Saved in this browser</span><strong>{history.length}</strong></div><div><span>Active by expiry</span><strong>{activeCount}</strong></div></div>
            <div className="flow"><h3>How it works</h3><div><b>01</b> API validates the destination and alias</div><div><b>02</b> PostgreSQL allocates a unique short code</div><div><b>03</b> Visitors receive a temporary HTTP 302 redirect</div></div>
            <div className="safe"><Icon name="clock"/><span>Links without expiration remain active until the server data is removed. This is a local development demo.</span></div>
          </aside>
        </div>
        <section className="panel history">
          <div className="section-heading"><div><h2>Your recent links</h2><p>Local browser history · up to 30 links</p></div><input aria-label="Search recent links" type="search" placeholder="Search links" value={search} onChange={event => setSearch(event.target.value)}/></div>
          {filtered.length === 0 ? <div className="empty"><span className="empty-icon"><Icon name="link"/></span><b>{history.length ? 'No matching links' : 'No links yet'}</b><p>{history.length ? 'Try another search.' : 'Create your first short link above.'}</p></div> :
            <div className="link-list">{filtered.map(link => <article className="link-row" key={link.code}>
              <div className="link-info"><a href={link.shortPath} target="_blank" rel="noreferrer">{absolute(link.shortPath)}</a><p title={link.longUrl}>{link.longUrl}</p><small>{link.expiresAt ? 'Expires ' + displayDate(link.expiresAt) : 'No expiration'}</small></div>
              <span className={'state ' + (isExpired(link) ? 'expired' : '')}>{isExpired(link) ? 'Expired' : 'Active by expiry'}</span>
              <div className="row-actions"><button className="secondary" onClick={() => copy(link)} aria-label={'Copy ' + link.code}><Icon name={copiedCode === link.code ? 'check' : 'copy'}/>{copiedCode === link.code ? 'Copied!' : 'Copy'}</button><button className="secondary" onClick={() => refreshLink(link)}>Refresh</button></div>
            </article>)}</div>}
        </section>
        <footer>Linksmith · Project 01 · Java / Spring Boot · PostgreSQL · React</footer>
      </main>
    </div>
  );
}

createRoot(document.getElementById('root')!).render(<App/>);
