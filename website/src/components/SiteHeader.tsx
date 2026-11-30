import { header, hero, nav, site } from "../content";
import type { SitePage } from "../content";
import { BrandMark } from "./Icons";

export function SiteHeader({ page }: { page: SitePage }) {
  const homePrefix = page === "home" ? "" : import.meta.env.BASE_URL;
  return (
    <header className="site-header">
      <a className="skip-link" href="#main">
        {header.skip}
      </a>
      <div className="container site-header__bar">
        <a className="wordmark" href={page === "home" ? "#top" : homePrefix}>
          <BrandMark />
          <span className="wordmark__name">{site.name}</span>
        </a>
        <nav className="site-nav" aria-label={header.navigation}>
          <ul className="site-nav__list" role="list">
            {nav.map((link) => (
              <li key={link.href}>
                <a className="site-nav__link" href={homePrefix + link.href}>
                  {link.label}
                </a>
              </li>
            ))}
          </ul>
        </nav>
        <a className="button button--primary site-header__demo" href={homePrefix + hero.primaryHref}>{hero.primaryCta}</a>
      </div>
    </header>
  );
}
