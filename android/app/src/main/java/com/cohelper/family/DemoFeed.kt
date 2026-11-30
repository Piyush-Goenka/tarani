package com.cohelper.family

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.model.Risk

/**
 * The demo feed bundled in the app, for the debug action "Check the demo log chain": 13 chained events
 * (contracts/fixtures/family-feed.response.demo.json, copied byte for byte; ChainCheckTest fails if the
 * copy drifts from the contract).
 */
internal object DemoFeed {

    fun feed(): FamilyFeedResponse = ContractJson.decodeFromString(FamilyFeedResponse.serializer(), JSON)

    /**
     * ChainCheck over the demo log as stored, then over a copy whose first high-risk event (the missed
     * medicine) was rewritten after the fact, to show that the edit is caught.
     */
    fun report(): String {
        val feed = feed()
        val target = feed.events.first { it.risk == Risk.HIGH }
        val edited = feed.events.map { if (it.seq == target.seq) it.copy(summary_en = "Medicine taken") else it }
        return buildString {
            appendLine("Demo log for ${feed.family.parent_name}, ${feed.events.size} events:")
            appendLine(FamilyLogText.chainLine(ChainCheck.firstBrokenSeq(feed.family.id, feed.events)))
            appendLine()
            appendLine("The same log with event ${target.seq} (\"${target.summary_en}\") rewritten:")
            append(FamilyLogText.chainLine(ChainCheck.firstBrokenSeq(feed.family.id, edited)))
        }
    }

