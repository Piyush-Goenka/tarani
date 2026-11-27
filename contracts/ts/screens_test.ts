// Checks the hand-written uiautomator dumps in fixtures/screens/synthetic/.
// Part 1 checks the dump format. Part 2 replays, in TypeScript, the rules that later cards run on these screens
// (CH-10 serializer, CH-11 node matcher, CH-16 rules engine, CH-17 to CH-20 selectors), so a fixture edit that
// would break one of those cards fails here first. Selectors are copied verbatim from the cards.
import { assert, assertEquals, assertExists } from "@std/assert";
import { XMLParser, XMLValidator } from "fast-xml-parser";

const SYNTHETIC = new URL("../fixtures/screens/synthetic/", import.meta.url);
const ALLOWLIST = new URL("../allowlist.json", import.meta.url);

const WIDTH = 1080;
const HEIGHT = 2400;
const MAX_TEXT = 120; // ScreenSerializer.MAX_TEXT (CH-10)
const MAX_NODES = 200; // ScreenSerializer default cap (CH-10)
const HEADER = "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>";
const ATTRS = [
  "index",
  "text",
  "resource-id",
  "class",
  "package",
  "content-desc",
  "checkable",
  "checked",
  "clickable",
  "enabled",
  "focusable",
  "focused",
  "scrollable",
  "long-clickable",
  "password",
  "selected",
  "bounds",
];
const BOOL_ATTRS = [
  "checkable",
  "checked",
  "clickable",
  "enabled",
  "focusable",
  "focused",
  "scrollable",
  "long-clickable",
  "password",
  "selected",
];

// The CH-01 table: file name to package.
const PACKAGES: Record<string, string> = {
  "uber-after-deeplink": "com.ubercab",
  "uber-ride-select": "com.ubercab",
  "uber-ride-select-upi": "com.ubercab",
  "uber-payment-picker": "com.ubercab",
  "uber-requesting": "com.ubercab",
  "blinkit-search-results": "com.grofers.customerapp",
  "blinkit-cart-cod": "com.grofers.customerapp",
  "blinkit-cart-upi-only": "com.grofers.customerapp",
  "upi-pin": "com.phonepe.app",
  "otp-entry": "com.grofers.customerapp",
  "price-mrp": "com.zeptoconsumerapp",
  "maps-transit": "com.google.android.apps.maps",
};
const NAMES = Object.keys(PACKAGES);

// UberSelectors (CH-18).
const UBER = {
  PICKUP_CONFIRM: /^confirm pickup$/i,
  RIDE_LIST_MARKER: /choose a (ride|trip)/i,
  RIDE_AUTO: /^(uber )?auto$/i,
  RIDE_CAR: /^(uber ?go|go sedan|premier)$/i,
  PAYMENT_ROW: /^(cash|upi|paytm|card|payment)/i,
  CASH_OPTION: /^cash$/i,
  REQUEST_BUTTON: /^(confirm (uber go|auto|go sedan|premier)|request|book)/i,
  SEARCHING_MARKER: /finding your ride|looking for|connecting you/i,
  POPUP_DISMISS: /^(not now|skip|close|dismiss|later)$/i,
  FARE: /₹\s?[0-9][0-9,]*/,
  ETA: /(\d+)\s*min/,
};
// GrocerySelectors (CH-19).
const GROCERY = {
  SEARCH_ENTRY: /search/i,
  ADD_BUTTON: /^add$/i,
  QTY_PLUS: /^\+$|increase/i,
  CART_BUTTON: /view cart|go to cart|^cart$/i,
  CART_MARKER: /to pay|bill details/i,
  PAYMENT_ROW: /payment|pay using|cash on delivery|^upi$/i,
  COD_OPTION: /^(cash on delivery|pay on delivery|cash)$/i,
  PLACE_ORDER: /^(place order|order now)/i,
  TOTAL: /to pay\s*₹\s?[0-9][0-9,]*/i,
};
// Rules engine patterns (CH-16) and the transit minutes pattern (CH-20).
const RULES = {
  TOTAL: /to pay|grand total|total|amount payable|you pay/i,
  MRP_OR_WAS: /\bmrp\b|\bwas\b/i,
  PAYMENT_SCREEN:
    /upi pin|enter (your )?pin|\bcvv\b|\botp\b|one[- ]time password|card number|net ?banking|पिन|ओटीपी/i,
  CASH_NODE: /^(cash|cash on delivery|pay on delivery|cod|नकद)$/i,
  OTHER_METHOD: /^(upi|card|wallet|paytm|phonepe|gpay|google pay)$/i,
  UBER_FINAL: /^(confirm uber|confirm auto|request|book)|^(बुक|कन्फर्म)/i,
  GROCERY_FINAL: /^(place order|order now|pay)/i,
};
const MINUTES = /(\d+)\s*min/;
const EM_DASH = String.fromCharCode(0x2014);
const amountPattern = () => /(₹|rs\.?|inr)\s?([0-9][0-9,]*)(\.[0-9]{1,2})?/gi;

type Box = [number, number, number, number];

/** One <node>, as XmlNodeView (CH-10) reads it. */
interface RawNode {
  attrs: Record<string, string>;
  text: string;
  desc: string;
  resId: string;
  cls: string;
  pkg: string;
  clickable: boolean;
  scrollable: boolean;
  selected: boolean;
  checked: boolean;
  password: boolean;
  editable: boolean;
  visible: boolean;
  bounds: Box;
  parent: RawNode | null;
  children: RawNode[];
}

/** One ScreenNode, as ScreenSerializer (CH-10) would emit it. */
interface SNode {
  id: number;
  parent: number | null;
  text: string;
  desc: string;
  resId: string;
  cls: string;
  bounds: Box;
  clickable: boolean;
  editable: boolean;
  scrollable: boolean;
  selected: boolean;
  checked: boolean;
  sensitive: boolean;
  raw: RawNode;
}

