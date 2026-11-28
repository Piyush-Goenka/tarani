import { footer, sources } from "../content";

// STUB (sections agent replaces). Contract: export SiteFooter(), no props; team, contact,
// prototype note and the numbered source list (id="sources").
export function SiteFooter() {
  return (
    <footer className="site-footer">
      <div className="container">
        <p>{footer.team}</p>
        <h2 id="sources">{footer.sourcesHeading}</h2>
        <ol>{sources.map((s) => <li key={s.url}><a href={s.url}>{s.title}</a></li>)}</ol>
      </div>
    </footer>
  );
}
