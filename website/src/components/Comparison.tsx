import { comparison, comparisonSection } from "../content";
import { BrandedCopy } from "./BrandedCopy";
import { Footnote, SectionHead } from "./Numbers";

// Who it is for, then the deck's "what she can try today" table. Both tables restack into
// blocks on narrow screens; the explicit roles keep the table semantics when the display changes.
export function Comparison() {
  const { columns, audience, tableColumns, table } = comparisonSection;
  return (
    <section id="compare" className="section compare" aria-labelledby="compare-title">
      <div className="container">
        <SectionHead id="compare-title" tag={comparisonSection.tag} heading={comparisonSection.heading} accent={comparisonSection.accent} />
        <ul className="audience" role="list">
          {audience.map((a) => (
            <li key={a.title} className={`deck-card deck-card--${a.tone}`}>
              <h3>{a.title}</h3>
              <p className="tag">{a.tag}</p>
              <p>{a.body}</p>
              {a.stat && (
                <p className="audience__stat">
                  <b>{a.stat.value}</b> {a.stat.label} <Footnote source={a.stat.source} />
                </p>
              )}
            </li>
          ))}
        </ul>
        <table className="options" role="table">
          <caption className="visually-hidden">{comparisonSection.tableCaption}</caption>
          <thead role="rowgroup">
            <tr role="row">
              {tableColumns.map((c) => <th key={c} scope="col" role="columnheader">{c}</th>)}
            </tr>
          </thead>
          <tbody role="rowgroup">
            {table.map((row, r) => (
              <tr key={row.name} role="row" className={r === table.length - 1 ? "options__ours" : undefined}>
                <th scope="row" role="rowheader">{row.name}</th>
                {row.cells.map(([yes, text], i) => (
                  <td key={i} role="cell" data-label={tableColumns[i + 1]} className={yes ? "is-yes" : undefined}>{text}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
        <details className="compare__more">
          <summary>{comparisonSection.assistantsSummary}</summary>
          <p className="lead">{comparisonSection.intro}</p>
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
        </details>
      </div>
    </section>
  );
}
