import { Comparison } from "./components/Comparison";
import { Families } from "./components/Families";
import { Features } from "./components/Features";
import { Hero } from "./components/Hero";
import { Problem } from "./components/Problem";
import { Roadmap } from "./components/Roadmap";
import { Safety } from "./components/Safety";
import { SeeItWork } from "./components/SeeItWork";
import { SiteFooter } from "./components/SiteFooter";
import { SiteHeader } from "./components/SiteHeader";
import { footer, hero, pages, sources } from "./content";
import type { SitePage } from "./content";

export default function App({ page = "home" }: { page?: SitePage }) {
  return (
    <div id="top">
      <SiteHeader page={page} />
      <main id="main">
        {page === "home" ? (
          <>
            <Hero />
            <SeeItWork />
            <Families />
            <Safety />
            <section className="section closing" aria-labelledby="closing-title">
              <div className="container closing__inner">
                <h2 id="closing-title">{footer.closingHeading}</h2>
                <a className="button button--primary" href={hero.primaryHref}>{hero.primaryCta}</a>
              </div>
            </section>
          </>
        ) : (
          <>
            <header className="container page-intro">
              <h1>{pages[page].title}</h1>
              <p className="lead">{pages[page].description}</p>
            </header>
            {page === "project" ? (
              <>
                <Features />
                <Problem />
                <Comparison />
                <Roadmap />
              </>
            ) : (
              <ol className="container sources-list" role="list">
                {sources.map((source) => (
                  <li key={source.url}><a href={source.url}>{source.title}</a><span>{source.year}</span></li>
                ))}
              </ol>
            )}
          </>
        )}
      </main>
      <SiteFooter page={page} />
    </div>
  );
}
