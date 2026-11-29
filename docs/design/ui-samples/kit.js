/*
  Shared behaviour for the Co-helper samples.

  CoKit.mountMic(host, options) builds the mic with its ring of scripts and returns
  { el, setLang(code), setState(state), setLabel(text), setLevel(0..1), hold(on), useRealMic(), stopRealMic() }.
    options: { size = 300, lang = "hi", label = "...", onPress = () => {} }
    states:  "idle" | "listening" | "thinking" | "speaking"
  While listening with no setLevel calls, the ring draws a speech-like level by itself.
  hold(true) freezes the listening ring on one full frame (for paused players and still frames); hold(false) lets it move again.

  CoKit.phone(innerHtml, { time = "11:30", theme }) returns the markup of a phone frame.
*/
(function () {
  "use strict";

  // "Speak", politely, in ten scripts plus English. Drafts other than Hindi need a native speaker.
  const WORDS = [
    { lang: "hi", text: "बोलिए" },
    { lang: "bn", text: "বলুন" },
    { lang: "ta", text: "சொல்லுங்கள்" },
    { lang: "te", text: "చెప్పండి" },
    { lang: "en", text: "Speak" },
    { lang: "kn", text: "ಹೇಳಿ" },
    { lang: "ml", text: "പറയൂ" },
    { lang: "gu", text: "બોલો" },
    { lang: "pa", text: "ਬੋਲੋ" },
    { lang: "or", text: "କୁହନ୍ତୁ" },
    { lang: "mr", text: "बोला" },
  ];

  const MIC_SVG =
    '<svg viewBox="0 0 48 48" aria-hidden="true"><rect x="16" y="5" width="16" height="25" rx="8" fill="currentColor"/>' +
    '<path d="M10 22a14 14 0 0 0 28 0" fill="none" stroke="currentColor" stroke-width="3.5" stroke-linecap="round"/>' +
    '<path d="M24 36v7M17 43h14" stroke="currentColor" stroke-width="3.5" stroke-linecap="round"/></svg>';

  const SPEAKER_SVG =
    '<svg viewBox="0 0 48 48" aria-hidden="true"><path d="M8 18h8l11-9v30l-11-9H8z" fill="currentColor"/>' +
    '<path d="M33 17a10 10 0 0 1 0 14M38 12a17 17 0 0 1 0 24" fill="none" stroke="currentColor" stroke-width="3.5" stroke-linecap="round"/></svg>';

  const BAR_COUNT = 60;

  function mountMic(host, options) {
    const opts = Object.assign({ size: 300, lang: "hi", label: "बोलिए", onPress: function () {} }, options || {});
    const size = opts.size;
    const disc = size * 0.6;
    const wordRadius = size / 2 - 13;
    const barInner = disc / 2 + 7;
    const barMax = wordRadius - 14 - barInner;

    const root = document.createElement("div");
    root.className = "comic";
    root.dataset.state = "idle";
    root.style.setProperty("--size", size + "px");
    root.innerHTML =
      '<div class="comic__ring"></div><div class="comic__bars"></div>' +
      '<span class="comic__ripple"></span><span class="comic__ripple"></span><span class="comic__ripple"></span>' +
      '<button type="button" class="comic__disc"><span class="comic__glyph">' +
      MIC_SVG +
      '</span><span class="comic__dots" aria-hidden="true"><i></i><i></i><i></i></span>' +
      '<span class="comic__label"></span></button>';
    host.appendChild(root);

    const ring = root.querySelector(".comic__ring");
    const bars = root.querySelector(".comic__bars");
    const button = root.querySelector(".comic__disc");
    const glyph = root.querySelector(".comic__glyph");
    const label = root.querySelector(".comic__label");
    button.addEventListener("click", function () {
      opts.onPress();
    });

    const wordEls = WORDS.map(function (w) {
      const span = document.createElement("span");
      span.className = "comic__word";
      span.lang = w.lang;
      span.textContent = w.text;
      span.setAttribute("aria-hidden", "true");
      ring.appendChild(span);
      return span;
    });
    const sepEls = WORDS.map(function () {
      const dot = document.createElement("span");
      dot.className = "comic__sep";
      ring.appendChild(dot);
      return dot;
    });

    const barEls = [];
    for (let i = 0; i < BAR_COUNT; i++) {
      const bar = document.createElement("span");
      bar.className = "comic__bar";
      bar.style.height = barMax + "px";
      bar.style.top = "calc(50% - " + barMax + "px)";
      bars.appendChild(bar);
      barEls.push(bar);
    }
    const phases = barEls.map(function () {
      return Math.random() * Math.PI * 2;
    });
    const speeds = barEls.map(function () {
      return 5 + Math.random() * 7;
    });

    let lang = opts.lang;
    let spans = null; // angle span of each word, in degrees, measured once fonts are ready
    let gapDeg = 0;

    function measure() {
      const circumference = 2 * Math.PI * wordRadius;
      const widths = wordEls.map(function (el) {
        return el.offsetWidth || 50; // layout width, unaffected by the rotation
      });
      const total = widths.reduce(function (a, b) {
        return a + b;
      }, 0);
      const gapPx = Math.max(10, (circumference - total) / WORDS.length);
      gapDeg = (gapPx / circumference) * 360;
      spans = widths.map(function (w) {
        return (w / circumference) * 360;
      });
    }

    // Lay the words around the circle with the chosen language at twelve o'clock. instant: no fly-in
    // (first mount and font swap); only a language change animates the ring.
    function layout(instant) {
      if (!spans) measure();
      const moving = wordEls.concat(sepEls);
      if (instant) moving.forEach(function (el) { el.style.transition = "none"; });
      const start = Math.max(
        0,
        WORDS.findIndex(function (w) {
          return w.lang === lang;
        })
      );
      let angle = -spans[start] / 2;
      for (let k = 0; k < WORDS.length; k++) {
        const i = (start + k) % WORDS.length;
        const center = angle + spans[i] / 2;
        place(wordEls[i], center, wordRadius, true);
        angle += spans[i];
        place(sepEls[i], angle + gapDeg / 2, wordRadius, false);
        angle += gapDeg;
        wordEls[i].classList.toggle("is-active", i === start);
      }
      barEls.forEach(function (bar, i) {
        bar.dataset.angle = String((360 / BAR_COUNT) * i);
      });
      if (instant) {
        void ring.offsetWidth; // commit the new places before transitions come back
        requestAnimationFrame(function () {
          moving.forEach(function (el) { el.style.transition = ""; });
        });
      }
    }

    function place(el, deg, radius, flipBottom) {
      const norm = ((deg % 360) + 360) % 360;
      const flip = flipBottom && norm > 100 && norm < 260 ? 180 : 0;
      el.style.transform =
        "translate(-50%, -50%) rotate(" + deg + "deg) translateY(" + -radius + "px) rotate(" + flip + "deg)";
    }

    function setLang(code) {
      lang = code;
      layout();
    }

    function setLabel(text) {
      label.textContent = text;
      button.setAttribute("aria-label", text);
    }

    function setState(state) {
      root.dataset.state = state;
      glyph.innerHTML = state === "speaking" ? SPEAKER_SVG : MIC_SVG;
      if (state === "listening") startLoop();
    }

    // Levels: external (setLevel), from the real microphone, or simulated speech.
    let externalLevel = null;
    let externalAt = 0;
    let smooth = 0;
    let held = false;
    let raf = 0;
    let analyser = null;
    let stream = null;
    let audioCtx = null;
    const buf = new Uint8Array(256);

    function hold(on) {
      held = !!on;
      if (root.dataset.state === "listening") startLoop();
    }

    function setLevel(v) {
      externalLevel = Math.max(0, Math.min(1, v));
      externalAt = performance.now();
    }

    function simulated(t) {
      // syllables: a fast wobble inside slower word-shaped bursts, with short pauses
      const word = Math.max(0, Math.sin(t * 2.1) * 0.6 + Math.sin(t * 0.7 + 1) * 0.5);
      const syllable = 0.55 + 0.45 * Math.abs(Math.sin(t * 9.5));
      return Math.min(1, word * syllable * 1.15);
    }

    function micLevel() {
      analyser.getByteTimeDomainData(buf);
      let sum = 0;
      for (let i = 0; i < buf.length; i++) {
        const v = (buf[i] - 128) / 128;
        sum += v * v;
      }
      return Math.min(1, Math.sqrt(sum / buf.length) * 5);
    }

    function startLoop() {
      if (raf) return;
      const tick = function (now) {
        if (root.dataset.state !== "listening" || !root.isConnected) {
          raf = 0;
          return;
        }
        const t = now / 1000;
        let target;
        if (analyser) target = micLevel();
        else if (externalLevel !== null && now - externalAt < 250) target = externalLevel;
        else target = simulated(t);
        if (held) smooth = Math.max(target, 0.65); // a still frame shows a full ring, not a pause between words
        else smooth += (target - smooth) * 0.25;
        for (let i = 0; i < BAR_COUNT; i++) {
          const wobble = 0.3 + 0.7 * Math.abs(Math.sin(t * speeds[i] + phases[i]));
          const s = Math.max(0.06, smooth * wobble);
          barEls[i].style.transform =
            "rotate(" + barEls[i].dataset.angle + "deg) translateY(" + -barInner + "px) scaleY(" + s.toFixed(3) + ")";
        }
        if (held) {
          raf = 0; // drew one frame, now stay still
          return;
        }
        raf = requestAnimationFrame(tick);
      };
      raf = requestAnimationFrame(tick);
    }

    async function useRealMic() {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      audioCtx = new (window.AudioContext || window.webkitAudioContext)();
      const src = audioCtx.createMediaStreamSource(stream);
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 512;
      src.connect(analyser);
    }

    function stopRealMic() {
      if (stream) stream.getTracks().forEach((t) => t.stop());
      if (audioCtx) audioCtx.close();
      stream = null;
      audioCtx = null;
      analyser = null;
    }

    setLabel(opts.label);
    layout(true);
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () {
        spans = null;
        layout(true);
      });
    }

    return { el: root, setLang, setState, setLabel, setLevel, hold, useRealMic, stopRealMic };
  }

  const STATUS_ICONS =
    '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M1 12h2v2H1zM5 9h2v5H5zM9 6h2v8H9zM13 2h2v12h-2z"/></svg>' +
    '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M8 13.5 1 6.2a10 10 0 0 1 14 0z"/></svg>' +
    '<svg viewBox="0 0 24 16" aria-hidden="true" style="width:24px"><rect x="1" y="3" width="19" height="10" rx="2.5" fill="none" stroke="currentColor" stroke-width="1.5"/><rect x="3" y="5" width="13" height="6" rx="1"/><rect x="21" y="6.5" width="2" height="3" rx="1"/></svg>';

  function phone(innerHtml, o) {
    const opt = Object.assign({ time: "11:30", theme: "" }, o || {});
    return (
      '<div class="phone"><div class="phone__body"><div class="phone__screen"' +
      (opt.theme ? ' data-theme="' + opt.theme + '"' : "") +
      '><span class="phone__camera"></span><div class="statusbar"><span>' +
      opt.time +
      '</span><span class="statusbar__icons">' +
      STATUS_ICONS +
      "</span></div>" +
      innerHtml +
      '<span class="gesturebar"></span></div></div></div>'
    );
  }

  window.CoKit = { WORDS, MIC_SVG, SPEAKER_SVG, mountMic, phone };
})();
