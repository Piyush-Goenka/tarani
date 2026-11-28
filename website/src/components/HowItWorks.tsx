import { howItWorks } from "../content";

// STUB (sections agent replaces). Contract: export HowItWorks(), no props, renders its own <section>.
export function HowItWorks() {
  return (
    <section id="how-it-works" className="section section--sky" aria-labelledby="how-it-works-title">
      <div className="container">
        <h2 id="how-it-works-title">{howItWorks.heading}</h2>
      </div>
    </section>
  );
}
