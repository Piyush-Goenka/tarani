// Every piece of copy on the page, every number and its source, in one file.
// Change productName to update the website name and demo copy.
// Rules: no em dash, no real people or contact details, no download link, no banned claims
// (see content.test.ts). Translations other than Hindi are drafts that need a native speaker.

import type {
  Comparison,
  Feature,
  Flow,
  Links,
  NavLink,
  PhoneLabels,
  PhoneLang,
  ScreenId,
  Site,
  Source,
  Stat,
  StatVisual,
  TargetId,
  TimelineEvent,
} from "./types";

const productName = "Sahay";

export const site: Site = {
  name: productName,
  subhead:
    `${productName} lets parents book a ride, order groceries, or find their way by speaking in the language they use at home.`,
  description:
    `${productName} is a voice-first Android helper for older parents in India. They speak in their own language, and it books rides and groceries in their own apps, asking twice before anything final.`,
  team: "Made by Team WeWin: Vansh Chitransh and Piyush Goenka.",
};

export const nav: NavLink[] = [
  { label: "How it works", href: "#how-it-works" },
  { label: "For families", href: "#families" },
  { label: "Safety", href: "#safety" },
];

export const header = { skip: "Skip to content", navigation: "Sections" };

export const hero = {
  headline: "Everyday help,",
  accent: "in their own words.",
  eyebrow: "India Runs on Voice · Build for Bharat",
  nameHindi: "सहाय",
  meaning: "help, from someone who stays beside you",
  pitch: `Our parents say the errand out loud. ${productName} does it inside the apps already on their phone, asks twice before anything that costs money,`,
  pitchTail: "and the family sees every step.",
  primaryCta: "Try the demo",
  primaryHref: "#see-it-work",
  demoCta: "Watch the 2-minute demo",
  chatLabel: "Example: Maa books an auto by voice",
  chat: {
    parent: "Maa",
    ask: "Hanuman Mandir jaana hai, ek auto bula do.",
    readBack: `${productName} reads it back`,
    confirm: "Hanuman Mandir ke liye auto, paise cash mein. Book karun?",
    yes: "हाँ",
    result: "Then the auto is booked, cash, and her son sees it in the log.",
  },
  replay: "Play again",
};

// Every reference the pitch deck cites, in the deck's order, so footnote [n] matches the deck.
const refs = {
  unfpa: { title: "UNFPA and IIPS, India Ageing Report 2023", url: "https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf", year: 2023 },
  theprint: { title: "ThePrint, analysis of NSS CMS: Telecom 2025", url: "https://theprint.in/opinion/from-aadhaar-to-upi-how-indias-digital-rails-can-include-not-exclude-older-adults/3053392/", year: 2026 },
  mha: { title: "MHA reply in Rajya Sabha (Q.267, 12 Mar 2025), via The Wire", url: "https://m.thewire.in/article/tech/indians-lost-nearly-rs-2000-crore-to-digital-arrest-scams-in-2024-report", year: 2025 },
  pib: { title: "PIB, Ministry of Social Justice and Empowerment, 23 Sep 2026", url: "https://www.pib.gov.in/PressReleasePage.aspx?PRID=2314163", year: 2026 },
  mea: { title: "Ministry of External Affairs, Population of Overseas Indians", url: "https://mea.gov.in/population-of-overseas-indians.htm", year: 2026 },
  nss: { title: "NSS 78th round (2020-21), via Unacademy", url: "https://unacademy.com/content/upsc/daily-news-analysis-computer-literacy-in-india-5-july/", year: 2021 },
  sarvam: { title: "Sarvam AI, Bulbul text-to-speech models", url: "https://docs.sarvam.ai/api/getting-started/models/bulbul", year: 2026 },
  elevenlabs: { title: "ElevenLabs, models and language support", url: "https://elevenlabs.io/docs/overview/models", year: 2026 },
  repo: { title: `${productName} source code, tests and safety rules (Team WeWin)`, url: "https://github.com/Piyush-Goenka/tarani", year: 2026 },
  telangana: { title: "Telangana Today, 9 Aug 2026", url: "https://telanganatoday.com/hyderabad-cybercrime-senior-citizens-lose-rs-102-crore-in-19-months", year: 2026 },
  playProtect: { title: "Google India, enhanced fraud protection pilot", url: "https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/", year: 2024 },
  esper: { title: "Esper, Android 13 sideloading restriction", url: "https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis", year: 2022 },
} satisfies Record<string, Source>;

export const problem = {
  tag: "The problem, in numbers",
  heading: "India is ageing fast,",
  accent: "and the phone wasn't built for it.",
  quote: "“Beta, cab kaise book karte hain?”",
  quoteNote: "Every one of us has got this call. The app is already on her phone. The screen is the wall.",
};

