---
id: CH-25
title: HTTP backend client
status: done
priority: P0
lane: android-net
suggested_owner: teammate-b
owner: agent:claude-ch-25
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/net/, android/app/src/test/java/com/cohelper/net/]
---

# CH-25: HTTP backend client

**Goal:** The single implementation of `BackendClient`. It talks to the Supabase Edge Functions with the right headers and timeouts, and turns every error into a `BackendError` the rest of the app understands.

**Read first:** plan › Contracts v1 › Endpoints and Errors, Android ports (`BackendClient`, `BackendError`), Android manifest and shared files (Secrets). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create: `net/HttpBackendClient.kt`
- Modify: `net/NetModule.kt`
- Test: `net/HttpBackendClientTest.kt` (MockWebServer)

**Interfaces**
- Consumes (CH-02): every request and response model, `ContractJson`, `BackendClient`, `BackendError`, `SettingsStore`, `BuildConfig.BACKEND_BASE_URL` and `BuildConfig.APP_KEY`.
- Produces: `class HttpBackendClient(baseUrl: String, appKey: String, token: () -> String?, memberToken: () -> String? = { null }, client: OkHttpClient = defaultClient()) : BackendClient`.
  - **Paths:** `POST {baseUrl}/stt`, `/tts`, `/understand`, `/agent-step`, `/log-action`, `/pair`, `/family-join` and `/family-token`, all with `Content-Type: application/json`.
  - **Headers:**
    - Every call except `pair` sends `x-device-token: <token()>`. With no token, the call fails at once with `BackendError("unauthorized", "not paired")`.
    - `pair` and `familyJoin` send `x-app-key: <appKey>`, and never the device token.
    - `familyToken` sends `x-member-token: <memberToken()>`. With no member token, it fails at once with `BackendError("unauthorized", "not joined")`.
  - **Timeouts** (whole call): `stt` 20 s, `tts` 15 s, `understand` 15 s, `agent-step` 20 s, `log-action` 10 s, `pair` 15 s, `family-join` 15 s, `family-token` 10 s.
  - **Errors:**
    - A non-2xx response with a contract `ErrorBody` gives `BackendError(error.code, error.message)`.
    - A non-2xx response with any other body gives `BackendError("internal", "HTTP <status>")`.
    - An `IOException` or a timeout gives `BackendError("network", ...)`.
    - A JSON decode failure gives `BackendError("bad_response", ...)`.
  - **Retries:** none here. Callers decide; `QueuedEventLog` and the agent loop have their own.
- `NetModule.backend` builds `HttpBackendClient(BuildConfig.BACKEND_BASE_URL, BuildConfig.APP_KEY, { settings.settings.value.deviceToken }, { settings.settings.value.memberToken })`. When `BACKEND_BASE_URL` is blank, it keeps the no-op client from CH-02 and adds the debug note "backend not configured".

**Steps**
- [x] 1. Write the failing `HttpBackendClientTest`:
```kotlin
@Test fun sendsDeviceTokenHeader() = runTest { server.enqueue(json(fixture("stt.response.hindi")))
  client(token = "tok").stt(fixture("stt.request.hindi")); assertEquals("tok", server.takeRequest().getHeader("x-device-token")) }
@Test fun pairSendsAppKeyNotToken() = runTest { server.enqueue(json(fixture("pair.response.default")))
  client(token = "tok", appKey = "k").pair(fixture("pair.request.default"))
  server.takeRequest().let { assertEquals("k", it.getHeader("x-app-key")); assertNull(it.getHeader("x-device-token")) } }
@Test fun parsesUnderstandFixture() = runTest { server.enqueue(json(fixture("understand.response.ride-hi")))
  assertEquals(fixture<UnderstandResponse>("understand.response.ride-hi"), client().understand(fixture("understand.request.ride-hi")).getOrThrow()) }
@Test fun errorBodyMapsToBackendError() = runTest { server.enqueue(MockResponse().setResponseCode(401).setBody(fixtureText("error.response.unauthorized")))
  assertEquals("unauthorized", (client().log(anyEvent).exceptionOrNull() as BackendError).code) }
@Test fun timeoutMapsToNetwork() = runTest { server.enqueue(MockResponse().setBodyDelay(30, TimeUnit.SECONDS))
  assertEquals("network", (client(logTimeoutMs = 200).log(anyEvent).exceptionOrNull() as BackendError).code) }
@Test fun missingTokenFailsFast() = runTest { assertEquals("unauthorized", (client(token = null).understand(anyReq).exceptionOrNull() as BackendError).code)
  assertEquals(0, server.requestCount) }
@Test fun postsToTheRightPaths() = runTest { /* each method hits /stt, /tts, /understand, /agent-step, /log-action, /pair, /family-join, /family-token */ }
@Test fun familyJoinSendsAppKey() = runTest { /* familyJoin -> x-app-key header, no device or member token */ }
@Test fun familyTokenSendsMemberToken() = runTest { /* memberToken "m1" -> x-member-token: m1; null -> BackendError("unauthorized"), no request */ }
```
  To keep the tests fast, the timeouts are constructor parameters with the defaults above.
- [x] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.net.*'`. Expected: FAIL. Implement the client, then run again. Expected: PASS.
- [x] 3. Fill in `NetModule`, with the debug action "Ping understand", which sends `understand.request.ride-hi` and shows the reply's intent.
- [x] 4. Ask the human to approve the commit `feat(net): http backend client`.

**Done when**
- The client tests pass.
- "Ping understand" returns `ride` from the deployed backend. This check moves to CH-50 if the backend is not deployed yet.

## Log
- 2026-11-28 05:44 claimed by agent:claude-ch-25
- 2026-11-28 05:44 worktree .worktrees/ch-25-http-backend-client on branch ch-25-http-backend-client (from main efe6107); lead agent:claude-lead merges and then deletes the branch and worktree
- 2026-11-28 06:14 agent done: HttpBackendClientTest 25 and NetModuleTest 5 (30 net tests; 4 deliberate breaks each caught); full suite 76/76 and lint clean on the branch. Real-clock coroutine timer enforces each budget and cancels the OkHttp call (OkHttp call/read/write timeouts off; its callTimeout cannot end a stuck DNS lookup); Timeouts is a 6th constructor parameter. Redirects not followed; tokens never echoed; one credential per call (x-device-token for device calls, x-app-key for pair and family-join, x-member-token for family-token, following the real handlers where the card text was inconsistent). The agent staged; the lead committed 865981b and merged 2eabcc1
- 2026-11-28 06:15 status -> done: merged to main as 2eabcc1; lead re-ran the full unit suite and assembleDebug on main (with CH-13 and CH-23 also merged): 203 passed, 0 failed; branch and worktree deleted. 'Ping understand' against the deployed backend moves to CH-50 (needs a paired phone)
