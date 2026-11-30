import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from "react";
import { problem, refNumber, stats } from "../content";
import type { Source } from "../types";
import "../styles/numbers.css";

const DEVANAGARI = "०१२३४५६७८९";
/** 3 -> "३", for the deck's numbered lists. */
export const devanagari = (n: number) => String(n).replace(/\d/g, (d) => DEVANAGARI[Number(d)]);

const reducedMotion = () =>
  typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)").matches === true;

/** True once the element has scrolled into view. Without IntersectionObserver or with reduced motion it starts true. */
export function useInView<T extends Element>() {
  const ref = useRef<T>(null);
  const [inView, setInView] = useState(() => typeof IntersectionObserver === "undefined" || reducedMotion());
  useEffect(() => {
    const el = ref.current;
    if (inView || !el) return;
    const io = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          setInView(true);
          io.disconnect();
        }
      },
      { threshold: 0.2 },
    );
    io.observe(el);
    return () => io.disconnect();
  }, [inView]);
  return [ref, inView] as const;
}

/** 0 to 1 over 1.4s (ease-out) once `active`; 1 straight away if it starts active. */
function useProgress(active: boolean) {
  const [p, setP] = useState(active ? 1 : 0);
  useEffect(() => {
    if (!active) return;
    // A 30ms timer rather than rAF, so headless screenshots and throttled tabs still finish.
    const t0 = Date.now();
    const id = setInterval(() => {
      const x = Math.min(1, (Date.now() - t0) / 1400);
      setP(1 - (1 - x) ** 3);
      if (x === 1) clearInterval(id);
    }, 30);
    return () => clearInterval(id);
  }, [active]);
  return p;
}

/** The deck's slide header: small terracotta tag, Tiro heading with an italic accent. */
export function SectionHead({ id, tag, heading, accent, children }: {
  id: string; tag: string; heading: string; accent?: string; children?: ReactNode;
}) {
  return (
    <header className="section-head deck-head">
      <p className="tag">{tag}</p>
      <h2 id={id}>{heading}{accent && <> <em>{accent}</em></>}</h2>
      {children}
    </header>
  );
}

/** A deck-style footnote: "[1] Source title", linking to the source itself. */
export function Footnote({ source, note }: { source: Source; note?: string }) {
  return (
    <a className="footnote" href={source.url}>
      {note && <>{note} </>}<b>[{refNumber(source)}]</b> {source.title}
    </a>
  );
}

function Person({ filled, i }: { filled: boolean; i: number }) {
  return (
    <svg className={`person${filled ? " is-filled" : ""}`} style={{ "--i": i } as CSSProperties} viewBox="0 0 24 34" aria-hidden="true">
      <circle cx="12" cy="7" r="6" />
      <path d="M1 34V23a11 11 0 0 1 22 0v11z" />
    </svg>
  );
}

export function Numbers() {
  const [ref, inView] = useInView<HTMLElement>();
  const p = useProgress(inView);

  return (
    <section ref={ref} id="numbers" className={`section numbers${inView ? " is-in" : ""}`} aria-labelledby="numbers-title">
      <div className="container">
        <SectionHead id="numbers-title" tag={problem.tag} heading={problem.heading} accent={problem.accent} />
        <ul className="numbers__grid" role="list">
          {stats.map((stat) => {
            const max = Math.max(...(stat.bars ?? []).map((b) => b.value));
            return (
              <li key={stat.value} className={`numbers__stat${stat.people ? "" : " numbers__stat--count"}`}>
                <p className="numbers__value">
                  <span aria-hidden="true">
                    {stat.people ? (
                      <>{stat.people.filled}<small>in</small>{stat.people.total}</>
                    ) : stat.count ? (
                      <>{stat.count.prefix}{Math.round(stat.count.to * p).toLocaleString("en-IN")}<small>{stat.count.unit}</small></>
                    ) : stat.value}
                  </span>
                  <span className="visually-hidden">{stat.value}</span>
                </p>
                <p className="numbers__label">{stat.label}</p>
                {stat.bars && (
                  <div className="numbers__bars" aria-hidden="true">
                    {stat.bars.map((bar) => (
                      <div key={bar.label} className="numbers__bar" style={{ "--w": `${(bar.value / max) * 100}%` } as CSSProperties}>
                        <span>{bar.label}</span><i /><b>{bar.text}</b>
                      </div>
                    ))}
                  </div>
                )}
                {stat.people && (
                  <div className="numbers__people" aria-hidden="true">
                    {Array.from({ length: stat.people.total }, (_, i) => (
                      <Person key={i} i={i} filled={i < stat.people!.filled} />
                    ))}
                  </div>
                )}
                <p className="numbers__source"><Footnote source={stat.source} /></p>
              </li>
            );
          })}
        </ul>
        <div className="numbers__quote">
          <blockquote><p>{problem.quote}</p></blockquote>
          <p>{problem.quoteNote}</p>
        </div>
      </div>
    </section>
  );
}