export const stats: (Stat & StatVisual)[] = [
  {
    value: "149M",
    label: "Indians are 60 or older (2022). By 2050 it is 347 million, about 1 in 5 Indians.",
    source: refs.unfpa,
    count: { to: 149, unit: "M" },
    bars: [
      { label: "2022", value: 149, text: "149M" },
      { label: "2050", value: 347, text: "347M" },
    ],
  },
  {
    value: "2 in 5",
    label: "over-60s can use the internet at all, on any device.",
    source: refs.theprint,
    people: { filled: 2, total: 5 },
  },
  {
    value: "1 in 5",
    label: "live alone or only with a spouse. The kids moved away for work.",
    source: refs.unfpa,
    people: { filled: 1, total: 5 },
  },
  {
    value: "₹1,935 cr",
    label: "lost to digital-arrest scams in 2024, across 1.23 lakh cases (all ages).",
    source: refs.mha,
    count: { to: 1935, prefix: "₹", unit: "cr" },
  },
  {
    value: "29 lakh+",
    label: "calls to ELDERLINE 14567 since Oct 2021. Older people already ask for help by voice.",
    source: refs.pib,
    count: { to: 29, unit: "lakh+" },
  },
];

export const featuresSection = {
  heading: "What it does",
};

export const features: Feature[] = [
  {
    icon: "language",
    title: "It replies in your language",
    body: "Speak Hindi, Tamil, Bengali or seven other Indian languages, or English, and the answer comes back in the same one.",
  },
  {
    icon: "apps",
    title: "It works in your own apps",
    body: "Rides, groceries, routes and forms, done in the apps already on your phone while you watch.",
  },
  {
    icon: "money",
    title: "It never touches your money",
    body: "Cash rides and Cash on Delivery only. It stops at any UPI, OTP or PIN screen and keeps to a spending cap.",
  },
  {
    icon: "twice",
    title: "It asks twice, and stops on “ruko”",
    body: "Nothing final happens without two yeses. Say “ruko” or press stop at any moment.",
  },
  {
    icon: "reminder",
    title: "Medicine reminders that follow up",
    body: "It reminds you, asks again after 10 minutes, and tells the family if a dose is missed.",
  },
  {
    icon: "scam",
    title: "A scam check",
    body: "Share a doubtful message and it tells you if it looks like fraud, with a one-tap call to the 1930 helpline.",
  },
  {
    icon: "family",
    title: "Family mode",
    body: "Your children get a push alert when something needs them, and a daily summary for everything else.",
  },
  {
    icon: "log",
    title: "One log for both of you",
    body: "You and your family see the same list of every step, and it shows if any entry was changed.",
  },
];

export const seeItWork = {
  kicker: `How ${site.name} works`,
  heading: "One big button.",
  headingAccent: "She talks, it does.",
  intro: "Pick an errand and press play. Watch what Maa says, what the app does on her phone, and what lands in the family log.",
  note: "Scripted walkthrough with sample prices and times. The recordings below are the real app.",
  errandLabel: "Pick an errand",
  tabs: [
    { kind: "ride", label: "Ride (Hindi)", sub: "Uber auto, paid in cash" },
    { kind: "grocery", label: "Groceries (Bengali)", sub: "Blinkit, cash on delivery" },
    { kind: "reminder", label: "Missed medicine", sub: "BP tablet, family gets told" },
  ] as const,
  stages: [
    { mark: "१", label: "She speaks" },
    { mark: "२", label: `${site.name} reads it back` },
    { mark: "हाँ", label: "She says haan, twice" },
    { mark: "४", label: "It does the errand" },
    { mark: "५", label: "Family sees it" },
  ],
  recordings: {
    heading: "Real phone, real recording",
    intro: "This is the actual prototype on a OnePlus Nord 4, recorded on 30 November. We only trimmed the clips. Rehearsal mode was on, so the Blinkit run stops at checkout.",
    play: "Play",
    pause: "Pause",
    soundOn: "Play with sound",
    soundOff: "Sound off",
    speaking: "is speaking",
    clips: [
      {
        id: "blinkit",
        title: "Capsicum from Blinkit, asked in Hindi",
        duration: "30 sec",
        hasAudio: true,
        voice: [
          { start: 3.5, end: 5.4, speaker: "Maa" },
          { start: 5.8, end: 7.9, speaker: site.name },
        ],
        captions: [
          { at: 0, text: "Home screen. One big yellow button that says press to speak." },
          { at: 3, text: "She asks for capsicum. Sahay works out what she wants." },
          { at: 6, text: "It asks back in Hindi: 1 shimla mirch from Blinkit, cash on delivery? Buttons for yes, no and misheard." },
          { at: 8, text: "After the yes it opens Blinkit by itself." },
          { at: 12, text: "Types capsicum in search and adds it to the cart." },
          { at: 20, text: "Goes to checkout. The red stop button stays on screen the whole time." },
        ],
      },
      {
        id: "onboarding",
        title: "Setting it up for Maa",
        duration: "20 sec",
        hasAudio: false,
        voice: [],
        captions: [
          { at: 0, text: "Her name and home language. Hindi is picked." },
          { at: 4, text: "Connect the family: a six letter code and a QR the kids scan." },
          { at: 8, text: "Medicine reminders: said out loud, asked again after 10 minutes, family told after 20." },
          { at: 10, text: "Safety: rehearsal mode on and a ₹1,500 spending cap." },
          { at: 16, text: "A summary of what was set, then the home screen with the mic." },
        ],
      },
    ],
  },
  walkthrough: {
    heading: "The full walkthrough",
    play: "Play the walkthrough video",
    note: "The video loads from YouTube only after you press play.",
  },
  languageLabel: "Language",
  languages: [
    { lang: "hi", label: "हिंदी" },
    { lang: "ta", label: "தமிழ்" },
    { lang: "bn", label: "বাংলা" },
    { lang: "en", label: "English" },
  ] as { lang: PhoneLang; label: string }[],
  speakers: { parent: "Asha", cohelper: site.name, app: "On screen", family: "Family phone" },
};

