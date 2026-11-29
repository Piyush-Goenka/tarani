import { howItWorks } from "../content";
import { BrandedCopy } from "./BrandedCopy";

// Who says each example line, so it carries that speaker's colour: the parent's request,
// Co-helper's read-back, then the done notice.
const VOICES = ["parent", "cohelper", "done"] as const;

export function HowItWorks() {
  return (
    <section id="how-it-works" className="section section--sky how" aria-labelledby="how-it-works-title">
      <div className="container">
        <header className="section-head">
          <h2 id="how-it-works-title">{howItWorks.heading}</h2>
        </header>
        <ol className="how__steps" role="list">
          {howItWorks.steps.map((step, i) => (
            <li key={step.title} className="how__step">
              <span className="how__num" aria-hidden="true">
                {i + 1}
              </span>
              <h3 className="how__title">{step.title}</h3>
              <p className="how__body"><BrandedCopy>{step.body}</BrandedCopy></p>
              <div className={`how__say how__say--${VOICES[i] ?? "plain"}`}>
                <p className="how__line" lang={step.example.lang}>
                  {step.example.text}
                </p>
                {step.example.gloss && <p className="how__gloss">{step.example.gloss}</p>}
              </div>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}
