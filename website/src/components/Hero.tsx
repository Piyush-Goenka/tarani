import { Fragment } from "react";
import { hero, links, site } from "../content";
import { BrandedCopy } from "./BrandedCopy";
import { HeroFlow } from "./HeroFlow";

// The tagline breaks after its first comma: "Bolo," then "ho jayega."
function taglineLines(tagline: string): string[] {
  const at = tagline.indexOf(",");
  return at < 0 ? [tagline] : [tagline.slice(0, at + 1), tagline.slice(at + 1).trim()];
}

export function Hero() {
  const lines = taglineLines(site.tagline);
  return (
    <section className="section hero" aria-labelledby="hero-title">
      <div className="container hero__grid">
        <div className="hero__head">
          <h1 id="hero-title" className="hero__title">
            <span className="visually-hidden">{site.name}.</span>{" "}
            {lines.map((line, i) => (
              <Fragment key={line}>
                {i > 0 && " "}
                <span className="hero__line">{line}</span>
              </Fragment>
            ))}
          </h1>
          <p className="hero__script" lang={site.taglineScript.lang}>
            {site.taglineScript.text}
          </p>
          <p className="hero__meaning">{site.taglineMeaning}</p>
        </div>
        <div className="hero__body">
          <p className="hero__subhead"><BrandedCopy>{site.subhead}</BrandedCopy></p>
          <div className="hero__actions">
            <a className="button button--primary" href={hero.primaryHref}>
              {hero.primaryCta}
            </a>
            {links.demoVideoUrl && (
              <a className="button button--secondary" href={links.demoVideoUrl}>
                {hero.demoCta}
              </a>
            )}
          </div>
        </div>
        <div className="hero__phone">
          <HeroFlow />
        </div>
      </div>
    </section>
  );
}