export const demoPlayer = {
  play: "Play",
  playSound: "Play with sound",
  pause: "Pause",
  soundOn: "Sound on",
  soundOff: "Sound off",
  speaking: "is speaking",
  listen: "Listen",
  replay: "Play again",
  previous: "Previous step",
  next: "Next step",
  transcript: "Read the full conversation",
  step: "Step {n} of {total}",
  consent: "Confirmed {n} of 2 times",
  time: "7:30",
  goTo: "Go to step {n}",
  stages: "Where we are",
  conversation: "What was said",
  logHeading: "Family log",
  logNote: "Every line carries the hash of the line before it. Change one line and the chain after it breaks.",
  logEmpty: "Nothing yet. Lines appear here as the errand goes on.",
  logYes: "Asha said yes ({n} of 2)",
  logChecked: "Chain checked: no line was changed",
};

type AppPreview = {
  title: string;
  detail?: string;
  rows: { label: string; value?: string; target?: TargetId }[];
  action?: { label: string; target: TargetId };
  theme: "route" | "cart" | "reminder" | "success";
};

export const appPreviews: Record<Exclude<ScreenId, "home" | "family-alert">, AppPreview> = {
  "ride-list": {
    title: "Choose a ride", detail: "Hanuman Mandir", theme: "route",
    rows: [{ label: "Auto", value: "₹120", target: "ride-auto" }],
  },
  "ride-cash": {
    title: "Payment method", detail: "Auto to Hanuman Mandir", theme: "route",
    rows: [{ label: "Cash", target: "ride-cash" }],
  },
  "ride-confirm": {
    title: "Confirm your ride", detail: "Hanuman Mandir", theme: "route",
    rows: [{ label: "Auto (cash)", value: "₹120" }],
    action: { label: "Book Auto", target: "ride-confirm" },
  },
  "ride-booked": {
    title: "Auto booked", detail: "Arrives in 3 minutes", theme: "success",
    rows: [{ label: "Hanuman Mandir" }, { label: "Cash", value: "₹120" }],
  },
  "grocery-search": {
    title: "Groceries", detail: "Search results for capsicum", theme: "cart",
    rows: [{ label: "Capsicum (1 kg)", value: "₹45", target: "grocery-add" }],
  },
  "grocery-cart": {
    title: "Your cart", detail: "Capsicum (1 kg)", theme: "cart",
    rows: [{ label: "Cash on delivery", value: "₹45", target: "grocery-cod" }],
    action: { label: "Place order", target: "grocery-place" },
  },
  "grocery-placed": {
    title: "Order placed", detail: "Arrives in 15 minutes", theme: "success",
    rows: [{ label: "Capsicum (1 kg)" }, { label: "Cash on delivery", value: "₹45" }],
  },
  reminder: {
    title: "Medicine reminder", detail: "8:00, BP ki dawai", theme: "reminder",
    rows: [], action: { label: "Taken", target: "reminder-taken" },
  },
  "reminder-repeat": {
    title: "Medicine still due", detail: "8:10, BP ki dawai", theme: "reminder",
    rows: [], action: { label: "Taken", target: "reminder-taken" },
  },
};

