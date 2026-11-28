import { cleanup, render, screen } from "@testing-library/react";
import axe from "axe-core";
import { afterEach, expect, test } from "vitest";
import App from "./App";
import { families, hero, links, site } from "./content";

// Vitest runs without globals here, so Testing Library cannot clean up on its own.
afterEach(() => cleanup());

test("the rendered page has no axe violations", async () => {
  render(<App />);
  expect((await axe.run(document.body)).violations).toEqual([]);
}, 30_000);

test("the page has exactly one h1", () => {
  render(<App />);
  expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
});

test("the h1 includes the product name", () => {
  render(<App />);
  const [h1] = screen.getAllByRole("heading", { level: 1 });
  expect(h1.textContent).toContain(site.name);
});

test("every section has an accessible name", () => {
  render(<App />);
  const named = new Set(screen.queryAllByRole("region", { name: (name) => name.trim() !== "" }));
  const sections = [...document.querySelectorAll("section")];
  expect(sections.length).toBeGreaterThan(0);
  sections.forEach((section) =>
    expect(named.has(section), `<section id="${section.id}"> needs an accessible name`).toBe(true),
  );
});

test("no link has an empty href", () => {
  render(<App />);
  const anchors = [...document.querySelectorAll("a")];
  expect(anchors.length).toBeGreaterThan(0);
  anchors.forEach((a) => {
    const href = a.getAttribute("href")?.trim() ?? "";
    expect(href, a.outerHTML).not.toBe("");
    expect(href, a.outerHTML).not.toBe("#");
  });
});

test("every in-page link points at an element on the page", () => {
  render(<App />);
  document.querySelectorAll('a[href^="#"]').forEach((a) => {
    const id = a.getAttribute("href")!.slice(1);
    expect(document.getElementById(id), `nothing has id="${id}"`).not.toBeNull();
  });
});

test.runIf(links.demoVideoUrl === null)("the demo button is absent while links.demoVideoUrl is null", () => {
  render(<App />);
  expect(screen.queryByRole("link", { name: hero.demoCta })).toBeNull();
});

test.runIf(links.demoVideoUrl !== null)("the demo button links to the video once it is set", () => {
  render(<App />);
  expect(screen.getByRole("link", { name: hero.demoCta }).getAttribute("href")).toBe(links.demoVideoUrl);
});

test.runIf(links.dashboardDemoUrl === null)("the dashboard link is absent while links.dashboardDemoUrl is null", () => {
  render(<App />);
  expect(screen.queryByRole("link", { name: families.dashboardCta })).toBeNull();
});
