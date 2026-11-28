import { comparisonSection } from "../content";

// STUB (sections agent replaces). Contract: export Comparison(), no props, renders its own <section>.
export function Comparison() {
  return (
    <section id="compare" className="section " aria-labelledby="compare-title">
      <div className="container">
        <h2 id="compare-title">{comparisonSection.heading}</h2>
      </div>
    </section>
  );
}