// The ride flow mirrors the demo data in contracts/fixtures/family-feed.response.demo.json:
// an auto to Hanuman Mandir, ₹120, 3 minutes, paid in cash. Every ride variant uses the same
// screens and targets, so the language switch replays the same task.
export const flows: Flow[] = [
  {
    id: "ride-hi",
    kind: "ride",
    title: "Ride (Hindi)",
    lang: "hi",
    steps: [
      { speaker: "parent", lang: "hi", screen: "home", target: "mic", text: "हनुमान मंदिर जाना है, एक ऑटो बुला दो।", gloss: "I need to go to Hanuman Mandir. Call me an auto." },
      { speaker: "cohelper", lang: "hi", text: "हनुमान मंदिर के लिए ऑटो बुलाना है, सही?", gloss: "An auto to Hanuman Mandir, right?" },
      { speaker: "parent", lang: "hi", text: "हाँ, सही है।", gloss: "Yes, that is right." },
      { speaker: "app", lang: "hi", screen: "ride-list", target: "ride-auto", text: "Uber खोला, ऑटो चुना।", gloss: "Opened Uber and chose Auto." },
      { speaker: "app", lang: "hi", screen: "ride-cash", target: "ride-cash", text: "पेमेंट का तरीका: कैश।", gloss: "Payment method: Cash." },
      { speaker: "cohelper", lang: "hi", screen: "ride-confirm", target: "ride-confirm", text: "हनुमान मंदिर के लिए ऑटो: ₹120, 3 मिनट में आएगा, पैसे कैश में। बुक कर दूँ?", gloss: "Auto to Hanuman Mandir: ₹120, arrives in 3 minutes, pay in cash. Shall I book it?" },
      { speaker: "parent", lang: "hi", confirm: true, text: "हाँ।", gloss: "Yes." },
      { speaker: "cohelper", lang: "hi", text: "पक्का? हाँ बोलिए तो मैं आगे बढ़ूँ।", gloss: "Are you sure? Say yes and I will go ahead." },
      { speaker: "parent", lang: "hi", confirm: true, text: "हाँ, बुक करो।", gloss: "Yes, book it." },
      { speaker: "app", lang: "hi", screen: "ride-booked", text: "ऑटो बुक हो गया।", gloss: "Auto booked." },
      { speaker: "cohelper", lang: "hi", text: "ऑटो बुक हो गया है, 3 मिनट में आएगा। पैसे कैश में देने हैं। परिवार वाले भी इसे देख सकते हैं।", gloss: "The auto is booked and arrives in 3 minutes. Pay in cash. Your family can see it too." },
    ],
  },
  {
    id: "ride-ta",
    kind: "ride",
    title: "Ride (Tamil)",
    lang: "ta",
    steps: [
      { speaker: "parent", lang: "ta", screen: "home", target: "mic", text: "ஹனுமான் மந்திருக்குப் போகணும், ஒரு ஆட்டோ கூப்பிடு.", gloss: "I need to go to Hanuman Mandir. Call me an auto." },
      { speaker: "cohelper", lang: "ta", text: "ஹனுமான் மந்திருக்கு ஆட்டோ வேண்டும், சரியா?", gloss: "An auto to Hanuman Mandir, right?" },
      { speaker: "parent", lang: "ta", text: "ஆமா, சரிதான்.", gloss: "Yes, that is right." },
      { speaker: "app", lang: "ta", screen: "ride-list", target: "ride-auto", text: "Uber திறக்கப்பட்டது, ஆட்டோ தேர்ந்தெடுக்கப்பட்டது.", gloss: "Opened Uber and chose Auto." },
      { speaker: "app", lang: "ta", screen: "ride-cash", target: "ride-cash", text: "பணம் செலுத்தும் முறை: கேஷ்.", gloss: "Payment method: Cash." },
      { speaker: "cohelper", lang: "ta", screen: "ride-confirm", target: "ride-confirm", text: "ஹனுமான் மந்திருக்கு ஆட்டோ: ₹120, 3 நிமிடத்தில் வரும், கேஷாகக் கொடுக்க வேண்டும். புக் செய்யட்டுமா?", gloss: "Auto to Hanuman Mandir: ₹120, arrives in 3 minutes, pay in cash. Shall I book it?" },
      { speaker: "parent", lang: "ta", confirm: true, text: "ஆமா.", gloss: "Yes." },
      { speaker: "cohelper", lang: "ta", text: "நிச்சயமாகவா? ஆமாம் என்று சொன்னால் தொடர்கிறேன்.", gloss: "Are you sure? Say yes and I will go ahead." },
      { speaker: "parent", lang: "ta", confirm: true, text: "ஆமா, புக் பண்ணு.", gloss: "Yes, book it." },
      { speaker: "app", lang: "ta", screen: "ride-booked", text: "ஆட்டோ புக் செய்யப்பட்டது.", gloss: "Auto booked." },
      { speaker: "cohelper", lang: "ta", text: "ஆட்டோ புக் ஆகிவிட்டது, 3 நிமிடத்தில் வரும். கட்டணத்தை டிரைவரிடம் கேஷாகக் கொடுங்கள். குடும்பத்தினரும் இதைப் பார்க்கலாம்.", gloss: "The auto is booked and arrives in 3 minutes. Pay the driver in cash. Your family can see it too." },
    ],
  },
  {
    id: "ride-bn",
    kind: "ride",
    title: "Ride (Bengali)",
    lang: "bn",
    steps: [
      { speaker: "parent", lang: "bn", screen: "home", target: "mic", text: "হনুমান মন্দিরে যাব, একটা অটো ডেকে দাও।", gloss: "I need to go to Hanuman Mandir. Call me an auto." },
      { speaker: "cohelper", lang: "bn", text: "হনুমান মন্দিরে যাওয়ার জন্য অটো ডাকতে হবে, তাই তো?", gloss: "An auto to Hanuman Mandir, right?" },
      { speaker: "parent", lang: "bn", text: "হ্যাঁ, ঠিক আছে।", gloss: "Yes, that is right." },
      { speaker: "app", lang: "bn", screen: "ride-list", target: "ride-auto", text: "Uber খুলে অটো বেছে নেওয়া হলো।", gloss: "Opened Uber and chose Auto." },
      { speaker: "app", lang: "bn", screen: "ride-cash", target: "ride-cash", text: "পেমেন্ট: ক্যাশ।", gloss: "Payment: Cash." },
      { speaker: "cohelper", lang: "bn", screen: "ride-confirm", target: "ride-confirm", text: "হনুমান মন্দিরের অটো: ১২০ টাকা, ৩ মিনিটে আসবে, ভাড়া ক্যাশে দিতে হবে। বুক করে দেব?", gloss: "Auto to Hanuman Mandir: ₹120, arrives in 3 minutes, pay the fare in cash. Shall I book it?" },
      { speaker: "parent", lang: "bn", confirm: true, text: "হ্যাঁ।", gloss: "Yes." },
      { speaker: "cohelper", lang: "bn", text: "আপনি নিশ্চিত তো? হ্যাঁ বললে এগিয়ে যাব।", gloss: "Are you sure? Say yes and I will go ahead." },
      { speaker: "parent", lang: "bn", confirm: true, text: "হ্যাঁ, বুক করো।", gloss: "Yes, book it." },
      { speaker: "app", lang: "bn", screen: "ride-booked", text: "অটো বুক হয়ে গেছে।", gloss: "Auto booked." },
      { speaker: "cohelper", lang: "bn", text: "অটো বুক হয়ে গেছে, ৩ মিনিটে আসবে। ভাড়াটা ক্যাশে দেবেন। পরিবারের লোকেরাও এটা দেখতে পাবেন।", gloss: "The auto is booked and arrives in 3 minutes. Pay the fare in cash. Your family can see it too." },
    ],
  },
  {
    id: "ride-en",
    kind: "ride",
    title: "Ride (English)",
    lang: "en",
    steps: [
      { speaker: "parent", lang: "en", screen: "home", target: "mic", text: "I need to go to Hanuman Mandir. Please call an auto." },
      { speaker: "cohelper", lang: "en", text: "An auto to Hanuman Mandir, right?" },
      { speaker: "parent", lang: "en", text: "Yes, that is right." },
      { speaker: "app", lang: "en", screen: "ride-list", target: "ride-auto", text: "Opened Uber and chose Auto." },
      { speaker: "app", lang: "en", screen: "ride-cash", target: "ride-cash", text: "Payment method: Cash." },
      { speaker: "cohelper", lang: "en", screen: "ride-confirm", target: "ride-confirm", text: "Auto to Hanuman Mandir: ₹120, arrives in 3 minutes, pay in cash. Shall I book it?" },
      { speaker: "parent", lang: "en", confirm: true, text: "Yes." },
      { speaker: "cohelper", lang: "en", text: "Are you sure? Say yes and I will go ahead." },
      { speaker: "parent", lang: "en", confirm: true, text: "Yes, book it." },
      { speaker: "app", lang: "en", screen: "ride-booked", text: "Auto booked." },
      { speaker: "cohelper", lang: "en", text: "Your auto is booked and arrives in 3 minutes. Pay the driver in cash. Your family can see it too." },
    ],
  },
  {
    id: "grocery-bn",
    kind: "grocery",
    title: "Groceries (Bengali)",
    lang: "bn",
    steps: [
      { speaker: "parent", lang: "bn", screen: "home", target: "mic", text: "এক কেজি ক্যাপসিকাম আনিয়ে দাও।", gloss: "Get me a kilo of capsicum." },
      { speaker: "cohelper", lang: "bn", text: "এক কেজি ক্যাপসিকাম, ক্যাশ অন ডেলিভারিতে। ঠিক আছে?", gloss: "A kilo of capsicum, cash on delivery. Is that right?" },
      { speaker: "parent", lang: "bn", text: "হ্যাঁ, ঠিক আছে।", gloss: "Yes, that is right." },
      { speaker: "app", lang: "bn", screen: "grocery-search", target: "grocery-add", text: "Blinkit খুলে ক্যাপসিকাম কার্টে যোগ করা হলো।", gloss: "Opened Blinkit and added capsicum to the cart." },
      { speaker: "app", lang: "bn", screen: "grocery-cart", target: "grocery-cod", text: "পেমেন্ট: ক্যাশ অন ডেলিভারি।", gloss: "Payment: cash on delivery." },
      { speaker: "cohelper", lang: "bn", target: "grocery-place", text: "কার্টে আছে এক কেজি ক্যাপসিকাম, মোট ৪৫ টাকা, ক্যাশ অন ডেলিভারি। অর্ডার করে দেব?", gloss: "In the cart: a kilo of capsicum, ₹45 in all, cash on delivery. Shall I place the order?" },
      { speaker: "parent", lang: "bn", confirm: true, text: "হ্যাঁ।", gloss: "Yes." },
      { speaker: "cohelper", lang: "bn", text: "আপনি নিশ্চিত তো? হ্যাঁ বললে এগিয়ে যাব।", gloss: "Are you sure? Say yes and I will go ahead." },
      { speaker: "parent", lang: "bn", confirm: true, text: "হ্যাঁ, অর্ডার করো।", gloss: "Yes, place the order." },
      { speaker: "app", lang: "bn", screen: "grocery-placed", text: "অর্ডার হয়ে গেছে।", gloss: "Order placed." },
      { speaker: "cohelper", lang: "bn", text: "অর্ডার হয়ে গেছে, ১৫ মিনিটে আসবে। টাকাটা ডেলিভারির সময় দেবেন। পরিবারের লোকেরাও এটা দেখতে পাবেন।", gloss: "The order is placed and arrives in 15 minutes. Pay when it is delivered. Your family can see it too." },
    ],
  },
  {
    id: "reminder-hi",
    kind: "reminder",
    title: "Missed medicine",
    lang: "hi",
    steps: [
      { speaker: "cohelper", lang: "hi", screen: "reminder", target: "reminder-taken", text: "आशा जी, BP की दवाई लेने का समय हो गया है।", gloss: "Asha ji, it is time for your BP medicine." },
      { speaker: "app", lang: "hi", text: "10 मिनट हो गए, कोई जवाब नहीं।", gloss: "10 minutes, no answer." },
      { speaker: "cohelper", lang: "hi", screen: "reminder-repeat", target: "reminder-taken", text: "आशा जी, BP की दवाई अभी बाकी है। ले ली हो तो “ले ली” बोलिए।", gloss: "Asha ji, your BP medicine is still due. If you have taken it, say “le li”." },
      { speaker: "app", lang: "hi", text: "20 मिनट हो गए। परिवार को बता दिया है।", gloss: "20 minutes. The family has been told." },
      { speaker: "family", lang: "en", screen: "family-alert", text: `${site.name}: Asha. Missed medicine: BP ki dawai` },
    ],
  },
];