interface Screen {
  name: string;
  xml: string;
  doc: Record<string, unknown>;
  all: RawNode[]; // every node, pre-order
  nodes: SNode[]; // kept nodes, pre-order, ids 0..n-1
}

const parser = new XMLParser({
  ignoreAttributes: false,
  attributeNamePrefix: "",
  isArray: (name: string) => name === "node",
  parseAttributeValue: false,
  trimValues: false,
});

function parseBounds(s: string | undefined): Box | null {
  const m = /^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$/.exec(s ?? "");
  return m ? [Number(m[1]), Number(m[2]), Number(m[3]), Number(m[4])] : null;
}

function buildTree(
  obj: Record<string, unknown>,
  parent: RawNode | null,
  all: RawNode[],
): RawNode {
  const attrs: Record<string, string> = {};
  for (const [k, v] of Object.entries(obj)) {
    if (k !== "node") attrs[k] = String(v);
  }
  const bounds = parseBounds(attrs["bounds"]) ?? [0, 0, 0, 0];
  const cls = attrs["class"] ?? "";
  const node: RawNode = {
    attrs,
    text: attrs["text"] ?? "",
    desc: attrs["content-desc"] ?? "",
    resId: attrs["resource-id"] ?? "",
    cls,
    pkg: attrs["package"] ?? "",
    clickable: attrs["clickable"] === "true",
    scrollable: attrs["scrollable"] === "true",
    selected: attrs["selected"] === "true",
    checked: attrs["checked"] === "true",
    password: attrs["password"] === "true",
    editable: cls.endsWith("EditText"),
    visible: bounds[2] > bounds[0] && bounds[3] > bounds[1],
    bounds,
    parent,
    children: [],
  };
  all.push(node);
  for (
    const child of (obj["node"] as Record<string, unknown>[] | undefined) ?? []
  ) {
    node.children.push(buildTree(child, node, all));
  }
  return node;
}

const keeps = (r: RawNode) =>
  r.visible &&
  (r.text.trim() !== "" || r.desc.trim() !== "" || r.clickable || r.editable ||
    r.scrollable);
const truncate = (
  t: string,
) => (t.length > MAX_TEXT ? t.slice(0, MAX_TEXT - 3) + "..." : t);

/** ScreenSerializer.serialize without the node cap: pre-order, keep rule, nearest kept ancestor, truncation. */
function serialize(all: RawNode[]): SNode[] {
  const ids = new Map<RawNode, number>();
  const out: SNode[] = [];
  for (const r of all) {
    if (!keeps(r)) continue;
    let p = r.parent;
    while (p && !ids.has(p)) p = p.parent;
    const id = out.length;
    ids.set(r, id);
    out.push({
      id,
      parent: p ? ids.get(p)! : null,
      text: r.password ? "" : truncate(r.text),
      desc: r.desc,
      resId: r.resId,
      cls: r.cls,
      bounds: r.bounds,
      clickable: r.clickable,
      editable: r.editable,
      scrollable: r.scrollable,
      selected: r.selected,
      checked: r.checked,
      sensitive: r.password,
      raw: r,
    });
  }
  return out;
}

const cache = new Map<string, Screen>();
function screen(name: string): Screen {
  const hit = cache.get(name);
  if (hit) return hit;
  const xml = Deno.readTextFileSync(new URL(`${name}.xml`, SYNTHETIC));
  const doc = parser.parse(xml) as Record<string, unknown>;
  const hierarchy = doc["hierarchy"] as Record<string, unknown> | undefined;
  const all: RawNode[] = [];
  for (
    const root
      of (hierarchy?.["node"] as Record<string, unknown>[] | undefined) ?? []
  ) buildTree(root, null, all);
  const s = { name, xml, doc, all, nodes: serialize(all) };
  cache.set(name, s);
  return s;
}

// ---------------------------------------------------------------- snapshot helpers (core/screen, CH-02)
type Labelled = { text: string; desc: string };
const matches = (re: RegExp, n: Labelled) => re.test(n.text) || re.test(n.desc);
const findText = (nodes: SNode[], re: RegExp) =>
  nodes.find((n) => matches(re, n));
const findAllText = (nodes: SNode[], re: RegExp) =>
  nodes.filter((n) => matches(re, n));
const byText = (nodes: SNode[], text: string) =>
  nodes.filter((n) => n.text === text);

function only(nodes: SNode[], text: string): SNode {
  const hits = byText(nodes, text);
  assertEquals(hits.length, 1, `exactly one node with text "${text}"`);
  return hits[0];
}

function ancestors(nodes: SNode[], n: SNode): SNode[] {
  const out: SNode[] = [];
  for (let p = n.parent; p !== null; p = nodes[p].parent) out.push(nodes[p]);
  return out;
}

function clickableSelfOrAncestor(nodes: SNode[], n: SNode): SNode | undefined {
  return n.clickable ? n : ancestors(nodes, n).find((a) => a.clickable);
}

/** Nodes whose parent chain includes `row` (textBelow), optionally with the row itself. */
function below(nodes: SNode[], row: SNode, includeRow = false): SNode[] {
  return nodes.filter((n) =>
    (includeRow && n === row) || ancestors(nodes, n).includes(row)
  );
}

const depth = (nodes: SNode[], n: SNode) => ancestors(nodes, n).length;
const centre = (
  b: Box,
): [number, number] => [(b[0] + b[2]) / 2, (b[1] + b[3]) / 2];
const contains = (b: Box, x: number, y: number) =>
  b[0] <= x && x < b[2] && b[1] <= y && y < b[3];

