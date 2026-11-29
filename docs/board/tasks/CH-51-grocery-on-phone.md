---
id: CH-51
title: Grocery flow on a phone
status: todo
priority: P0
lane: integration
suggested_owner: teammate-a
owner: none
estimate: M
depends_on: [CH-50, CH-19]
owns_paths: [android/app/src/main/java/com/cohelper/flows/FlowsModule.kt, docs/research/integration/CH-51.md]
---

# CH-51: Grocery flow on a phone

**Goal:** Run demo flow 2 for real: "Ek kilo shimla mirch mangwa do". It searches, adds the item, reads back the cart and total, checks Cash on Delivery, asks for two "haan" answers, and stops before "Place order".

**Read first:** CH-19 and its Log, `docs/research/device-spike.md`, plan › Global Constraints (Money, Consent).

**Steps**
- [ ] 1. Register the grocery executor in `FlowsModule.executors`, if CH-50 did not already. The router reads that map, so `ConversationModule` needs no change. Rebuild and install over ADB.
- [ ] 2. Make sure the grocery app is logged in, with the demo address and Cash on Delivery available there (CH-04).
- [ ] 3. Run the request three times in Hindi and once in Bengali. Each run must show:
  - The item is found and added.
  - The cart read-back includes the total.
  - Cash on Delivery is selected before consent.
  - Two confirmations are asked.
  - It stops before "Place order", and the dashboard shows the steps.
- [ ] 4. Failure drill: in one run, switch the payment to UPI in the app first. Expected: Co-helper switches it back to Cash on Delivery, or says CASH_UNAVAILABLE and places nothing.
- [ ] 5. A real order happens only if the human explicitly asks for one in this card's Log (one small item, Cash on Delivery, with rehearsal turned off for that run only). Otherwise skip this step.
- [ ] 6. Record the timings and issues in `docs/research/integration/CH-51.md`, then ask the human to approve any wiring commit.

**Done when**
- Three Hindi rehearsal runs and one Bengali run succeed.
- The UPI drill never places an order.

## Log
- 2026-11-28 06:58 from CH-19: use the debug action 'Grocery rehearsal: 1 kg capsicum'; on Android 10 check whether results appear while typing or only suggestions (the submit_unsupported path); check the real ADD, '+', cart total, payment row, Cash on Delivery and Place order labels and record selector changes in the CH-19 Log; add real/zepto-search-results.xml and real/zepto-cart-cod.xml to switch on the Zepto tests; expect CASH_UNAVAILABLE in the UPI drill until CH-50 narrows the 'pay' pattern
- 2026-11-29 23:36 Fixture coverage now distinguishes opening the payment picker, selecting Cash on Delivery and attempting checkout. Current phone selectors and the rehearsal runs are still pending.
