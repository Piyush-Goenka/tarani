import { features, featuresSection } from "../content";
import { FeatureIcon } from "./Icons";

export function Features() {
  return (
    <section id="features" className="section features" aria-labelledby="features-title">
      <div className="container">
        <header className="section-head">
          <h2 id="features-title">{featuresSection.heading}</h2>
        </header>
        <ul className="features__grid" role="list">
          {features.map((feature) => (
            <li key={feature.title} className="features__item">
              <FeatureIcon name={feature.icon} className="features__icon" />
              <h3 className="features__title">{feature.title}</h3>
              <p className="features__body">{feature.body}</p>
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
