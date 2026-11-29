import { safety } from "../content";
import { FeatureIcon } from "./Icons";

export function Safety() {
  return (
    <section id="safety" className="section safety" aria-labelledby="safety-title">
      <div className="container">
        <header className="section-head">
          <h2 id="safety-title">{safety.heading}</h2>
          <p className="lead">{safety.intro}</p>
        </header>
        <ul className="safety__rules" role="list">
          {safety.rules.map((rule) => (
            <li key={rule.title} className="safety__rule">
              <span className="safety__icon" aria-hidden="true">
                {rule.icon === "stop" ? <span className="safety__stop" /> : <FeatureIcon name={rule.icon} />}
              </span>
              <h3>{rule.title}</h3>
              <p>{rule.body}</p>
            </li>
          ))}
        </ul>
        <div className="safety__questions">
          <h3>{safety.questionsHeading}</h3>
          <div className="safety__answers">
            {safety.questions.map(({ question, answer }) => (
              <details key={question}>
                <summary>{question}</summary>
                <p>{answer}</p>
              </details>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
