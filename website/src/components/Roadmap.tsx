import { roadmapSection } from "../content";

// STUB (sections agent replaces). Contract: export Roadmap(), no props, renders its own <section>.
export function Roadmap() {
  return (
    <section id="roadmap" className="section " aria-labelledby="roadmap-title">
      <div className="container">
        <h2 id="roadmap-title">{roadmapSection.heading}</h2>
      </div>
    </section>
  );
}
