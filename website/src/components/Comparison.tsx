import { comparison, comparisonSection } from "../content";
import { BrandedCopy } from "./BrandedCopy";

// A real table. Narrow screens restack each row into a block; the explicit roles keep the
// table semantics when the display changes.
export function Comparison() {
  const { columns } = comparisonSection;
  return (
    <section id="compare" className="section compare" aria-labelledby="compare-title">
      <div className="container">
        <header className="section-head">
          <h2 id="compare-title">{comparisonSection.heading}</h2>
          <p className="lead">{comparisonSection.intro}</p>
        </header>
        <table className="compare__table" role="table">
          <caption className="compare__caption">
            <span className="visually-hidden">{comparisonSection.heading}.</span> {comparisonSection.checked}
          </caption>
          <thead className="compare__head" role="rowgroup">
            <tr className="compare__row" role="row">
              <th className="compare__cell compare__colhead" scope="col" role="columnheader">
                {columns.assistant}
              </th>
              <th className="compare__cell compare__colhead" scope="col" role="columnheader">
                {columns.builtFor}
              </th>
              <th className="compare__cell compare__colhead" scope="col" role="columnheader">
                {columns.source}
              </th>
            </tr>
          </thead>
          <tbody className="compare__body" role="rowgroup">
            {comparison.map((row) => (
              <tr key={row.assistant} className="compare__row" role="row">
                <th className="compare__cell compare__assistant" scope="row" role="rowheader">
                  {row.assistant}
                </th>
                <td className="compare__cell compare__built-for" role="cell">
                  {row.builtFor}
                </td>
                <td className="compare__cell compare__source" role="cell">
                  <span className="compare__label" aria-hidden="true">
                    {columns.source}
                  </span>{" "}
                  <a className="compare__link" href={row.source.url}>
                    {row.source.title}
                  </a>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="compare__ours"><BrandedCopy>{comparisonSection.ourLine}</BrandedCopy></p>
      </div>
    </section>
  );
}
