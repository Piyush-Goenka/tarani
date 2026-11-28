import { safety } from "../content";

export function Safety() {
  return (
    <section id="safety" className="section safety" aria-labelledby="safety-title">
      <div className="container">
        <header className="section-head">
          <h2 id="safety-title">{safety.heading}</h2>
          <p className="lead">{safety.intro}</p>
        </header>
        <div className="safety__grid">
          <ul className="safety__rules" role="list">
            {safety.rules.map((rule) => (
              <li key={rule.title} className="safety__rule">
                <h3 className="safety__rule-title">{rule.title}</h3>
                <p className="safety__rule-body">{rule.body}</p>
              </li>
            ))}
          </ul>
          <div className="safety__privacy">
            <h3 className="safety__privacy-title">{safety.privacyHeading}</h3>
            {safety.privacy.map((line) => (
              <p key={line} className="safety__privacy-line">
                {line}
              </p>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
