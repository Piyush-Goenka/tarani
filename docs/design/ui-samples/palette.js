/*
  Colour options for the Co-helper samples. Load it in <head>, right after the stylesheets, so the
  palette is set before the first paint.
    ?palette=makhan|pudina|aam|gulabi   picks one (otherwise the last one chosen, else Makhan, the chosen one)
    ?bare=1 or ?shot=1, or running inside an iframe     hides the floating switcher
  The choice is remembered in this browser only (localStorage), as a convenience.
*/
(function () {
  "use strict";

  var PALETTES = [
    { id: "makhan", name: "Makhan", tone: "light", sw: "linear-gradient(135deg, #e9e6df 0 50%, #ffd23f 50% 100%)" },
    { id: "pudina", name: "Pudina", tone: "light", sw: "linear-gradient(135deg, #9fe0c4 0 50%, #ff8f6b 50% 100%)" },
    { id: "aam", name: "Aam", tone: "light", sw: "linear-gradient(135deg, #a5d6a7 0 50%, #ff9933 50% 100%)" },
    { id: "gulabi", name: "Gulabi", tone: "light", sw: "linear-gradient(135deg, #9dd6c6 0 50%, #f47ba0 50% 100%)" },
  ];
  var KEY = "cohelper-palette";
  var params = new URLSearchParams(location.search);

  function valid(id) {
    return PALETTES.some(function (p) {
      return p.id === id;
    });
  }

  var chosen = params.get("palette");
  if (!valid(chosen)) {
    try {
      chosen = localStorage.getItem(KEY);
    } catch (e) {
      chosen = null;
    }
  }
  if (!valid(chosen)) chosen = PALETTES[0].id;

  function setRoot(id) {
    var p = PALETTES.filter(function (x) {
      return x.id === id;
    })[0];
    document.documentElement.dataset.palette = id;
    document.documentElement.dataset.tone = p.tone;
  }
  setRoot(chosen);

  var buttons = [];
  var nameEl = null;

  function apply(id, remember) {
    if (!valid(id)) return;
    setRoot(id);
    buttons.forEach(function (b) {
      b.setAttribute("aria-pressed", String(b.dataset.id === id));
    });
    if (nameEl) {
      nameEl.textContent = PALETTES.filter(function (p) {
        return p.id === id;
      })[0].name;
    }
    if (remember) {
      try {
        localStorage.setItem(KEY, id);
      } catch (e) {
        /* private window: the choice just is not remembered */
      }
      var url = new URL(location.href);
      url.searchParams.set("palette", id);
      history.replaceState(null, "", url);
    }
    // Pages inside this one (the phone-width frames) follow along.
    Array.prototype.forEach.call(document.querySelectorAll("iframe"), function (f) {
      try {
        f.contentWindow.postMessage({ type: "cohelper-palette", id: id }, "*");
      } catch (e) {
        /* frame not ready */
      }
    });
  }

  window.addEventListener("message", function (e) {
    if (e.data && e.data.type === "cohelper-palette") apply(e.data.id, false);
  });

  var inFrame = false;
  try {
    inFrame = window.self !== window.top;
  } catch (e) {
    inFrame = true;
  }
  var hide = inFrame || params.get("bare") === "1" || params.get("shot") === "1";

  function build() {
    if (hide) return;
    var bar = document.createElement("div");
    bar.className = "palette-switch";
    bar.setAttribute("role", "group");
    bar.setAttribute("aria-label", "Colours");
    var label = document.createElement("span");
    label.className = "palette-switch__label";
    label.textContent = "Colours";
    bar.appendChild(label);
    PALETTES.forEach(function (p) {
      var b = document.createElement("button");
      b.type = "button";
      b.dataset.id = p.id;
      b.title = p.name;
      b.setAttribute("aria-label", p.name);
      b.style.setProperty("--sw", p.sw);
      b.addEventListener("click", function () {
        apply(p.id, true);
      });
      buttons.push(b);
      bar.appendChild(b);
    });
    nameEl = document.createElement("span");
    nameEl.className = "palette-switch__name";
    nameEl.setAttribute("aria-live", "polite");
    bar.appendChild(nameEl);
    document.body.appendChild(bar);
    apply(document.documentElement.dataset.palette, false);
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", build);
  else build();

  window.CoPalette = { list: PALETTES, apply: apply };
})();
