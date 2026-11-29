import { builtWith } from "../content";
import { BrandedCopy } from "./BrandedCopy";

export function BuiltWith() {
  return (
    <section id="built-with" className="section colophon built-with" aria-labelledby="built-with-title">
      <div className="container colophon__grid">
        <h2 id="built-with-title" className="colophon__title">
          {builtWith.heading}
        </h2>
        <div className="colophon__body">
          <dl className="built-with__list">
            {builtWith.items.map((item) => (
              <div key={item.name} className="built-with__item">
                <dt className="built-with__name">{item.name}</dt>
                <dd className="built-with__role"><BrandedCopy>{item.role}</BrandedCopy></dd>
              </div>
            ))}
          </dl>
          <p className="built-with__hackathon">{builtWith.hackathon}</p>
        </div>
      </div>
    </section>
  );
}
