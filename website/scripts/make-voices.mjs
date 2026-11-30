// Makes one mp3 per spoken line of the demo flows: public/demo/voice/<flowId>-<stepIndex>.mp3.
// Run from website/:  ELEVENLABS_API_KEY=... [SAHAY_VOICE_ID=...] node scripts/make-voices.mjs
// Existing files are skipped, so delete one to regenerate it.
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { flows } from "../src/content.ts";

const key = process.env.ELEVENLABS_API_KEY;
if (!key) throw new Error("Set ELEVENLABS_API_KEY");
const voices = {
  parent: process.env.MAA_VOICE_ID ?? "OwA6IqdLakQOd19pSLOn", // Mahi, mature Hindi female
  cohelper: process.env.SAHAY_VOICE_ID ?? "diwmCoikrXSjiTKbIHz9", // Devi, Indian female (Sahay app voice)
};
// How a line is said out loud when the screen text has numbers or "₹" (TTS reads "₹120" as "RS 120").
const spoken = {
  "ride-hi-5": "हनुमान मंदिर के लिए ऑटो एक सौ बीस रुपये में आएगा, तीन मिनट में पहुँच जाएगा, पैसे कैश में देने हैं। बुक कर दूँ?",
  "ride-hi-10": "ऑटो बुक हो गया है, तीन मिनट में आएगा। पैसे कैश में देने हैं। परिवार वाले भी इसे देख सकते हैं।",
  "ride-ta-5": "ஹனுமான் மந்திருக்கு ஆட்டோ, நூற்று இருபது ரூபாய், மூன்று நிமிடத்தில் வரும், கேஷாகக் கொடுக்க வேண்டும். புக் செய்யட்டுமா?",
  "ride-ta-10": "ஆட்டோ புக் ஆகிவிட்டது, மூன்று நிமிடத்தில் வரும். கட்டணத்தை டிரைவரிடம் கேஷாகக் கொடுங்கள். குடும்பத்தினரும் இதைப் பார்க்கலாம்.",
  "ride-bn-5": "হনুমান মন্দিরের অটো, একশো কুড়ি টাকা, তিন মিনিটে আসবে, ভাড়া ক্যাশে দিতে হবে। বুক করে দেব?",
  "ride-bn-10": "অটো বুক হয়ে গেছে, তিন মিনিটে আসবে। ভাড়াটা ক্যাশে দেবেন। পরিবারের লোকেরাও এটা দেখতে পাবেন।",
  "ride-en-5": "Auto to Hanuman Mandir, a hundred and twenty rupees, arrives in three minutes, pay in cash. Shall I book it?",
  "grocery-bn-5": "কার্টে আছে এক কেজি ক্যাপসিকাম, মোট পঁয়তাল্লিশ টাকা, ক্যাশ অন ডেলিভারি। অর্ডার করে দেব?",
  "grocery-bn-10": "অর্ডার হয়ে গেছে, পনেরো মিনিটে আসবে। টাকাটা ডেলিভারির সময় দেবেন। পরিবারের লোকেরাও এটা দেখতে পাবেন।",
};
const outDir = new URL("../public/demo/voice/", import.meta.url);
mkdirSync(outDir, { recursive: true });

for (const flow of flows) {
  for (const [index, step] of flow.steps.entries()) {
    const voice = voices[step.speaker];
    if (!voice) continue; // screen actions and family alerts are not spoken
    const file = new URL(`${flow.id}-${index}.mp3`, outDir);
    if (existsSync(file) && process.env.FORCE !== step.speaker && !process.env.ONLY?.split(",").includes(`${flow.id}-${index}`)) continue; // FORCE=cohelper redoes one speaker
    const response = await fetch(
      `https://api.elevenlabs.io/v1/text-to-speech/${voice}?output_format=mp3_22050_32`,
      {
        method: "POST",
        headers: { "xi-api-key": key, "content-type": "application/json" },
        body: JSON.stringify({
          text: spoken[`${flow.id}-${index}`] ?? step.text,
          model_id: "eleven_multilingual_v2",
          voice_settings: { stability: 0.5, similarity_boost: 0.75 },
        }),
      },
    );
    if (!response.ok) throw new Error(`${flow.id}-${index}: ${response.status} ${await response.text()}`);
    writeFileSync(file, Buffer.from(await response.arrayBuffer()));
    console.log(`wrote ${flow.id}-${index}.mp3`);
  }
}
