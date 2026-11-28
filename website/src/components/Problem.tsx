import { problem, stats } from "../content";

// Each number and its sentence read as one sentence; the source sits under it.
export function Problem() {
  return (
    <section id="problem" className="section problem" aria-labelledby="problem-title">
      <div className="container">
        <header className="section-head">
          <h2 id="problem-title">{problem.heading}</h2>
          <p className="lead">{problem.intro}</p>
        </header>
        <ul className="problem__stats" role="list">
          {stats.map((stat) => (
            <li key={stat.value} className="problem__stat">
              <span className="problem__value">{stat.value}</span>{" "}
              <span className="problem__label">{stat.label}</span>{" "}
              <span className="problem__source">
                <a className="problem__link" href={stat.source.url}>
                  {stat.source.title} ({stat.source.year})
                </a>
              </span>
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
