// Push alerts for the family (plan > Decisions 8 and 9). log-action calls Alerter.alert for every
// risk "high" event, and PushAlerter sends one notification to each joined family phone through a
// PushSender (FcmSender in production, a recording fake in tests).
import type { Alerter, PushMessage, PushSender } from "./alerter.ts";
import type { ActionRow } from "./contracts/types.ts";
import type { Family, Repo } from "./repo.ts";

/** The longest notification body, in characters (Unicode code points, as the contracts count). */
export const ALERT_BODY_MAX_CHARS = 300;

type SendResult = "ok" | "unregistered" | "error";

/**
 * The family's dashboard link, `<base>/?key=<view_key>`, the same shape /pair returns. Trailing
 * slashes on the base are dropped. Without a base the link is relative ("/?key=..."), which still
 * carries the view key the family app reads the log with.
 */
export function dashboardUrl(base: string | undefined, viewKey: string): string {
  return `${(base ?? "").replace(/\/+$/, "")}/?key=${encodeURIComponent(viewKey)}`;
}

/**
 * The push for one high-risk event:
 * - title "Co-helper: <parent_name>";
 * - body summary_en, plus the parent's own words in quotes on a new line when there are any,
 *   at most ALERT_BODY_MAX_CHARS in all;
 * - channel "alerts";
 * - data { kind, seq, family_id, dashboard_url }, every value a string as FCM requires.
 */
export function formatAlert(family: Family, row: ActionRow, dashboardBase: string): PushMessage {
  return {
    title: `Co-helper: ${family.parent_name}`,
    body: alertBody(row.summary_en, row.summary_parent),
    channel: "alerts",
    data: {
      kind: row.kind,
      seq: String(row.seq),
      family_id: family.id,
      dashboard_url: dashboardUrl(dashboardBase, family.view_key),
    },
  };
}

/**
 * Sends each event to every joined family phone. Members who share one FCM token (a phone that
 * joined twice) get one push. A token FCM reports as unregistered is cleared from the member, so
 * later alerts skip it until that phone sends a new one to /family-token.
 */
export class PushAlerter implements Alerter {
  constructor(
    private readonly repo: Repo,
    private readonly sender: PushSender,
    private readonly dashboardBase: string,
  ) {}

  /**
   * True when at least one push went out. False when none did, including when no member has a
   * token yet; the dashboard and the family app's log still show the event.
   */
  async alert(family: Family, row: ActionRow): Promise<boolean> {
    const members = await this.repo.membersOf(family.id);
    const tokens = [...new Set(members.map((m) => m.fcm_token).filter((t): t is string => !!t))];
    if (tokens.length === 0) return false;
    const msg = formatAlert(family, row, this.dashboardBase);
    const results = await Promise.all(tokens.map((token) => this.push(token, msg)));
    const unregistered = tokens.filter((_, i) => results[i] === "unregistered");
    if (unregistered.length > 0) await this.clear(family.id, unregistered);
    return results.includes("ok");
  }

  /** One push. PushSender.send never throws by contract; a sender that does costs only this push. */
  private async push(token: string, msg: PushMessage): Promise<SendResult> {
    try {
      return await this.sender.send(token, msg);
    } catch (err) {
      console.error(`push: the sender threw: ${describe(err)}`);
      return "error";
    }
  }

  /**
   * Clears unregistered tokens. The members are read again first, so a member whose phone sent a
   * fresh token to /family-token while the push was in flight keeps the fresh one. A failure is
   * only logged: the pushes have already gone out.
   */
  private async clear(familyId: string, unregistered: string[]): Promise<void> {
    try {
      for (const m of await this.repo.membersOf(familyId)) {
        if (m.fcm_token !== null && unregistered.includes(m.fcm_token)) {
          await this.repo.updateMemberFcmToken(m.id, null);
        }
      }
    } catch (err) {
      console.error(`push: could not clear an unregistered FCM token: ${describe(err)}`);
    }
  }
}

function alertBody(summaryEn: string, summaryParent: string | null): string {
  const en = summaryEn.trim();
  const parent = summaryParent?.trim() ?? "";
  // The parent's words take their own line, in quotes: a new line and two quote marks.
  const room = ALERT_BODY_MAX_CHARS - [...en].length - 3;
  if (parent === "" || room < 2) return clip(en, ALERT_BODY_MAX_CHARS);
  return `${en}\n"${clip(parent, room)}"`;
}

/** s cut to at most `max` code points, ending in an ellipsis when cut (never half a character). */
function clip(s: string, max: number): string {
  const chars = [...s];
  if (chars.length <= max) return s;
  return `${chars.slice(0, max - 1).join("").trimEnd()}…`;
}

function describe(err: unknown): string {
  return err instanceof Error ? err.message : String(err);
}
