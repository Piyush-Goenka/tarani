// The screen as the model reads it (CH-33): one short line per node instead of the snapshot's JSON,
// to save tokens. Screen text is untrusted, so every piece of it is quoted, kept on one line, and
// stripped of the angle brackets that could close the prompt's <screen> tag.
import type { ScreenNode, ScreenSnapshot } from "../_shared/contracts/types.ts";

/**
 * The snapshot as text. The first line is `package: <pkg>  screen: <w>x<h>`, then one line per
 * node in id order, such as `[24] Button "Confirm Uber Go" (clickable) @540,2175`:
 * - the last segment of the class name, then the text in quotes (always "***" for a sensitive
 *   node), then desc="..." when the description is not empty;
 * - flags in parentheses, from clickable, editable, scrollable, checked, selected, disabled and
 *   sensitive, left out when there are none;
 * - @x,y, the centre of the bounds.
 *
 * Above `maxNodes` nodes, the interactive ones (clickable, editable or scrollable) are kept first,
 * in id order, and the rest of the room goes to the other nodes in id order.
 */
export function compactSnapshot(s: ScreenSnapshot, maxNodes = 150): string {
  const header = `package: ${plainText(s.package)}  screen: ${s.width}x${s.height}`;
  return [header, ...keptNodes(s.nodes, maxNodes).map(nodeLine)].join("\n");
}

/** `s` with < and > swapped for ‹ and ›, so untrusted text cannot open or close a prompt tag. */
export function noTags(s: string): string {
  return s.replaceAll("<", "‹").replaceAll(">", "›");
}

/** Untrusted text on one line: whitespace runs collapsed to one space, trimmed, and noTags. */
export function plainText(s: string): string {
  return noTags(s.replace(/\s+/g, " ").trim());
}

function isInteractive(n: ScreenNode): boolean {
  return n.clickable || n.editable || n.scrollable;
}

function keptNodes(nodes: ScreenNode[], maxNodes: number): ScreenNode[] {
  const byId = [...nodes].sort((a, b) => a.id - b.id);
  const room = Math.max(0, Math.floor(maxNodes));
  if (byId.length <= room) return byId;
  const kept = new Set([...byId.filter(isInteractive), ...byId.filter((n) => !isInteractive(n))].slice(0, room));
  return byId.filter((n) => kept.has(n));
}

function nodeLine(n: ScreenNode): string {
  const parts = [`[${n.id}]`, className(n.cls), n.sensitive ? '"***"' : quoted(n.text)];
  const desc = plainText(n.desc);
  if (desc !== "") parts.push(`desc=${JSON.stringify(desc)}`);
  const flags = flagsOf(n);
  if (flags.length > 0) parts.push(`(${flags.join(", ")})`);
  const [left, top, right, bottom] = n.bounds;
  parts.push(`@${Math.round((left + right) / 2)},${Math.round((top + bottom) / 2)}`);
  return parts.join(" ");
}

/** "android.widget.Button" gives "Button"; an empty or unusable class name gives "View". */
function className(cls: string): string {
  const last = (cls.split(".").pop() ?? "").replace(/[^\w$]/g, "");
  return last === "" ? "View" : last;
}

/** The text as a JSON string literal, so quotes and control characters cannot break the line. */
function quoted(text: string): string {
  return JSON.stringify(plainText(text));
}

function flagsOf(n: ScreenNode): string[] {
  const flags: string[] = [];
  if (n.clickable) flags.push("clickable");
  if (n.editable) flags.push("editable");
  if (n.scrollable) flags.push("scrollable");
  if (n.checked === true) flags.push("checked");
  if (n.selected) flags.push("selected");
  if (!n.enabled) flags.push("disabled");
  if (n.sensitive) flags.push("sensitive");
  return flags;
}
