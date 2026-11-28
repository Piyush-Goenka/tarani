// The server's check on every action the model proposes (CH-33), so an invalid action costs one
// retry here instead of a failed step on the phone. The phone's rules engine (CH-16) still checks
// every action again before it acts.
import { type AgentAction, LIMITS, type ScreenSnapshot } from "../_shared/contracts/types.ts";

/** The apps and URL prefixes the agent may open: the shape of contracts/allowlist.json. */
export interface Allowlist {
  packages: string[];
  url_prefixes: string[];
}

/**
 * What is wrong with action `a` on screen `s`, one line per problem, or [] when it is valid:
 * - `unknown node <id>`: a tap, type or scroll names a node that is not on this screen;
 * - `not editable` or `sensitive field`: a type action targets such a node;
 * - `app not allowed`: open_app names a package outside the allowlist;
 * - `url not allowed`: open_url has a URL that urlAllowed rejects;
 * - `wait out of range`: wait.ms is outside 100 to 5000.
 *
 * The action's shape (field types, integers, required fields) is the contract's to check: the
 * handler runs contractErrors before this.
 */
export function validateAction(a: AgentAction, s: ScreenSnapshot, allow: Allowlist): string[] {
  const onScreen = (id: number) => s.nodes.find((n) => n.id === id);
  switch (a.type) {
    case "tap":
      return onScreen(a.node) ? [] : [`unknown node ${a.node}`];
    case "type": {
      const target = onScreen(a.node);
      if (!target) return [`unknown node ${a.node}`];
      const errors: string[] = [];
      if (!target.editable) errors.push("not editable");
      if (target.sensitive) errors.push("sensitive field");
      return errors;
    }
    case "scroll":
      return a.node === null || onScreen(a.node) ? [] : [`unknown node ${a.node}`];
    case "open_app":
      return allow.packages.includes(a.package) ? [] : ["app not allowed"];
    case "open_url":
      return urlAllowed(a.url, allow.url_prefixes) ? [] : ["url not allowed"];
    case "wait":
      return a.ms >= LIMITS.waitMsMin && a.ms <= LIMITS.waitMsMax ? [] : ["wait out of range"];
    default:
      return [];
  }
}

/**
 * True when `url` starts with an allowed prefix. A `tel:` entry names one number, so it must match
 * exactly: "tel:1930" allows the cyber helpline, never "tel:19301234". The phone's Allowlist.kt
 * (CH-02) applies the same rule, so the server never passes a link the phone would block.
 */
export function urlAllowed(url: string, prefixes: readonly string[]): boolean {
  return prefixes.some((prefix) => prefix.startsWith("tel:") ? url === prefix : url.startsWith(prefix));
}