/** Labels drawn inside the phone mockups, per language. */
export const phoneLabels: Record<PhoneLang, PhoneLabels> = {
  hi: { yes: "हाँ", no: "नहीं", stop: "रुको", speak: "बोलिए", step: "चरण {n} / {total}" },
  bn: { yes: "হ্যাঁ", no: "না", stop: "থামো", speak: "বলুন", step: "ধাপ {n} / {total}" },
  ta: { yes: "ஆமாம்", no: "இல்லை", stop: "நிறுத்து", speak: "பேசுங்கள்", step: "படி {n} / {total}" },
  en: { yes: "Yes", no: "No", stop: "Stop", speak: "Speak", step: "Step {n} of {total}" },
};

export const families = {
  tag: "The family layer",
  heading: "Her independence,",
  accent: "his peace of mind.",
  intro:
    "The family joins with a 6-character code and sees a live log on phone or web. Push alerts come only for risks.",
  points: [
    { title: "Alerts only for what matters", body: "A missed medicine, a scam message, or a payment screen it refused to touch." },
    { title: "A daily summary", body: "Everything else arrives once a day, in one short note." },
    { title: "The same log your parent sees", body: "Every step in order, and it shows if anyone changed an entry." },
  ],
  phoneTime: "8:21",
  notification: { app: site.name, title: `${site.name}: Asha`, body: "Missed medicine: BP ki dawai", time: "now" },
  timelineHeading: "Today",
  phoneHeading: "Family activity",
  previewHeading: "Sample family activity",
  timeline: [
    { time: "8:20", text: "Missed medicine: BP ki dawai", risk: "high", note: "Alert sent to 2 family phones" },
    { time: "8:00", text: "Reminder: BP ki dawai", risk: "none" },
    { time: "7:31", text: "Ride booked: auto to Hanuman Mandir, ₹120, cash", risk: "low" },
    { time: "7:30", text: "Asha said yes twice", risk: "none" },
  ] as TimelineEvent[],
  verifiedLabel: "Log checked: no entry has been changed",
  dashboardCta: "Open the family dashboard demo",
  log: {
    heading: "Family dashboard, demo data",
    intactLabel: "The day's log",
    intactNote: "Medicines, a COD grocery order, a cash auto ride. Every entry is hash-chained to the one before it.",
    tamperedLabel: "Someone edits entry #2",
    tamperedNote: "The chain breaks at #2, and the badge flips to “Log changed at #2”.",
    tamperButton: "Edit entry #2",
    resetButton: "Put it back",
    intactAlt: "Family dashboard on a phone. A green badge says Log intact, all 13 entries checked.",
    tamperedAlt: "The same dashboard after an edit. A red badge says Log changed at #2.",
    chainLabel: "Hash chain of the first five log entries",
  },
};

