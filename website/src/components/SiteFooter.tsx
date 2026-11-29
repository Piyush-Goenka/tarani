import { footer, site, sources } from "../content";
import { BrandedCopy } from "./BrandedCopy";

export function SiteFooter() {
  return (
    <footer className="site-footer">
      <div className="container site-footer__grid">
        <div className="site-footer__about">
          <p className="site-footer__name">{site.name}</p>
          <p><BrandedCopy>{footer.prototypeNote}</BrandedCopy></p>
          <p><BrandedCopy>{footer.team}</BrandedCopy></p>
          <dl className="site-footer__contact">
            <dt className="site-footer__contact-label">{footer.contactLabel}</dt>
            <dd>
              <a href={`mailto:${footer.contact}`}>{footer.contact}</a>
            </dd>
          </dl>
        </div>
        <div className="site-footer__sources">
          <h2 id="sources" className="site-footer__heading">
            {footer.sourcesHeading}
          </h2>
          <ol className="site-footer__list">
            {sources.map((source, i) => (
              <li key={`${i}-${source.url}`} className="site-footer__source">
                <a href={source.url}>{source.title}</a> ({source.year})
              </li>
            ))}
          </ol>
        </div>
      </div>
    </footer>
  );
}