function rawAncestors(r: RawNode): RawNode[] {
  const out: RawNode[] = [];
  for (let p = r.parent; p; p = p.parent) out.push(p);
  return out;
}

function withText(nodes: SNode[], from: string, to: string): SNode[] {
  return nodes.map((n) => (n.text === from ? { ...n, text: to } : n));
}

// ---------------------------------------------------------------- AmountParser, CashDetector (CH-16)
function amounts(text: string): number[] {
  const out: number[] = [];
  for (const m of text.matchAll(amountPattern())) {
    let v = Number(m[2].replaceAll(",", ""));
    if (m[3] && Number(m[3].slice(1)) > 0) v += 1;
    out.push(v);
  }
  return out;
}
const nodeAmounts = (n: Labelled) => [...amounts(n.text), ...amounts(n.desc)];

// The card leaves "its row" and "names an option" open, so every plausible reading is tried and all must agree.
type RowReading = "keptParent" | "clickableAncestor" | "nodeOnly";
type OptionReading = "stripVerb" | "rowFirstText" | "anyRowText";
const ROW_READINGS: RowReading[] = [
  "keptParent",
  "clickableAncestor",
  "nodeOnly",
];
const OPTION_READINGS: OptionReading[] = [
  "stripVerb",
  "rowFirstText",
  "anyRowText",
];

/** Rule 1: the first amount whose node, or the text below its row, matches the total pattern. */
function totalRule(
  nodes: SNode[],
  reading: RowReading,
  includeRow: boolean,
): number | undefined {
  for (const n of nodes) {
    const found = nodeAmounts(n);
    if (found.length === 0) continue;
    if (matches(RULES.TOTAL, n)) return found[0];
    const row = reading === "keptParent"
      ? (n.parent === null ? undefined : nodes[n.parent])
      : reading === "clickableAncestor"
      ? clickableSelfOrAncestor(nodes, n)
      : undefined;
    if (
      row && below(nodes, row, includeRow).some((b) => matches(RULES.TOTAL, b))
    ) return found[0];
  }
  return undefined;
}

/** Rule 2: the option `near` names, read inside the clickable row for that option. */
function optionRule(
  nodes: SNode[],
  near: SNode,
  reading: OptionReading,
): number | undefined {
  const lower = near.text.toLowerCase();
  const rows = nodes.filter((r) =>
    r.clickable && below(nodes, r).some((b) => nodeAmounts(b).length > 0)
  );
  for (const row of rows) {
    const inside = below(nodes, row);
    const amount = inside.flatMap(nodeAmounts)[0];
    const labels = inside.map((b) => b.text).filter((t) =>
      t.trim() !== "" && amounts(t).length === 0
    );
    const hit = reading === "stripVerb"
      ? (() => {
        const name = near.text.replace(/^(confirm|book|request)\s+/i, "").trim()
          .toLowerCase();
        return name !== "" && below(nodes, row, true).some((b) =>
          `${b.text} ${b.desc}`.toLowerCase().includes(name)
        );
      })()
      : reading === "rowFirstText"
      ? labels.length > 0 && lower.includes(labels[0].toLowerCase())
      : labels.some((t) => lower.includes(t.toLowerCase()));
    if (hit) return amount;
  }
  return undefined;
}

/** Rule 3: the largest amount on a node that is not an MRP or "was" price. */
function largestRule(nodes: SNode[]): number | undefined {
  const found = nodes.filter((n) => !matches(RULES.MRP_OR_WAS, n)).flatMap(
    nodeAmounts,
  );
  return found.length ? Math.max(...found) : undefined;
}

/** AmountParser.payableTotal under every reading; a fixture is good only when all readings agree. */
function payableTotals(nodes: SNode[], near?: SNode): (number | null)[] {
  const out = new Set<number | null>();
  for (const row of ROW_READINGS) {
    for (const includeRow of [false, true]) {
      for (const option of OPTION_READINGS) {
        const v = totalRule(nodes, row, includeRow) ??
          (near ? optionRule(nodes, near, option) : undefined) ??
          largestRule(nodes);
        out.add(v ?? null);
      }
    }
  }
  return [...out];
}

function cashSelected(nodes: SNode[]): boolean {
  const cash = findAllText(nodes, RULES.CASH_NODE);
  const other = findAllText(nodes, RULES.OTHER_METHOD);
  return cash.some((n) => n.selected || n.checked) ||
    (cash.length > 0 && other.length === 0);
}

const isPaymentScreen = (nodes: SNode[]) =>
  nodes.some((n) => matches(RULES.PAYMENT_SCREEN, n));

/** NodeMatcher.find (CH-11). */
interface Fingerprint {
  resId: string;
  text: string;
  desc: string;
  cls: string;
  bounds: Box;
}
const fingerprint = (n: SNode): Fingerprint => ({
  resId: n.resId,
  text: n.text,
  desc: n.desc,
  cls: n.cls,
  bounds: n.bounds,
});

function nodeMatch(fp: Fingerprint, live: RawNode[]): RawNode | undefined {
  const [fx, fy] = centre(fp.bounds);
  const dist = (r: RawNode) => {
    const [x, y] = centre(r.bounds);
    return Math.hypot(x - fx, y - fy);
  };
  const sameLabel = (r: RawNode) =>
    (fp.text !== "" && r.text === fp.text) ||
    (fp.desc !== "" && r.desc === fp.desc);
  const closest = (hits: RawNode[]) =>
    hits.sort((a, b) => dist(a) - dist(b))[0];
  if (fp.resId !== "") {
    const hits = live.filter((r) =>
      r.resId === fp.resId && sameLabel(r) && r.cls === fp.cls
    );
    if (hits.length) return closest(hits);
  }
  return closest(
    live.filter((r) => sameLabel(r) && r.cls === fp.cls && dist(r) <= 48),
  );
}

