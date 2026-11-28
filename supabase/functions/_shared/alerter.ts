// Family alerts: log-action calls Alerter.alert for every risk "high" event (plan > Decisions 9).
// alerterFromEnv returns a PushAlerter (alerter_push.ts) that pushes through Firebase Cloud
// Messaging (fcm.ts) when FCM is configured. Without FCM it returns the NoopAlerter, so nothing is
// pushed and the dashboard and the family app's log are the only places the family sees events.
import { PushAlerter } from "./alerter_push.ts";
import type { ActionRow } from "./contracts/types.ts";
import { env as defaultEnv, type Env } from "./env.ts";
import { FcmSender } from "./fcm.ts";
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
 * The alerter for this deployment: a PushAlerter (which reads the family's members from `repo`)
 * when FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON are set, and the NoopAlerter otherwise.
 * DASHBOARD_BASE_URL goes into each alert's dashboard link. Nothing touches the network here: the
 * first push signs in to Google.
 */
export function alerterFromEnv(repo: Repo, env: Env = defaultEnv): Alerter {
  const projectId = env("FCM_PROJECT_ID");
  const serviceAccountJson = env("FCM_SERVICE_ACCOUNT_JSON");
  if (!projectId || !serviceAccountJson) return new NoopAlerter();
  return new PushAlerter(repo, new FcmSender(projectId, serviceAccountJson), env("DASHBOARD_BASE_URL") ?? "");
}
