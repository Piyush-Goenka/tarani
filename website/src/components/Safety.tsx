import { safety } from "../content";
import { devanagari, SectionHead } from "./Numbers";

export function Safety() {
  return (
    <section id="safety" className="section safety" aria-labelledby="safety-title">
      <div className="container">
        <SectionHead id="safety-title" tag={safety.tag} heading={safety.heading} accent={safety.accent}>
          <p className="lead">{safety.intro}</p>
        </SectionHead>
        <ol className="safety__rules" role="list">
          {safety.rules.map((rule, i) => (
            <li key={rule.title} className="safety__rule">
              <span className="numeral" aria-hidden="true">{devanagari(i + 1)}</span>
              <h3>{rule.title}</h3>
              <p>{rule.body}</p>
            </li>
          ))}
        </ol>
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
