import { useEffect, useRef } from "react";

/**
 * Fades an element in the first time it scrolls into view. Put `className="reveal"` and
 * `ref={useReveal<HTMLDivElement>()}` on it; chrome.css holds the `.reveal` / `.is-visible` pair.
 * Without IntersectionObserver (tests, old browsers) the element is shown at once, and with
 * reduced motion the CSS never hides it in the first place.
 */
export function useReveal<T extends Element>() {
  const ref = useRef<T>(null);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (typeof IntersectionObserver === "undefined") {
      el.classList.add("is-visible");
      return;
    }
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        el.classList.add("is-visible");
        observer.disconnect();
      },
      { threshold: 0.15, rootMargin: "0px 0px -8% 0px" },
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  return ref;
}
