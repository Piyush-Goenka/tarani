import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import axe from "axe-core";
import { afterEach, expect, test, vi } from "vitest";
import App from "./App";
import { SeeItWork } from "./components/SeeItWork";
import { demoPlayer, families, flows, hero, links, site } from "./content";

// Vitest runs without globals here, so Testing Library cannot clean up on its own.
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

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

test("the flow tabs support keyboard navigation and preserve the selected ride language", () => {
  render(<SeeItWork />);
  const hindi = screen.getByRole("tab", { name: "Ride (Hindi)" });
  fireEvent.click(screen.getByRole("radio", { name: "தமிழ்" }));
  expect(hindi.textContent).toBe("Ride (Tamil)");
  expect(screen.getByRole("button", { name: demoPlayer.pause })).toBeDefined();
  expect(screen.getByRole("progressbar").getAttribute("value")).toBe("1");

  fireEvent.keyDown(hindi, { key: "ArrowRight" });
  const grocery = screen.getByRole("tab", { name: "Groceries (Bengali)", selected: true });
  expect(document.activeElement).toBe(grocery);
  expect(screen.queryByRole("group", { name: "Language" })).toBeNull();

  fireEvent.keyDown(grocery, { key: "Home" });
  expect(screen.getByRole("tab", { name: "Ride (Tamil)", selected: true })).toBe(hindi);
  expect(screen.getByRole("radio", { name: "தமிழ்", checked: true })).toBeDefined();
});

test("the player reaches the result and replays from the first step", () => {
  render(<SeeItWork />);
  const next = screen.getByRole<HTMLButtonElement>("button", { name: demoPlayer.next });
  for (let i = 1; i < flows[0].steps.length; i++) fireEvent.click(next);
  expect(next.disabled).toBe(true);
  expect(screen.getByRole("progressbar").getAttribute("value")).toBe(String(flows[0].steps.length));
  fireEvent.click(screen.getByRole("button", { name: demoPlayer.replay }));
  expect(screen.getByRole("progressbar").getAttribute("value")).toBe("1");
});

test("reduced motion shows every step of the selected flow without playback", () => {
  vi.stubGlobal("matchMedia", () => ({ matches: true, addEventListener() {}, removeEventListener() {} }));
  render(<SeeItWork />);
  fireEvent.click(screen.getByRole("tab", { name: "Missed medicine" }));
  const panel = within(screen.getByRole("tabpanel"));
  const reminder = flows.find((flow) => flow.kind === "reminder")!;
  const steps = panel.getAllByRole("listitem");
  expect(steps).toHaveLength(reminder.steps.length);
  expect(steps.at(-1)!.textContent).toContain(reminder.steps.at(-1)!.text);
  expect(panel.queryByRole("progressbar")).toBeNull();
});
