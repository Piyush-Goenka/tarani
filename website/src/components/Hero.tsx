import { flows, hero, links, seeItWork, site } from "../content";
import { BrandedCopy } from "./BrandedCopy";
import { VoiceWave } from "./VoiceWave";

export function Hero() {
  const request = flows[0].steps[0];

  return (
    <section className="hero" aria-labelledby="hero-title">
      <div className="container hero__intro">
        <h1 id="hero-title" className="hero__title">
          <span className="visually-hidden">{site.name}. </span>
          {hero.headline}{" "}<em>{hero.accent}</em>
        </h1>
        <p className="hero__subhead"><BrandedCopy>{site.subhead}</BrandedCopy></p>
      </div>
      <div className="container hero__stage">
        <VoiceWave />
        <div className="hero__sample">
          <div className="hero__speaker">
            <span className="hero__speaker-icon" aria-hidden="true"><span className="phone-mic" /></span>
            <p>{seeItWork.speakers.parent}</p>
          </div>
          <h2>{hero.previewTitle}</h2>
          <blockquote className="hero__quote">
            <p lang={request.lang}>{request.text}</p>
            <p className="hero__translation">{request.gloss}</p>
          </blockquote>
          <div className="hero__actions">
            <a className="button button--primary hero__demo" href={hero.primaryHref}>
              {hero.previewCta}<span aria-hidden="true" className="flow-chevron" />
            </a>
            {links.demoVideoUrl && <a href={links.demoVideoUrl}>{hero.demoCta}</a>}
          </div>
        </div>
      </div>
    </section>
  );
}
