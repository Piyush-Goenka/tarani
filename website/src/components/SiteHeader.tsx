import { nav, site } from "../content";

// STUB (sections agent replaces). Contract: export SiteHeader(), no props; skip link, wordmark, nav.
export function SiteHeader() {
  return (
    <header className="site-header">
      <a className="visually-hidden" href="#main">Skip to content</a>
      <div className="container">
        <a href="#top">{site.name}</a>
        <nav aria-label="Sections">
          <ul>{nav.map((l) => <li key={l.href}><a href={l.href}>{l.label}</a></li>)}</ul>
        </nav>
      </div>
    </header>
  );
}
