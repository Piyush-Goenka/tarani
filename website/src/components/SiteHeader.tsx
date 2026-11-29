import { header, nav, site } from "../content";
import { CoHelperMark } from "./Icons";

// The page top: a skip link, the wordmark and the section links. Narrow screens keep only the
// See it work link, so the row never wraps.
const KEEP_ON_NARROW = "#see-it-work";

export function SiteHeader() {
  return (
    <header className="site-header" id="top">
      <a className="skip-link" href="#main">
        {header.skip}
      </a>
      <div className="container site-header__bar">
        <a className="wordmark" href="#top">
          <CoHelperMark className="wordmark__mark" />
          <span className="wordmark__name">{site.name}</span>
        </a>
        <nav className="site-nav" aria-label={header.navigation}>
          <ul className="site-nav__list" role="list">
            {nav.map((link) => (
              <li
                key={link.href}
                className={link.href === KEEP_ON_NARROW ? "site-nav__item site-nav__item--keep" : "site-nav__item"}
              >
                <a className="site-nav__link" href={link.href}>
                  {link.label}
                </a>
              </li>
            ))}
          </ul>
        </nav>
      </div>
    </header>
  );
}
