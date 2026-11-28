import { builtWith } from "../content";

// STUB (sections agent replaces). Contract: export BuiltWith(), no props, renders its own <section>.
export function BuiltWith() {
  return (
    <section id="built-with" className="section " aria-labelledby="built-with-title">
      <div className="container">
        <h2 id="built-with-title">{builtWith.heading}</h2>
      </div>
    </section>
  );
}
