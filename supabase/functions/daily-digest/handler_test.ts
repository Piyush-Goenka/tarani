import { assertEquals } from "@std/assert";
import type { PushMessage } from "../_shared/alerter.ts";
import type { ActionRow } from "../_shared/contracts/types.ts";
import { envFrom } from "../_shared/env.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { type DigestDeps, handle } from "./handler.ts";

const cronSecret = "test-cron-secret";
const now = new Date("2026-11-28T15:30:00.000Z");

function request(
  secret: string | null = cronSecret,
  body = "{}",
  method = "POST",
): Request {
  const headers = new Headers({ "content-type": "application/json" });
  if (secret !== null) headers.set("x-cron-secret", secret);
  return new Request("https://cohelper.example/daily-digest", {
    method,
    headers,
    body: method === "POST" ? body : undefined,
  });
}

function fixture(repo = new MemoryRepo()) {
  const pushes: { token: string; message: PushMessage }[] = [];
  const deps: DigestDeps = {
    repo,
    now: () => now,
    env: envFrom({
      CRON_SECRET: cronSecret,
      DASHBOARD_BASE_URL: "https://dash.example",
    }),
    sender: {
      send(token, message) {
        pushes.push({ token, message });
        if (token === "expired") return Promise.resolve("unregistered");
        if (token === "unreachable") return Promise.resolve("error");
        return Promise.resolve("ok");
      },
    },
  };
  return { repo, pushes, deps };
}

async function family(repo: MemoryRepo, name: string): Promise<string> {
  const { id } = await repo.createFamily({
    parent_name: name,
    home_language: "en",
    pair_code: `code-${name}`,
    view_key: `view-${name}`,
  });
  return id;
}

async function member(
  repo: MemoryRepo,
  familyId: string,
  token: string | null,
) {
  await repo.createMember({
    family_id: familyId,
    display_name: "Family member",
    member_token_hash: crypto.randomUUID(),
    fcm_token: token,
  });
}

async function event(
  repo: MemoryRepo,
  familyId: string,
  seq: number,
  at: string,
  kind: ActionRow["kind"],
) {
  await repo.insertAction({
    family_id: familyId,
    device_id: null,
    event_id: crypto.randomUUID(),
    task_id: null,
    seq,
    kind,
    risk: "none",
    summary_en: "A test event",
    summary_parent: null,
    parent_language: "en",
    payload: { intent: "ride" },
    client_ts: at,
    server_ts: at,
    prev_hash: "0".repeat(64),
    hash: "1".repeat(64),
  });
}

Deno.test("badCronSecret401", async () => {
  const { deps } = fixture();
  const attempts = [
    ...[null, "", "test-cron-secrex", `${cronSecret}-extra`].map((key) => ({
      key,
      env: deps.env,
    })),
    { key: cronSecret, env: envFrom({}) },
  ];
  for (const { key, env } of attempts) {
    const response = await handle(request(key, "not JSON"), {
      now: deps.now,
      env,
      get repo(): never {
        throw new Error("Unauthorized requests must not read the repo");
      },
      get sender(): never {
        throw new Error("Unauthorized requests must not initialize the sender");
      },
    });
    assertEquals(response.status, 401);
    assertEquals((await response.json()).error.code, "unauthorized");
  }
});

Deno.test("rejects non-POST methods and non-empty request bodies", async () => {
  const { deps, pushes } = fixture();
  const wrongMethod = await handle(request(cronSecret, "{}", "GET"), deps);
  assertEquals(wrongMethod.status, 405);
  assertEquals((await wrongMethod.json()).error.code, "bad_request");
  const invalidBody = await handle(
    request(cronSecret, '{"ignored":true}'),
    deps,
  );
  assertEquals(invalidBody.status, 400);
  assertEquals((await invalidBody.json()).error.code, "bad_request");
  assertEquals(pushes.length, 0);
});

Deno.test("sendsOnePerMember and counts successful sends across families", async () => {
  const { deps, repo, pushes } = fixture();
  const first = await family(repo, "First");
  const second = await family(repo, "Second");
  const inactive = await family(repo, "Inactive");
  await member(repo, first, "first-phone");
  await member(repo, first, "second-phone");
  await member(repo, first, "first-phone");
  await member(repo, first, null);
  await member(repo, second, "expired");
  await member(repo, second, "unreachable");
  await member(repo, second, "third-phone");
  await member(repo, inactive, "inactive-phone");

  await event(repo, first, 1, "2026-11-27T15:29:59.999Z", "reminder_missed");
  await event(repo, first, 2, "2026-11-27T15:30:00.000Z", "reminder_taken");
  await event(repo, second, 1, "2026-11-28T12:00:00.000Z", "task_done");

  const response = await handle(request(), deps);
  assertEquals(response.status, 200);
  assertEquals(await response.json(), { sent: 3 });
  assertEquals(pushes.map(({ token }) => token), [
    "first-phone",
    "second-phone",
    "expired",
    "unreachable",
    "third-phone",
  ]);
  assertEquals(pushes[0].message, pushes[1].message);
  assertEquals(pushes[0].message.channel, "digest");
  assertEquals(pushes[0].message.data, {
    kind: "digest",
    dashboard_url: "https://dash.example/?key=view-First",
  });
  assertEquals(
    pushes[0].message.body,
    "Tasks done: 0 | Rides: 0 | Orders: 0 | Reminders taken: 1, missed: 0 | Blocked: 0 | Scam checks: 0",
  );
  assertEquals(pushes[4].message.title, "Today with Co-helper for Second");
});
