import { useState } from "react";
import type { KeyboardEvent } from "react";
import { flows, seeItWork } from "../content";
import type { Flow, PhoneLang } from "../types";
import { FlowPlayer } from "./FlowPlayer";

export function SeeItWork() {
  const [kind, setKind] = useState<Flow["kind"]>("ride");
  const [language, setLanguage] = useState<PhoneLang>("hi");
  const [started, setStarted] = useState(false);
  const ride = flows.find((item) => item.kind === "ride" && item.lang === language)!;
  const flow = kind === "ride" ? ride : flows.find((item) => item.kind === kind)!;

  function selectFlow(selected: Flow["kind"]) {
    setKind(selected);
    setStarted(true);
  }

  function handleTabs(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const length = seeItWork.tabs.length;
    const positions: Record<string, number> = {
      ArrowLeft: (index + length - 1) % length,
      ArrowRight: (index + 1) % length,
      Home: 0,
      End: length - 1,
    };
    const next = positions[event.key];
    if (typeof next !== "number") return;
    event.preventDefault();
    selectFlow(seeItWork.tabs[next].kind);
    event.currentTarget.parentElement?.querySelectorAll<HTMLButtonElement>("[role='tab']")[next]?.focus();
  }

  return (
    <section id="see-it-work" className="section demo" aria-labelledby="see-it-work-title">
      <div className="container">
        <header id="how-it-works" className="section-head">
          <h2 id="see-it-work-title">{seeItWork.heading}</h2>
          <p className="lead">{seeItWork.intro}</p>
        </header>
        <div className="demo__workbench">
          <div className="flow-tabs" role="tablist" aria-labelledby="see-it-work-title">
            {seeItWork.tabs.map((tab, index) => (
              <button
                type="button"
                key={tab.kind}
                id={`demo-tab-${tab.kind}`}
                role="tab"
                aria-selected={kind === tab.kind}
                aria-controls={`demo-panel-${tab.kind}`}
                tabIndex={kind === tab.kind ? 0 : -1}
                className="flow-tabs__tab"
                onClick={() => selectFlow(tab.kind)}
                onKeyDown={(event) => handleTabs(event, index)}
              >
                {tab.kind === "ride" ? ride.title : tab.label}
              </button>
            ))}
          </div>
          {seeItWork.tabs.map((tab) => (
            <div
              key={tab.kind}
              id={`demo-panel-${tab.kind}`}
              role="tabpanel"
              aria-labelledby={`demo-tab-${tab.kind}`}
              hidden={kind !== tab.kind}
              className="flow-panel"
              tabIndex={0}
            >
              {kind === tab.kind && (
                <>
                  {kind === "ride" && (
                    <fieldset className="flow-languages">
                      <legend>{seeItWork.languageLabel}</legend>
                      {seeItWork.languages.map(({ lang, label }) => (
                        <label key={lang} className="flow-languages__option">
                          <input
                            type="radio"
                            name="ride-language"
                            value={lang}
                            checked={language === lang}
                            onChange={() => { setLanguage(lang); setStarted(true); }}
                          />
                          <span lang={lang}>{label}</span>
                        </label>
                      ))}
                    </fieldset>
                  )}
                  <FlowPlayer key={flow.id} flow={flow} autoPlay={started} />
                </>
              )}
            </div>
          ))}
        </div>
        <p className="flow-note">{seeItWork.note}</p>
      </div>
    </section>
  );
}