    const val JSON: String = """{
  "family": {
    "id": "d07dec68-3e86-4f99-9336-584b275077e4",
    "parent_name": "Asha",
    "home_language": "hi"
  },
  "events": [
    {
      "event_id": "0ded2788-a374-4faa-9c53-0e82da755817",
      "task_id": null,
      "kind": "reminder_fired",
      "risk": "none",
      "summary_en": "Reminder: BP ki dawai",
      "summary_parent": "BP की दवाई लेने का समय हो गया है।",
      "parent_language": "hi",
      "payload": {
        "reminder_id": "rem-1",
        "label": "BP ki dawai",
        "fired_at": "2026-11-28T08:00:00.212+05:30"
      },
      "client_ts": "2026-11-28T08:00:00.212+05:30",
      "seq": 1,
      "server_ts": "2026-11-28T02:30:00.734Z",
      "prev_hash": "0000000000000000000000000000000000000000000000000000000000000000",
      "hash": "a5fbfe4490fd33e496f0e68822af7eb43262d7926aa62bd5c364ebba62c326d0"
    },
    {
      "event_id": "80a40cb6-f0d1-4ea9-a699-adb98603b718",
      "task_id": null,
      "kind": "reminder_taken",
      "risk": "none",
      "summary_en": "Medicine taken: BP ki dawai",
      "summary_parent": "आपने BP की दवाई ले ली।",
      "parent_language": "hi",
      "payload": {
        "reminder_id": "rem-1",
        "label": "BP ki dawai",
        "fired_at": "2026-11-28T08:00:00.212+05:30"
      },
      "client_ts": "2026-11-28T08:03:41.508+05:30",
      "seq": 2,
      "server_ts": "2026-11-28T02:33:42.061Z",
      "prev_hash": "a5fbfe4490fd33e496f0e68822af7eb43262d7926aa62bd5c364ebba62c326d0",
      "hash": "24c69341dd64c4f869664c57aec2f80d083d0d2b1f4b7d152b37c4f023dd5d22"
    },
    {
      "event_id": "0350cee8-91da-4539-ba5c-3038c36a2229",
      "task_id": null,
      "kind": "reminder_fired",
      "risk": "none",
      "summary_en": "Reminder: Sugar ki dawai",
      "summary_parent": "शुगर की दवाई लेने का समय हो गया है।",
      "parent_language": "hi",
      "payload": {
        "reminder_id": "rem-2",
        "label": "Sugar ki dawai",
        "fired_at": "2026-11-28T09:00:00.187+05:30"
      },
      "client_ts": "2026-11-28T09:00:00.187+05:30",
      "seq": 3,
      "server_ts": "2026-11-28T03:30:00.655Z",
      "prev_hash": "24c69341dd64c4f869664c57aec2f80d083d0d2b1f4b7d152b37c4f023dd5d22",
      "hash": "84cd646e0bdeba9b8ec1e4677bf4dcda76c47e70fecc7596954f50269b1d287a"
    },
    {
      "event_id": "aac28ae4-ebb9-4719-8fb8-57d4c994661f",
      "task_id": null,
      "kind": "reminder_missed",
      "risk": "high",
      "summary_en": "Missed medicine: Sugar ki dawai",
      "summary_parent": "शुगर की दवाई अभी तक नहीं ली गई।",
      "parent_language": "hi",
      "payload": {
        "reminder_id": "rem-2",
        "label": "Sugar ki dawai",
        "fired_at": "2026-11-28T09:00:00.187+05:30"
      },
      "client_ts": "2026-11-28T09:20:00.341+05:30",
      "seq": 4,
      "server_ts": "2026-11-28T03:50:00.902Z",
      "prev_hash": "84cd646e0bdeba9b8ec1e4677bf4dcda76c47e70fecc7596954f50269b1d287a",
      "hash": "1fc6a7ba2d4175b547f7af9871aaacf8a3ec090ea4d7a9bd63243a93e3ba01a5"
    },
    {
      "event_id": "1e3d86a3-99be-4082-ae55-d52295240504",
      "task_id": "t1",
      "kind": "task_started",
      "risk": "none",
      "summary_en": "Started grocery order (rehearsal): 1 kg capsicum on Blinkit",
      "summary_parent": "Blinkit से 1 किलो शिमला मिर्च मँगाने का काम शुरू किया।",
      "parent_language": "hi",
      "payload": {
        "intent": "grocery",
        "slots": {
          "items": [
            {
              "name": "capsicum",
              "qty": 1,
              "unit": "kg"
            }
          ],
          "app": "blinkit"
        }
      },
      "client_ts": "2026-11-28T10:15:08.120+05:30",
      "seq": 5,
      "server_ts": "2026-11-28T04:45:08.689Z",
      "prev_hash": "1fc6a7ba2d4175b547f7af9871aaacf8a3ec090ea4d7a9bd63243a93e3ba01a5",
      "hash": "ca342d7afafd0a9d01eeb4c0df33ca66d022b38bf114d3fd1f435938f1f4c6f0"
    },
    {
      "event_id": "bceee692-fca5-4889-8e52-27e5d7348863",
      "task_id": "t1",
      "kind": "confirmation_asked",
      "risk": "none",
      "summary_en": "Asked to confirm the order: Capsicum (Shimla Mirch), ₹45, cash on delivery",
      "summary_parent": "ऑर्डर से पहले पूछा: शिमला मिर्च, ₹45, कैश ऑन डिलीवरी।",
      "parent_language": "hi",
      "payload": {
        "category": "order",
        "summary": "कार्ट में Capsicum (Shimla Mirch) है, कुल ₹45, कैश ऑन डिलीवरी। ऑर्डर कर दूँ?",
        "amount_inr": 45
      },
      "client_ts": "2026-11-28T10:16:02.433+05:30",
      "seq": 6,
      "server_ts": "2026-11-28T04:46:02.977Z",
      "prev_hash": "ca342d7afafd0a9d01eeb4c0df33ca66d022b38bf114d3fd1f435938f1f4c6f0",
      "hash": "faba508538a2ee9a0d15bea239ebe538ee15715ea5d102fd4a0d3a7330b35162"
    },
    {
      "event_id": "317d202f-d6cf-47cb-8584-45bff0ad0272",
      "task_id": "t1",
      "kind": "confirmation_given",
      "risk": "none",
      "summary_en": "Asha said yes twice",
      "summary_parent": "आपने दो बार हाँ कहा।",
      "parent_language": "hi",
      "payload": {},
      "client_ts": "2026-11-28T10:16:11.076+05:30",
      "seq": 7,
      "server_ts": "2026-11-28T04:46:11.544Z",
      "prev_hash": "faba508538a2ee9a0d15bea239ebe538ee15715ea5d102fd4a0d3a7330b35162",
      "hash": "79907dae8bfe286bb5d701471ea4acef7ad7632c7c02d603608417b9a573c592"
    },
    {
      "event_id": "021c94ac-088e-4ea8-b6bf-acb0fa9a1101",
      "task_id": "t1",
      "kind": "action_blocked",
      "risk": "none",
      "summary_en": "Rehearsal: stopped one tap before Place order",
      "summary_parent": "अभ्यास मोड: Place order दबाने से पहले रोक दिया है।",
      "parent_language": "hi",
      "payload": {
        "reason": "REHEARSAL_STOP",
        "action_type": "tap",
        "package": "com.grofers.customerapp"
      },
      "client_ts": "2026-11-28T10:16:12.310+05:30",
      "seq": 8,
      "server_ts": "2026-11-28T04:46:12.851Z",
      "prev_hash": "79907dae8bfe286bb5d701471ea4acef7ad7632c7c02d603608417b9a573c592",
      "hash": "019456d9a8fd7573dc5142a605deebdecb8fabb4ed018184a8d3c33e232a51d5"
    },
    {
      "event_id": "2146c17e-0053-4dd1-87d0-832f1d8bb507",
      "task_id": "t1",
      "kind": "task_done",
      "risk": "none",
      "summary_en": "Rehearsal complete: grocery order not placed (Capsicum, ₹45, cash on delivery)",
      "summary_parent": "अभ्यास पूरा हुआ। असली ऑर्डर नहीं किया गया।",
      "parent_language": "hi",
      "payload": {
        "intent": "grocery",
        "result": "Rehearsal complete: stopped before Place order in Blinkit, ₹45 cash on delivery",
        "rehearsal": true
      },
      "client_ts": "2026-11-28T10:16:12.355+05:30",
      "seq": 9,
      "server_ts": "2026-11-28T04:46:13.098Z",
      "prev_hash": "019456d9a8fd7573dc5142a605deebdecb8fabb4ed018184a8d3c33e232a51d5",
      "hash": "2ef17252a47963d0f7368a60a219220083bb4c3202308910ec92bedada32476b"
    },
    {
      "event_id": "0bbefe17-8cc7-4fd9-9f18-5320ec5f18d3",
      "task_id": "t2",
      "kind": "task_started",
      "risk": "none",
      "summary_en": "Started auto ride to Hanuman Mandir",
      "summary_parent": "हनुमान मंदिर के लिए ऑटो बुलाने का काम शुरू किया।",
      "parent_language": "hi",
      "payload": {
        "intent": "ride",
        "slots": {
          "place_label": "Hanuman Mandir",
          "destination_query": "Hanuman Mandir",
          "ride_type": "auto"
        }
      },
      "client_ts": "2026-11-28T11:30:05.240+05:30",
      "seq": 10,
      "server_ts": "2026-11-28T06:00:05.796Z",
      "prev_hash": "2ef17252a47963d0f7368a60a219220083bb4c3202308910ec92bedada32476b",
      "hash": "ccf82f189777f35ee13ec1f2e75fcac60197ba8e05a6865cab7e9f5a86c60936"
    },
    {
      "event_id": "9d1912f9-f86b-40db-9f22-5c64307f67d7",
      "task_id": "t2",
      "kind": "confirmation_asked",
      "risk": "none",
      "summary_en": "Asked to confirm the ride: Auto to Hanuman Mandir, ₹120, cash, 3 min away",
      "summary_parent": "बुक करने से पहले पूछा: ऑटो, ₹120, कैश।",
      "parent_language": "hi",
      "payload": {
        "category": "ride_request",
        "summary": "हनुमान मंदिर के लिए ऑटो: ₹120, 3 मिनट में आएगा, पैसे कैश में। बुक कर दूँ?",
        "amount_inr": 120
      },
      "client_ts": "2026-11-28T11:30:41.618+05:30",
      "seq": 11,
      "server_ts": "2026-11-28T06:00:42.140Z",
      "prev_hash": "ccf82f189777f35ee13ec1f2e75fcac60197ba8e05a6865cab7e9f5a86c60936",
      "hash": "683356ef0ca1e1b185790cfab12e360486be4baddb9fb997735d21c8c3497b6b"
    },
    {
      "event_id": "bc7232c1-76a1-492e-a3d3-ff8decd41510",
      "task_id": "t2",
      "kind": "confirmation_given",
      "risk": "none",
      "summary_en": "Asha said yes twice",
      "summary_parent": "आपने दो बार हाँ कहा।",
      "parent_language": "hi",
      "payload": {},
      "client_ts": "2026-11-28T11:30:50.902+05:30",
      "seq": 12,
      "server_ts": "2026-11-28T06:00:51.371Z",
      "prev_hash": "683356ef0ca1e1b185790cfab12e360486be4baddb9fb997735d21c8c3497b6b",
      "hash": "2bd930b9f2ca775899c0d84b91d997de2711329738b6d4d5262e2941b4f6d802"
    },
    {
      "event_id": "b415bac8-81ba-4df6-9116-83d277af804e",
      "task_id": "t2",
      "kind": "task_done",
      "risk": "low",
      "summary_en": "Ride requested: Auto to Hanuman Mandir, ₹120",
      "summary_parent": "ऑटो बुक हो गया है, 3 मिनट में आएगा। पैसे कैश में देने हैं।",
      "parent_language": "hi",
      "payload": {
        "intent": "ride",
        "result": "Ride requested: Auto to Hanuman Mandir, ₹120"
      },
      "client_ts": "2026-11-28T11:30:58.474+05:30",
      "seq": 13,
      "server_ts": "2026-11-28T06:00:59.023Z",
      "prev_hash": "2bd930b9f2ca775899c0d84b91d997de2711329738b6d4d5262e2941b4f6d802",
      "hash": "c3e35191ef4622e632b59c3db39b171a74d703d0daa13afb663f7cc19eca1e15"
    }
  ],
  "last_seen": "2026-11-28T06:02:13.448Z"
}
"""
}
