import { problem } from "../content";

// STUB (sections agent replaces). Contract: export Problem(), no props, renders its own <section>.
export function Problem() {
  return (
    <section id="problem" className="section " aria-labelledby="problem-title">
      <div className="container">
        <h2 id="problem-title">{problem.heading}</h2>
      </div>
    </section>
  );
}
