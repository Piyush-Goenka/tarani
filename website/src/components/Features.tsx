import { featuresSection } from "../content";

// STUB (sections agent replaces). Contract: export Features(), no props, renders its own <section>.
export function Features() {
  return (
    <section id="features" className="section " aria-labelledby="features-title">
      <div className="container">
        <h2 id="features-title">{featuresSection.heading}</h2>
      </div>
    </section>
  );
}
