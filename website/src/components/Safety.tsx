import { safety } from "../content";

// STUB (sections agent replaces). Contract: export Safety(), no props, renders its own <section>.
export function Safety() {
  return (
    <section id="safety" className="section " aria-labelledby="safety-title">
      <div className="container">
        <h2 id="safety-title">{safety.heading}</h2>
      </div>
    </section>
  );
}
