import type { CSSProperties } from "react";
import { market, roadmap, roadmapSection } from "../content";
import { devanagari, Footnote, SectionHead, useInView } from "./Numbers";

// The deck's market and launch slide, then what is built and what comes next.
export function Roadmap() {
  const [ref, inView] = useInView<HTMLDivElement>();
  return (
    <section id="plan" className="section plan" aria-labelledby="plan-title">
      <div className="container">
        <SectionHead id="plan-title" tag={market.tag} heading={market.heading} accent={market.accent} />
        <div className="plan__grid">
          <div ref={ref} className={`plan__reach${inView ? " is-in" : ""}`}>
            <h3 className="tag">{market.reachHeading}</h3>
            <ul role="list">
              {market.reach.map((r) => (
                <li key={r.unit}>
                  <p className="plan__value">{r.value} <span>{r.unit}</span></p>
                  {r.share && <span className="plan__bar" style={{ "--w": `${r.share}%` } as CSSProperties} aria-hidden="true" />}
                  <p className="plan__note">
                    {r.note}{" "}
                    {r.source && <Footnote source={r.source} />}
                    {r.estimate && <span className="plan__estimate">{r.estimate}</span>}
                  </p>
                </li>
              ))}
            </ul>
          </div>
          <div className="plan__launch">
            <h3 className="tag">{market.launchHeading}</h3>
            <ol role="list">
              {market.launch.map((step, i) => (
                <li key={step.title}>
                  <span className="numeral" aria-hidden="true">{devanagari(i + 1)}</span>
                  <div>
                    <h4>{step.title}{step.when && <span> {step.when}</span>}</h4>
                    <p>{step.body}</p>
                  </div>
                </li>
              ))}
            </ol>
            <ul className="plan__cards" role="list">
              {market.cards.map((card) => (
                <li key={card.tag} className="deck-card">
                  <p className="tag">{card.tag}</p>
                  <h4>{card.title}</h4>
                  <p>{card.body}</p>
                </li>
              ))}
            </ul>
          </div>
        </div>
        <h3 className="plan__roadmap-title">{roadmapSection.heading}</h3>
        <ol className="plan__roadmap" role="list">
          {roadmap.map((col) => (
            <li key={col.stage} className={`plan__stage plan__stage--${col.stage.toLowerCase()}`}>
              <h4>{col.stage}{col.note && <span> {col.note}</span>}</h4>
              <ul role="list">
                {col.items.map((item) => <li key={item}>{item}</li>)}
              </ul>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}