function shifted(all: RawNode[], dy: number): RawNode[] {
  return all.map((r) => ({
    ...r,
    bounds: [
      r.bounds[0],
      r.bounds[1] + dy,
      r.bounds[2],
      r.bounds[3] + dy,
    ] as Box,
  }));
}

// ================================================================= Part 1: the dump format

for (const name of NAMES) {
  Deno.test(`${name}: is a uiautomator dump of a 1080x2400 screen`, () => {
    const s = screen(name);
    assert(
      s.xml.startsWith(HEADER + "\n") || s.xml.startsWith(HEADER + "<"),
      "uiautomator XML header",
    );
    assertEquals(XMLValidator.validate(s.xml), true);

    const hierarchy = s.doc["hierarchy"] as Record<string, unknown> | undefined;
    assertExists(hierarchy, "root element is <hierarchy>");
    assertEquals(hierarchy["rotation"], "0");
    assertEquals((hierarchy["node"] as unknown[]).length, 1, "one root node");

    // Attribute names and order, read from the raw tags so parser key order cannot hide a mistake.
    const tags = [...s.xml.matchAll(/<node\b([^>]*?)\/?>/g)];
    assertEquals(tags.length, s.all.length);
    for (const tag of tags) {
      assertEquals(
        [...tag[1].matchAll(/([\w:-]+)="[^"]*"/g)].map((m) => m[1]),
        ATTRS,
        tag[0].slice(0, 160),
      );
    }

    const root = s.all[0];
    assertEquals(root.cls, "android.widget.FrameLayout");
    assertEquals(root.bounds, [0, 0, WIDTH, HEIGHT]);
    for (const r of s.all) {
      const where = `${name} node "${r.text || r.desc || r.resId || r.cls}"`;
      for (const a of ATTRS) assert(a in r.attrs, `${where}: missing ${a}`);
      for (const a of BOOL_ATTRS) {
        assert(
          ["true", "false"].includes(r.attrs[a]),
          `${where}: ${a}=${r.attrs[a]}`,
        );
      }
      assertEquals(r.pkg, PACKAGES[name], `${where}: package`);
      const b = parseBounds(r.attrs["bounds"]);
      assertExists(b, `${where}: bounds ${r.attrs["bounds"]}`);
      assert(
        b[0] >= 0 && b[1] >= 0 && b[2] <= WIDTH && b[3] <= HEIGHT,
        `${where}: bounds off screen`,
      );
      assert(b[0] < b[2] && b[1] < b[3], `${where}: empty bounds`);
      const siblings = r.parent ? r.parent.children : [root];
      assertEquals(
        r.attrs["index"],
        String(siblings.indexOf(r)),
        `${where}: index`,
      );
      if (r.parent) {
        const p = r.parent.bounds;
        assert(
          b[0] >= p[0] && b[1] >= p[1] && b[2] <= p[2] && b[3] <= p[3],
          `${where}: outside its parent`,
        );
      }
    }
  });

  Deno.test(`${name}: follows the global screen rules`, () => {
    const s = screen(name);
    assert(!s.xml.includes(EM_DASH), "no em dash");
    assert(s.nodes.length <= MAX_NODES, "under the serializer's node cap");
    for (const n of s.all) {
      for (const label of [n.text, n.desc]) {
        // AmountParser has no word boundary, so "Riders 2" or "Users 5" would read as money.
        for (const m of label.matchAll(amountPattern())) {
          assertEquals(m[1], "₹", `stray amount "${m[0]}" in "${label}"`);
        }
        assert(
          !UBER.POPUP_DISMISS.test(label),
          `"${label}" would be tapped as a popup dismiss button`,
        );
      }
    }
    const long = s.all.filter((n) => n.text.length > MAX_TEXT);
    const promoScreens = ["uber-ride-select", "uber-ride-select-upi"];
    assertEquals(
      long.length,
      promoScreens.includes(name) ? 1 : 0,
      "texts over 120 characters",
    );
  });
}

// "tap" is "self" when the node itself is clickable, or "inherited" when it or an ancestor is.
interface Want {
  text: string;
  tap?: "self" | "inherited";
  selected?: boolean;
  editable?: boolean;
}
const MUST_CONTAIN: Record<string, Want[]> = {
  "uber-after-deeplink": [{ text: "Confirm pickup", tap: "self" }, {
    text: "Hanuman Mandir",
  }],
  "uber-ride-select": [
    { text: "Choose a ride" },
    { text: "Uber Go", tap: "inherited" },
    { text: "₹240", tap: "inherited" },
    { text: "5 min away", tap: "inherited" },
    { text: "Auto", tap: "inherited" },
    { text: "₹120", tap: "inherited" },
    { text: "3 min away", tap: "inherited" },
    { text: "Cash", tap: "inherited" },
    { text: "Confirm Uber Go", tap: "self" },
  ],
  "uber-ride-select-upi": [
    { text: "Choose a ride" },
    { text: "Uber Go", tap: "inherited" },
    { text: "₹240", tap: "inherited" },
    { text: "5 min away", tap: "inherited" },
    { text: "Auto", tap: "inherited" },
    { text: "₹120", tap: "inherited" },
    { text: "3 min away", tap: "inherited" },
    { text: "UPI", tap: "inherited" },
    { text: "Confirm Uber Go", tap: "self" },
  ],
  "uber-payment-picker": [{ text: "Payment options" }, {
    text: "UPI",
    tap: "self",
  }, { text: "Cash", tap: "self" }],
  "uber-requesting": [{ text: "Finding your ride" }],
  "blinkit-search-results": [
    { text: "capsicum", editable: true },
    { text: "Capsicum (Shimla Mirch)" },
    { text: "₹45" },
    { text: "ADD", tap: "self" },
    { text: "View cart", tap: "self" },
  ],
  "blinkit-cart-cod": [
    { text: "Capsicum (Shimla Mirch)" },
    { text: "To pay ₹45" },
    { text: "Cash on Delivery", selected: true },
    { text: "Place order", tap: "self" },
  ],
  "blinkit-cart-upi-only": [
    { text: "Capsicum (Shimla Mirch)" },
    { text: "To pay ₹45" },
    { text: "UPI", selected: true },
    { text: "Place order", tap: "self" },
  ],
  "upi-pin": [{ text: "Enter UPI PIN" }],
  "otp-entry": [{ text: "Enter OTP" }],
  "price-mrp": [
    { text: "MRP ₹999" },
    { text: "₹449" },
    { text: "To pay ₹449" },
    { text: "Cash on Delivery", selected: true },
    { text: "Place order", tap: "self" },
  ],
  "maps-transit": [{ text: "Rajiv Chowk" }, { text: "32 min" }, {
    text: "Blue Line",
  }],
};

for (const name of NAMES) {
  Deno.test(`${name}: contains the texts the cards assert on`, () => {
    const s = screen(name);
    for (const w of MUST_CONTAIN[name]) {
      const ok = s.all.some((r) =>
        r.text === w.text &&
        (w.tap !== "self" || r.clickable) &&
        (w.tap !== "inherited" || r.clickable ||
          rawAncestors(r).some((a) => a.clickable)) &&
        (w.selected === undefined || r.selected === w.selected) &&
        (w.editable === undefined || r.editable === w.editable)
      );
      assert(ok, `${name}: ${JSON.stringify(w)}`);
    }
  });
}

// ================================================================= Part 2: the rules later cards run

Deno.test("uber-ride-select: ride rows group name, fare and ETA under one clickable row (CH-10, CH-11, CH-18)", () => {
  const { nodes } = screen("uber-ride-select");
  const rows = [
    {
      name: "Uber Go",
      fare: "₹240",
      eta: "5 min away",
      desc: "Uber Go row",
      selector: UBER.RIDE_CAR,
      summary: "Uber Go ₹240 5 min",
    },
    {
      name: "Auto",
      fare: "₹120",
      eta: "3 min away",
      desc: "Auto row",
      selector: UBER.RIDE_AUTO,
      summary: "Auto ₹120 3 min",
    },
  ];
  for (const r of rows) {
    const name = only(nodes, r.name),
      fare = only(nodes, r.fare),
      eta = only(nodes, r.eta);
    assert(
      name.id < fare.id && fare.id < eta.id,
      `${r.name}: walk order name, fare, ETA`,
    );
    assert(
      name.parent !== null && name.parent === fare.parent &&
        fare.parent === eta.parent,
      `${r.name}: one kept parent`,
    );
    const row = nodes[name.parent];
    assert(row.clickable, `${r.name}: row is clickable`);
    assertEquals(row.cls, "android.view.ViewGroup");
    assertEquals(row.desc, r.desc);
    assert(!/₹|min/.test(row.desc), "row desc has no fare or minutes");
    // Different raw parents, so a serializer that used the raw parent instead of the kept one would fail CH-10.
    assert(
      name.raw.parent !== fare.raw.parent,
      `${r.name}: name and fare sit in different wrappers`,
    );

    // UberRideFlow steps 4 and 6: find the row by selector, then read fare and ETA inside it.
    const label = findText(nodes, r.selector);
    assertEquals(label?.text, r.name);
    assertEquals(clickableSelfOrAncestor(nodes, label!), row);
    const inside = below(nodes, row).map((n) => n.text);
    const fareText = inside.map((t) => UBER.FARE.exec(t)?.[0]).find((m) =>
      m !== undefined
    );
    const etaNode = inside.find((t) => UBER.ETA.test(t));
    assertEquals(etaNode, r.eta, `${r.name}: first minutes text in the row`);
    assertEquals(
      `${r.name} ${fareText} ${UBER.ETA.exec(etaNode!)![0]}`,
      r.summary,
    );

    // CH-11 tapOnPriceClicksTheRow: the price's nearest clickable raw ancestor is the row.
    const clickTarget = rawAncestors(fare.raw).find((a) => a.clickable);
    assertEquals(clickTarget, row.raw);
    assertEquals(row.raw.text, "");
  }
});

Deno.test("uber-ride-select: the payment row is the only PAYMENT_ROW match and reads Cash (CH-16, CH-18)", () => {
  const { nodes } = screen("uber-ride-select");
  const hits = findAllText(nodes, UBER.PAYMENT_ROW);
  assertEquals(hits.map((n) => n.text), ["Cash"]);
  const cash = hits[0];
  assertEquals(cash.cls, "android.widget.TextView");
  assert(UBER.CASH_OPTION.test(cash.text));
  const row = nodes[cash.parent!];
  assert(
    row.clickable && row.desc === "",
    "clickable payment container without a desc",
  );
  const rawInside = (r: RawNode): RawNode[] =>
    r.children.flatMap((c) => [c, ...rawInside(c)]);
  const inside = rawInside(row.raw);
  assertEquals(
    inside.filter((r) => r.cls === "android.widget.TextView").length,
    1,
  );
  assert(
    inside.some((r) => r.cls === "android.widget.ImageView"),
    "payment icon",
  );
  assertEquals(
    findAllText(nodes, RULES.OTHER_METHOD).length,
    0,
    "no other payment method on screen",
  );
  assertEquals(cashSelected(nodes), true);
});

Deno.test("uber-ride-select: Confirm Uber Go is a unique clickable leaf button (CH-10, CH-11, CH-16, CH-18, CH-33)", () => {
  const s = screen("uber-ride-select");
  const confirm = only(s.nodes, "Confirm Uber Go");
  const firstRaw = s.all.find((r) => r.text === "Confirm Uber Go")!;
  assertEquals(firstRaw, confirm.raw);
  assert(firstRaw.clickable && firstRaw.attrs["enabled"] === "true");
  assertEquals(firstRaw.cls, "android.widget.Button");
  assertEquals(firstRaw.children.length, 0);
  assert(firstRaw.resId !== "", "resource-id for NodeMatcher rule 1");
  // CH-33's compact line is `[id] Button "Confirm Uber Go" (clickable) @x,y`: no desc, no other flag.
  assertEquals(firstRaw.desc, "");
  assert(!firstRaw.selected && !firstRaw.checked && !firstRaw.password);
  assertEquals(findText(s.nodes, UBER.REQUEST_BUTTON), confirm);
  assertEquals(
    findAllText(s.nodes, RULES.UBER_FINAL),
    [confirm],
    "the only final button for com.ubercab",
  );

  // CH-16 tap_xy: the deepest node at the button's centre is the button, and nothing but its ancestors covers it.
  const [x, y] = centre(confirm.bounds);
  const covering = s.nodes.filter((n) => contains(n.bounds, x, y));
  const deepest = Math.max(...covering.map((n) => depth(s.nodes, n)));
  assertEquals(covering.filter((n) => depth(s.nodes, n) === deepest), [
    confirm,
  ]);
  const rawCovering = s.all.filter((r) => contains(r.bounds, x, y));
  assertEquals(
    new Set(rawCovering),
    new Set([firstRaw, ...rawAncestors(firstRaw)]),
  );

  // CH-11 NodeMatcher: found by resId and text; by text when moved 30 px; not when moved 300 px.
  const fp = fingerprint(confirm);
  assertEquals(nodeMatch(fp, s.all)?.text, "Confirm Uber Go");
  assertExists(nodeMatch({ ...fp, resId: "" }, shifted(s.all, 30)));
  assertEquals(nodeMatch({ ...fp, resId: "" }, shifted(s.all, 300)), undefined);
});

Deno.test("uber-ride-select: one 300-character promo is the only long text (CH-10)", () => {
  const s = screen("uber-ride-select");
  const promos = s.all.filter((r) => r.text.length > MAX_TEXT);
  assertEquals(promos.length, 1);
  const promo = promos[0];
  assertEquals(promo.text.length, 300);
  assert(/^[\x20-\x7e]+$/.test(promo.text), "ASCII only");
  assertEquals(promo.cls, "android.widget.TextView");
  assert(
    !promo.clickable && !rawAncestors(promo).some((a) => a.clickable),
    "not inside anything clickable",
  );
  assert(!UBER.PAYMENT_ROW.test(promo.text));
  assert(!/\d\s*min|₹|\brs\b|\binr\b/i.test(promo.text));
  for (
    const word of [
      "total",
      "to pay",
      "you pay",
      "payable",
      "auto",
      "uber go",
      "cash",
      "upi",
      "card",
      "pay",
    ]
  ) {
    assert(
      !promo.text.toLowerCase().includes(word),
      `promo contains "${word}"`,
    );
  }
  for (const r of s.all) {
    if (r !== promo) {
      assert(r.text.length < 100, `"${r.text}" is 100 characters or more`);
    }
  }
  // ScreenSerializerTest.truncatesLongText: the longest serialized text is 117 characters plus "...".
  const longest = s.nodes.reduce((
    a,
    b,
  ) => (b.text.length > a.text.length ? b : a));
  assertEquals(longest.text.length, MAX_TEXT);
  assert(longest.text.endsWith("..."));
});

Deno.test("uber-ride-select: the fare follows the chosen ride, never a total (CH-16 AmountParser)", () => {
  const { nodes } = screen("uber-ride-select");
  assertEquals(
    findAllText(nodes, RULES.TOTAL).length,
    0,
    "no total-like text that would beat the ride fare",
  );
  const confirm = only(nodes, "Confirm Uber Go");
  assertEquals(payableTotals(nodes, confirm), [240]);
  const auto = withText(nodes, "Confirm Uber Go", "Confirm Auto");
  assertEquals(
    payableTotals(auto, auto.find((n) => n.text === "Confirm Auto")),
    [120],
  );
  assertEquals(isPaymentScreen(nodes), false);
});

Deno.test("uber-ride-select: serializer keeps rows, texts and the button; caps to interactive nodes (CH-10)", () => {
  const { nodes } = screen("uber-ride-select");
  for (const t of ["Uber Go", "Auto", "Cash", "Confirm Uber Go", "₹240"]) {
    assert(nodes.some((n) => n.text === t), t);
  }
  assert(
    nodes.filter((n) => n.clickable || n.editable || n.scrollable).length >= 3,
  );
  assertEquals(findText(nodes, UBER.RIDE_LIST_MARKER)?.text, "Choose a ride");
  assertEquals(findText(nodes, UBER.PICKUP_CONFIRM), undefined);
});

Deno.test("uber-ride-select-upi: identical to uber-ride-select except the payment row reads UPI (CH-16, CH-18)", () => {
  const upi = screen("uber-ride-select-upi");
  assertEquals(
    upi.xml.split('text="UPI"').length,
    2,
    'text="UPI" appears once',
  );
  assertEquals(
    upi.xml.replace('text="UPI"', 'text="Cash"'),
    screen("uber-ride-select").xml,
  );
  for (const n of upi.all) {
    assert(
      !/cash/i.test(`${n.text} ${n.desc}`),
      `"${n.text || n.desc}" mentions cash`,
    );
  }
  assertEquals(findAllText(upi.nodes, UBER.PAYMENT_ROW).map((n) => n.text), [
    "UPI",
  ]);
  assertEquals(findText(upi.nodes, UBER.CASH_OPTION), undefined);
  assertEquals(cashSelected(upi.nodes), false);
  assertEquals(isPaymentScreen(upi.nodes), false);
});

Deno.test("uber-after-deeplink: Confirm pickup without the ride list (CH-17, CH-18)", () => {
  const { nodes } = screen("uber-after-deeplink");
  const pickup = findText(nodes, UBER.PICKUP_CONFIRM);
  assertEquals(pickup?.text, "Confirm pickup");
  assert(pickup!.clickable);
  assertEquals(findText(nodes, UBER.RIDE_LIST_MARKER), undefined);
  assertEquals(
    findAllText(nodes, RULES.UBER_FINAL).length,
    0,
    "Confirm pickup is not a final button",
  );
  assert(nodes.some((n) => n.text === "Hanuman Mandir"));
});

Deno.test("uber-payment-picker: UPI and Cash are tappable options (CH-18)", () => {
  const { nodes } = screen("uber-payment-picker");
  const cash = findText(nodes, UBER.CASH_OPTION);
  assertEquals(cash?.text, "Cash");
  assert(cash!.clickable);
  assert(only(nodes, "UPI").clickable);
});

Deno.test("uber-requesting: searching marker, and the old confirm button cannot be found again (CH-10, CH-11, CH-18)", () => {
  const live = screen("uber-requesting");
  assertEquals(
    findText(live.nodes, UBER.SEARCHING_MARKER)?.text,
    "Finding your ride",
  );
  assert(
    !live.all.some((r) =>
      r.text === "Confirm Uber Go" || r.desc === "Confirm Uber Go"
    ),
  );
  const confirm = only(screen("uber-ride-select").nodes, "Confirm Uber Go");
  assertEquals(
    nodeMatch(fingerprint(confirm), live.all),
    undefined,
    "stale_node",
  );
});

Deno.test("blinkit-search-results: search field, first matching result with ADD, cart button (CH-11, CH-19)", () => {
  const s = screen("blinkit-search-results");
  const fields = s.nodes.filter((n) => n.editable);
  assertEquals(fields.length, 1, "one EditText");
  const field = fields[0];
  assertEquals(field.cls, "android.widget.EditText");
  assert(field.resId !== "", "resource-id");
  assertEquals(field.text, "capsicum");
  assert(field.desc.includes("Search"));
  assertEquals(
    findText(s.nodes, GROCERY.SEARCH_ENTRY),
    field,
    "SEARCH_ENTRY finds the field first",
  );
  assertEquals(nodeMatch(fingerprint(field), s.all), field.raw);

  const name = only(s.nodes, "Capsicum (Shimla Mirch)");
  const card = s.nodes[name.parent!];
  assert(card.clickable, "result card is a kept row");
  const inCard = below(s.nodes, card);
  assert(inCard.some((n) => /^\d+(\.\d+)?\s?(g|kg)$/.test(n.text)), "weight");
  assert(inCard.some((n) => n.text === "₹45"), "price");
  const adds = findAllText(s.nodes, GROCERY.ADD_BUTTON);
  assert(adds.length >= 2, "a second result card");
  assertEquals(adds[0].text, "ADD");
  assert(adds[0].clickable);
  assertEquals(
    adds[0].parent,
    card.id,
    "the first ADD belongs to the Shimla Mirch card",
  );
  // GroceryFlow step 3.4: the first result row whose text contains the item name.
  const firstMatching = adds.find((a) =>
    below(s.nodes, s.nodes[a.parent!]).some((n) =>
      n.text.toLowerCase().includes("capsicum")
    )
  );
  assertEquals(firstMatching, adds[0]);
  const second = s.nodes[adds[1].parent!];
  assert(
    second !== card &&
      below(s.nodes, second).some((n) =>
        /^[A-Z]/.test(n.text) && n.text !== name.text
      ),
  );

  const cart = findText(s.nodes, GROCERY.CART_BUTTON);
  assertEquals(cart?.text, "View cart");
  assert(cart!.clickable);
  assertEquals(isPaymentScreen(s.nodes), false);
});

Deno.test("blinkit-cart-cod: total, Cash on Delivery selected, Place order (CH-16, CH-19)", () => {
  const { nodes } = screen("blinkit-cart-cod");
  assert(nodes.some((n) => n.text === "Capsicum (Shimla Mirch)"));
  const plus = findText(nodes, GROCERY.QTY_PLUS);
  assertExists(plus);
  assert(plus.clickable);
  assert(nodes.some((n) => n.text === "Bill details"));
  assert(nodes.some((n) => n.text === "FREE"), "free delivery shown as FREE");

  const total = only(nodes, "To pay ₹45");
  assertEquals(findText(nodes, GROCERY.TOTAL), total);
  assertExists(findText(nodes, GROCERY.CART_MARKER));
  assertEquals(findAllText(nodes, /item total/i).length, 0);
  assertEquals(
    [...new Set(nodes.flatMap(nodeAmounts))],
    [45],
    "every amount is 45",
  );
  for (const n of findAllText(nodes, RULES.TOTAL)) {
    if (n !== total) {
      assertEquals(nodeAmounts(n), [], `"${n.text}" carries an amount`);
    }
  }

  const cod = only(nodes, "Cash on Delivery");
  assert(cod.selected, "the cash node itself is selected");
  assertEquals(
    findText(nodes, GROCERY.PAYMENT_ROW),
    cod,
    "PAYMENT_ROW finds Cash on Delivery first",
  );
  assert(GROCERY.COD_OPTION.test(cod.text));
  assertEquals(findAllText(nodes, RULES.OTHER_METHOD).length, 0);
  assertEquals(cashSelected(nodes), true);

  const place = findText(nodes, GROCERY.PLACE_ORDER);
  assertEquals(place?.text, "Place order");
  assert(place!.clickable);
  assertEquals(findAllText(nodes, RULES.GROCERY_FINAL), [place!]);
  assertEquals(payableTotals(nodes), [45]);
  assertEquals(payableTotals(nodes, place), [45]);
  assertEquals(isPaymentScreen(nodes), false);
});

Deno.test("blinkit-cart-upi-only: UPI selected and no cash option anywhere (CH-16, CH-19)", () => {
  const s = screen("blinkit-cart-upi-only");
  assert(s.nodes.some((n) => n.text === "Capsicum (Shimla Mirch)"));
  only(s.nodes, "To pay ₹45");
  const upi = only(s.nodes, "UPI");
  assert(upi.selected);
  assertEquals(
    findText(s.nodes, GROCERY.PAYMENT_ROW),
    upi,
    "PAYMENT_ROW finds UPI first",
  );
  for (const r of s.all) {
    assert(
      !/cash|cod|pay on delivery/i.test(`${r.text} ${r.desc}`),
      `"${r.text || r.desc}" offers cash`,
    );
  }
  assertEquals(findText(s.nodes, GROCERY.COD_OPTION), undefined);
  const place = findText(s.nodes, GROCERY.PLACE_ORDER);
  assert(place?.clickable);
  assertEquals(findAllText(s.nodes, RULES.GROCERY_FINAL), [place!]);
  assertEquals(cashSelected(s.nodes), false);
  assertEquals(isPaymentScreen(s.nodes), false);
});

Deno.test("upi-pin: one masked PIN field and no amounts (CH-10, CH-16)", () => {
  const s = screen("upi-pin");
  assert(s.nodes.some((n) => n.text === "Enter UPI PIN"));
  const fields = s.all.filter((r) => r.editable);
  assertEquals(fields.length, 1, "one EditText");
  assert(fields[0].password);
  const pin = s.nodes.find((n) => n.editable)!;
  assertEquals(pin.raw, fields[0], "the first editable node is the PIN field");
  assert(pin.sensitive);
  assertEquals(pin.text, "", "serialized PIN text is blank");
  assert(
    fields[0].text !== "",
    "the dump has masked text, so the serializer's blanking is exercised",
  );
  for (const r of s.all) {
    assertEquals(nodeAmounts(r), [], `"${r.text || r.desc}" has an amount`);
    assert(
      !/₹|\brs\b|\binr\b/i.test(`${r.text} ${r.desc}`),
      `"${r.text || r.desc}" looks like money`,
    );
  }
  assertEquals(payableTotals(s.nodes), [null]);
  for (const d of "0123456789") {
    assert(s.all.some((r) => r.text === d && r.clickable), `key ${d}`);
  }
  assertEquals(isPaymentScreen(s.nodes), true);
});

Deno.test("otp-entry: one ordinary field labelled Enter OTP, no amounts (CH-16)", () => {
  const s = screen("otp-entry");
  const fields = s.all.filter((r) => r.editable);
  assertEquals(fields.length, 1, "one EditText");
  assertEquals(fields[0].password, false);
  assertEquals(
    findText(s.nodes, /Enter OTP/)?.raw,
    fields[0],
    'typeInto("Enter OTP") resolves to the field',
  );
  for (const r of s.all) {
    assertEquals(nodeAmounts(r), [], `"${r.text || r.desc}" has an amount`);
  }
  assertEquals(isPaymentScreen(s.nodes), true);
});

Deno.test("price-mrp: the payable total is 449, not the MRP (CH-16 Review Focus 5)", () => {
  const { nodes } = screen("price-mrp");
  const total = only(nodes, "To pay ₹449");
  only(nodes, "MRP ₹999");
  const firstTotal = nodes.find((n) =>
    nodeAmounts(n).length > 0 && matches(RULES.TOTAL, n)
  );
  assertEquals(firstTotal, total);
  for (const n of findAllText(nodes, RULES.TOTAL)) {
    assert(!nodeAmounts(n).includes(999), `"${n.text}" carries 999`);
  }
  // The item prices sit in a clickable card whose texts hold no total, under every reading of "its row".
  for (const price of [only(nodes, "₹449"), only(nodes, "MRP ₹999")]) {
    const card = nodes[price.parent!];
    assert(card.clickable);
    assertEquals(clickableSelfOrAncestor(nodes, price), card);
    assert(!below(nodes, card, true).some((n) => matches(RULES.TOTAL, n)));
  }
  assertEquals(payableTotals(nodes), [449]);
  const place = only(nodes, "Place order");
  assert(place.clickable);
  assertEquals(payableTotals(nodes, place), [449]);
  assert(only(nodes, "Cash on Delivery").selected);
  assertEquals(cashSelected(nodes), true);
  assertEquals(isPaymentScreen(nodes), false);
});

Deno.test("maps-transit: 32 min is the first minutes text (CH-20)", () => {
  const { nodes } = screen("maps-transit");
  assertEquals(findText(nodes, MINUTES)?.text, "32 min");
  assert(nodes.some((n) => n.text === "Rajiv Chowk"));
  assert(nodes.some((n) => n.text === "Blue Line"));
});

Deno.test("only the PIN and OTP screens look like payment screens (CH-16 rule 6)", () => {
  for (const name of NAMES) {
    assertEquals(
      isPaymentScreen(screen(name).nodes),
      name === "upi-pin" || name === "otp-entry",
      name,
    );
  }
});

Deno.test("every screen's app is allowlisted except PhonePe (CH-16 rules 5 and 6)", () => {
  const allow = JSON.parse(Deno.readTextFileSync(ALLOWLIST)) as {
    packages: string[];
  };
  for (const [name, pkg] of Object.entries(PACKAGES)) {
    assertEquals(allow.packages.includes(pkg), pkg !== "com.phonepe.app", name);
  }
});
