import { roadmap, roadmapSection } from "../content";

export function Roadmap() {
  return (
    <section id="roadmap" className="section colophon roadmap" aria-labelledby="roadmap-title">
      <div className="container colophon__grid">
        <h2 id="roadmap-title" className="colophon__title">
          {roadmapSection.heading}
        </h2>
        <ul className="colophon__body roadmap__list">
          {roadmap.map((item) => (
            <li key={item} className="roadmap__item">
              {item}
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