export const safety = {
  tag: "The safety rules",
  heading: "Seven rules,",
  accent: "written in code.",
  intro: `The rules live outside the model, so no prompt can talk ${productName} past them.`,
  rules: [
    { title: "Two yeses", body: "Any ride, order, booking, message or call needs two “haan”." },
    { title: "Cash only", body: "Cash rides, Cash on Delivery groceries. Over the family's cap (₹1,500 default) is blocked." },
    { title: "No money screens", body: "A UPI PIN, OTP, CVV or card screen stops the step." },
    { title: "A fixed list of apps", body: "Ride, grocery, Maps, the 1930 and 14567 helplines. Never WhatsApp, UPI or banking." },
    { title: "A log nobody can quietly edit", body: "Every step is hash-chained. Change one entry and the dashboard says so." },
    { title: "Alerts only for risks", body: "Payment screen, over the cap, missed medicine, likely scam. Plus one daily digest." },
    { title: "“Ruko” stops it", body: "One word, or the stop button, ends any task." },
  ],
  questionsHeading: "Common questions",
  questions: [
    { question: `Which apps does ${site.name} use?`, answer: "It works inside supported apps such as Uber, Blinkit and Google Maps. It stays out of banking and UPI apps." },
    { question: "Can I set a spending limit?", answer: `Yes. The default is ₹1,500. If an order or ride goes above the limit, ${site.name} stops and alerts the family.` },
    { question: "Can my parent practise first?", answer: "Yes. Rehearsal mode is on by default. It stops before the final button, so a practice run never places an order or books a ride." },
    { question: "Who can see the activity log?", answer: "Your parent and family members who join using the code or link from your parent's phone can see the same activity log." },
  ],
};

