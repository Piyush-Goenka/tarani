import { families, links } from "../content";
import { FamilyPhone } from "./FamilyPhone";

export function Families() {
  return (
    <section id="families" className="section section--dark families" aria-labelledby="families-title">
      <div className="container families__grid">
        <div className="families__text">
          <header className="section-head families__head">
            <h2 id="families-title">{families.heading}</h2>
            <p className="lead">{families.intro}</p>
          </header>
          <ul className="families__points" role="list">
            {families.points.map((point) => (
              <li key={point.title} className="families__point">
                <h3 className="families__point-title">{point.title}</h3>
                <p className="families__point-body">{point.body}</p>
              </li>
            ))}
          </ul>
          {links.dashboardDemoUrl && (
            <p className="families__cta">
              <a className="button button--secondary" href={links.dashboardDemoUrl}>
                {families.dashboardCta}
              </a>
            </p>
          )}
        </div>
        <div className="families__phone">
          <FamilyPhone />
        </div>
      </div>
    </section>
  );
}
