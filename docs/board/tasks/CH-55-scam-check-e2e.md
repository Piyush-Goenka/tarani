---
id: CH-55
title: Scam check end to end
status: todo
priority: P1
lane: integration
suggested_owner: teammate-b
owner: none
estimate: S
depends_on: [CH-50, CH-21, CH-26, CH-35]
owns_paths: [android/app/src/main/java/com/cohelper/flows/scam/ScamModule.kt, docs/research/integration/CH-55.md]
---

# CH-55: Scam check end to end

**Goal:** The scam check, live:
1. The parent shares a staged scam SMS to Co-helper.
2. Co-helper says in Hindi that it looks like a scam and gives the advice.
3. The family phone gets a push notification.
4. "1930 pe call karoon?" gets a "haan", and the dialer opens with 1930.

**Read first:** CH-21 and its Log; spec › the scam statistics and the "Scam guard" row.

**Steps**
- [ ] 1. Wire `ScamModule` into the router and the share entry, if CH-50 did not already. Rebuild and install.
- [ ] 2. Write a staged message: "Your KYC is pending. Your account will be blocked today. Update now: http://kyc-update.example.com". Send it to the phone as an SMS from a teammate, or paste it into a notes app and share from there. Never use a real scam link.
- [ ] 3. Share it to Co-helper. Expected:
  - A Hindi verdict of `likely_scam`, with the advice.
  - The family phone's notification arrives within 10 s.
  - The 1930 offer, where "haan" opens the dialer and "nahi" does not.
- [ ] 4. Share a harmless message ("Dinner at 8?"). Expected: `looks_safe`, and no alert.
- [ ] 5. Record the results in `docs/research/integration/CH-55.md`, then ask the human to approve any wiring commit.

**Done when**
- Both shares behave as expected on a real phone, with the alert received.

## Log
