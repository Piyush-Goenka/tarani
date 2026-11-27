// Family alerts: log-action calls Alerter.alert for every risk "high" event (plan > Decisions 9).
// Until CH-35 lands, alerterFromEnv returns the NoopAlerter, so nothing is pushed and the
// dashboard is the only place the family sees events.
import type { ActionRow } from "./contracts/types.ts";
import { env as defaultEnv, type Env } from "./env.ts";
import type { Family, Repo } from "./repo.ts";

export interface Alerter {
  /** Sends the event to the family's phones. True when at least one push went out. */
  alert(family: Family, row: ActionRow): Promise<boolean>;
}

/** One push notification. FCM requires every data value to be a string. */
export interface PushMessage {
  title: string;
  body: string;
  channel: "alerts" | "digest";
  data: Record<string, string>;
}

/** Delivers one push to one FCM token (FcmSender, CH-35). Never throws: failures are "error". */
export interface PushSender {
  send(fcmToken: string, msg: PushMessage): Promise<"ok" | "unregistered" | "error">;
}

/** Pushes nothing and reports alerted: false. */
export class NoopAlerter implements Alerter {
  alert(_family: Family, _row: ActionRow): Promise<boolean> {
    return Promise.resolve(false);
  }
}

/**
 * The alerter for this deployment. CH-35 replaces the body: a PushAlerter (which reads the
 * family's members from `repo`) when FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON are set, and
 * the NoopAlerter otherwise.
 */
export function alerterFromEnv(_repo: Repo, _env: Env = defaultEnv): Alerter {
  return new NoopAlerter();
}