export const comparisonSection = {
  tag: "Who it is for",
  heading: "Two people in every story.",
  accent: "One of them is far away.",
  audience: [
    {
      tone: "indigo",
      title: "The parent",
      tag: "60+, speaks her own language",
      body: "Uber, Blinkit and Maps are on her phone. English and tiny icons are not her thing, and one wrong tap feels like losing money.",
    },
    {
      tone: "terra",
      title: "The child",
      tag: "In another city, or abroad",
      body: "The family's tech support, over the phone. Can't see her screen, so worries about every payment.",
      stat: { value: "1.78 cr", label: "NRIs live abroad", source: refs.mea },
    },
    {
      tone: "leaf",
      title: "The next wave",
      tag: "40s and 50s, first-time users",
      body: "Shopkeepers, drivers, homemakers who only ever learned WhatsApp.",
      stat: { value: "24.7%", label: "of Indians 15+ are computer literate", source: refs.nss },
    },
  ],
  tableCaption: "What she can try today",
  tableColumns: ["What she can try today", "Speaks her language", "Finishes the task in the app", "Family sees it", "Hard stop on money screens"],
  // true = a real yes, false = no or only partly. Our row is drawn in turmeric.
  table: [
    { name: "“Hey Google”", cells: [[true, "Yes"], [false, "Opens the app, then she's alone"], [false, "No"], [false, "No"]] },
    { name: "ChatGPT, Gemini apps", cells: [[true, "Yes"], [false, "Explains, doesn't do it"], [false, "No"], [false, "Up to the model"]] },
    { name: "A paid helper", cells: [[true, "Yes"], [true, "Yes"], [false, "Only if you ask"], [false, "On trust"]] },
    { name: "Calling the child", cells: [[true, "Yes"], [false, "Slowly, when he's free"], [true, "Yes"], [false, "If he catches it"]] },
    { name: productName, cells: [[true, "11 languages"], [true, "Yes, in her own apps"], [true, "Every step, tamper-evident"], [true, "Yes, in code"]] },
  ] as { name: string; cells: [boolean, string][] }[],
  assistantsSummary: "What about Gemini, Siri and other AI assistants?",
  intro: "Some assistants can now use apps for you. Gemini, Siri and dots are built for a fluent English-speaking owner on a new phone.",
  checked: "Checked on 28 November 2026.",
  ourLine:
    `${productName} is built for a parent who speaks Hindi, Tamil, Bengali or another Indian language, on the phone they already have, with their child in the loop. It never touches their money.`,
  columns: { assistant: "Assistant", builtFor: "What it is built for today", source: "Source" },
};

export const comparison: Comparison[] = [
  {
    assistant: "Gemini screen automation",
    builtFor: "Tasks only in English, Japanese, Korean and Spanish, on 2026 flagship phones, and not on supervised accounts. No activity log is documented. On Pixel 10 and Galaxy S26 you can stop a task but not take over.",
    source: { title: "Google Help", url: "https://support.google.com/gemini/answer/16940971?hl=en" },
  },
  {
    assistant: "Siri AI",
    builtFor: "An English-only developer beta for iPhone 16 and later.",
    source: { title: "Apple Newsroom", url: "https://www.apple.com/ci/newsroom/2026/06/apple-introduces-siri-ai-a-profoundly-more-capable-and-personal-assistant/" },
  },
  {
    assistant: "ChatGPT",
    builtFor: "No official way to operate Android apps.",
    source: { title: "OpenAI Community", url: "https://community.openai.com/t/feature-request-chatgpt-as-full-device-voice-operator/1387054" },
  },
  {
    assistant: "OpenAI dots",
    builtFor: "Works on its own cloud computer, with web and business-app plugins. It states no Indian languages and shows its activity only to the account owner.",
    source: { title: "OpenAI", url: "https://openai.com/index/introducing-dots/" },
  },
  {
    assistant: "Perplexity Assistant",
    builtFor: "Talks in Hindi, then opens Uber with rides shown and leaves you to finish. It keeps no record for the family.",
    source: { title: "TechCrunch", url: "https://techcrunch.com/2025/01/23/perplexity-launches-an-assistant-for-android" },
  },
];

