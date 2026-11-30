import { footer, pages, site } from "../content";
import type { SitePage } from "../content";
import { BrandMark } from "./Icons";

export function SiteFooter({ page }: { page: SitePage }) {
  const base = import.meta.env.BASE_URL;
  return (
    <footer className="site-footer">
      <div className="container site-footer__grid">
        <a className="wordmark" href={page === "home" ? "#top" : base}>
          <BrandMark /><span className="wordmark__name">{site.name}</span>
        </a>
        <nav aria-label={footer.navigation} className="site-footer__nav">
          <a href={base + pages.project.path.slice(1)} aria-current={page === "project" ? "page" : undefined}>{pages.project.title}</a>
          <a href={base + pages.sources.path.slice(1)} aria-current={page === "sources" ? "page" : undefined}>{pages.sources.title}</a>
        </nav>
      </div>
      <img className="site-footer__landscape" src={`${base}footer-landscape.webp`} alt="" loading="lazy" decoding="async" />
      <p className="site-footer__signature" aria-hidden="true">{site.name}</p>
    </footer>
  );
}
