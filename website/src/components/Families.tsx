import { useState } from "react";
import { families, links } from "../content";
import { SectionHead } from "./Numbers";

const base = import.meta.env.BASE_URL;

// The real family dashboard (demo data). "Edit entry #2" swaps to the screenshot taken after
// entry #2 was changed, and breaks the hash chain drawn beside it.
function TamperLog() {
  const [tampered, setTampered] = useState(false);
  const { log } = families;
  return (
    <figure className={`family-log${tampered ? " is-tampered" : ""}`}>
      <div className="family-log__phone">
        <img src={`${base}family/feed.webp`} alt={log.intactAlt} aria-hidden={tampered} width="554" height="1200" loading="lazy" decoding="async" />
        <img src={`${base}family/tamper.webp`} alt={log.tamperedAlt} aria-hidden={!tampered} width="554" height="1200" loading="lazy" decoding="async" />
      </div>
      <figcaption className="family-log__side">
        <p className="tag">{log.heading}</p>
        <ol className="chain" aria-label={log.chainLabel}>
          {[1, 2, 3, 4, 5].map((n) => (
            <li key={n} className={tampered && n === 2 ? "is-changed" : tampered && n > 2 ? "is-after" : undefined}>
              #{n}
              {tampered && n === 2 && <span className="visually-hidden"> (changed)</span>}
            </li>
          ))}
        </ol>
        <div aria-live="polite">
          <p className="family-log__label">{tampered ? log.tamperedLabel : log.intactLabel}</p>
          <p className="family-log__note">{tampered ? log.tamperedNote : log.intactNote}</p>
        </div>
        <button type="button" className="button button--secondary family-log__button" aria-pressed={tampered} onClick={() => setTampered(!tampered)}>
          {tampered ? log.resetButton : log.tamperButton}
        </button>
      </figcaption>
    </figure>
  );
}

export function Families() {
  return (
    <section id="families" className="section families" aria-labelledby="families-title">
      <div className="container families__grid">
        <div className="families__text">
          <SectionHead id="families-title" tag={families.tag} heading={families.heading} accent={families.accent}>
            <p className="lead">{families.intro}</p>
          </SectionHead>
          <ul className="families__points" role="list">
            {families.points.map((point) => (
              <li key={point.title} className="families__point">
                <h3 className="families__point-title">{point.title}</h3>
                <p className="families__point-body">{point.body}</p>
              </li>
            ))}
          </ul>
          {links.dashboardDemoUrl && (
            <p className="families__cta">
              <a className="button button--secondary" href={links.dashboardDemoUrl}>
                {families.dashboardCta}
              </a>
            </p>
          )}
        </div>
        <TamperLog />
      </div>
    </section>
  );
}
