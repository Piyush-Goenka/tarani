import { hero, site } from "../content";
import { HeroFlow } from "./HeroFlow";

// STUB (sections agent replaces). Contract: export Hero(), no props; places <HeroFlow />.
export function Hero() {
  return (
    <section className="section hero" aria-labelledby="hero-title">
      <div className="container">
        <h1 id="hero-title">{site.tagline}</h1>
        <p lang={site.taglineScript.lang}>{site.taglineScript.text}</p>
        <p>{site.taglineMeaning}</p>
        <p>{site.subhead}</p>
        <a className="button button--primary" href={hero.primaryHref}>{hero.primaryCta}</a>
        <HeroFlow />
      </div>
    </section>
  );
}