export const market = {
  tag: "Market and launch plan",
  heading: "Parents use it.",
  accent: "Their children bring it home.",
  reachHeading: "Who we can reach",
  reach: [
    { value: "149M", unit: "addressable", share: 100, note: "Indians aged 60+", source: refs.unfpa },
    { value: "~60M", unit: "reachable now", share: 40, note: "About 2 in 5 of them are online.", estimate: "Our estimate: 149M × 2/5" },
    { value: "1.78 cr", unit: "buyers", note: "The adult children are the buyers, including 1.78 crore NRIs abroad.", source: refs.mea },
    { value: "10,000", unit: "year-1 goal", note: `Families using ${productName} by the end of year one.`, estimate: "A goal, not a forecast" },
  ] as { value: string; unit: string; share?: number; note: string; source?: Source; estimate?: string }[],
  launchHeading: "How we launch",
  launch: [
    { title: "Pilot", when: "Dec to Jan", body: "30 families: ours and our classmates', in tier-2 and tier-3 towns. The children set up the phone over a video call." },
    { title: "Community", body: "Senior-citizen clubs, RWAs and NGOs such as HelpAge India, a listing next to ELDERLINE 14567, and child-to-child referrals." },
    { title: "Employers", body: "An eldercare benefit through employers, for the children working in metros." },
  ] as { title: string; when?: string; body: string }[],
  cards: [
    { tag: "Pricing (proposed)", title: "Free core", body: "Family plan for alerts and the dashboard at ₹99 to ₹199 a month." },
    { tag: "Path to Play Store", title: "Policy review", body: "Play review of the accessibility use. Sideloading only for the pilot." },
    { tag: "What we measure", title: "Three numbers", body: "Share of tasks done without calling family. Week-4 retention. Zero unapproved payments." },
  ],
};

export const roadmapSection = {
  heading: "What is built, and what comes next",
};

export const impact = {
  tag: "Impact",
  heading: "She stops waiting.",
  accent: "He stops being the helpline.",
  day: [
    { when: "Morning", body: "A 72 year old aunty in Indore has to go to the hospital. She says “Hospital jaana hai”, then “haan”. The auto is booked, cash. Her son sees it in the log." },
    { when: "Afternoon", body: `A 50 year old homemaker visiting Delhi has to change metro at Rajiv Chowk. ${productName} reads the route from Maps and walks her through it.` },
    { when: "Evening", body: "“Dawai li aapne?” If she misses it, her daughter gets one alert. Not ten." },
  ],
  scam: {
    value: "₹1,935 cr",
    label: "digital-arrest losses, 2024",
    body: `${productName} never types an OTP, never opens a banking app, and tells the family the moment something looks wrong. In Hyderabad alone, people over 60 lost ₹102 cr to cybercrime in 19 months.`,
    sources: [
      { note: "All ages", source: refs.mha },
      { note: "Hyderabad, Jan 2025 to Jul 2026", source: refs.telangana },
    ],
  },
};

export const roadmap: { stage: string; note?: string; items: string[] }[] = [
  { stage: "Now", note: "built", items: ["Cash ride, COD grocery, metro route", "Medicine reminders, scam check", "Family mode, web dashboard, tamper-evident log", "11 languages, rehearsal mode"] },
  { stage: "Next", items: ["Doctor appointments", "Train tickets", "A memory of her medicines and dates", "More Indian languages"] },
  { stage: "Later", items: ["WhatsApp as a channel", "Middle-aged first-time users", "Helpline partners: ELDERLINE 14567, cyber helpline 1930"] },
];

export const footer = {
  closingHeading: "Try a demo in your language.",
  quote: "“Our parents taught us how to hold a spoon.",
  quoteAccent: "Now it's our turn to hand them the whole world, just by speaking.”",
  navigation: "Footer",
};

export const pages = {
  home: { path: "/", title: "Voice help for older adults", description: site.description },
  project: { path: "/project/", title: "Project details", description: `Explore what ${site.name} does, the research behind it, and what's next.` },
  sources: { path: "/sources/", title: "Sources", description: `References for the research and comparisons on ${site.name}.` },
} as const;

export type SitePage = keyof typeof pages;

export function pageForPath(path: string): SitePage {
  const route = `${path.replace(/\/index\.html$/, "").replace(/\/+$/, "")}/`;
  if (route === pages.project.path) return "project";
  if (route === pages.sources.path) return "sources";
  return "home";
}

export const links: Links = {
  demoVideoUrl: import.meta.env?.VITE_DEMO_VIDEO_URL || "https://youtu.be/P8UlQSbObZ8",
  dashboardDemoUrl: import.meta.env?.VITE_DASHBOARD_DEMO_URL || null,
};

/** Every source cited on the page, for the footer list. */
export const sources: Source[] = [
  ...Object.values(refs),
  // The comparison was checked in November 2026; the Perplexity article is from January 2025.
  ...comparison.map((c) => ({ ...c.source, year: c.source.url.includes("techcrunch.com/2025/") ? 2025 : 2026 })),
];

/** The footnote number for a source, matching the deck's reference list. */
export const refNumber = (source: Source) => sources.findIndex((s) => s.url === source.url) + 1;

/** Everything above, for the content tests. */
export const allContent = {
  site,
  header,
  nav,
  hero,
  problem,
  stats,
  featuresSection,
  features,
  seeItWork,
  demoPlayer,
  appPreviews,
  flows,
  phoneLabels,
  families,
  safety,
  comparisonSection,
  comparison,
  roadmapSection,
  roadmap,
  market,
  impact,
  footer,
  pages,
  links,
  sources,
};
