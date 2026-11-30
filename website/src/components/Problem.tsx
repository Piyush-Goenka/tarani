import { impact } from "../content";
import { Footnote, SectionHead } from "./Numbers";

// The deck's impact slide: one day with Sahay, and the scam money it keeps away from.
export function Problem() {
  const { scam } = impact;
  return (
    <section id="impact" className="section impact" aria-labelledby="impact-title">
      <div className="container">
        <SectionHead id="impact-title" tag={impact.tag} heading={impact.heading} accent={impact.accent} />
        <div className="impact__grid">
          <dl className="impact__day">
            {impact.day.map((d) => (
              <div key={d.when}>
                <dt>{d.when}</dt>
                <dd>{d.body}</dd>
              </div>
            ))}
          </dl>
          <div className="impact__scam">
            <p className="impact__value">{scam.value}<span>{scam.label}</span></p>
            <div>
              <p>{scam.body}</p>
              <p className="impact__sources">
                {scam.sources.map((s) => <Footnote key={s.source.url} source={s.source} note={s.note} />)}
              </p>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
