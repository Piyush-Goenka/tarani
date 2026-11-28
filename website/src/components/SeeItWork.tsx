import { seeItWork } from "../content";

// STUB (flow agent replaces). Contract: export SeeItWork(), no props. Renders the whole section:
// <section id="see-it-work" className="section section--sky" aria-labelledby="see-it-work-title">.
export function SeeItWork() {
  return (
    <section id="see-it-work" className="section section--sky" aria-labelledby="see-it-work-title">
      <div className="container">
        <header className="section-head">
          <h2 id="see-it-work-title">{seeItWork.heading}</h2>
          <p className="lead">{seeItWork.intro}</p>
        </header>
      </div>
    </section>
  );
}
