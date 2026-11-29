// Every piece of copy on the page, every number and its source, in one file.
// The product name is a placeholder. Change productName to update the page.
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
  TargetId,
  TimelineEvent,
} from "./types";

const productName = "Co-helper";

export const site: Site = {
  name: productName,
  tagline: "Bolo, ho jayega.",
  taglineMeaning: "Just say it. It gets done.",
  subhead:
    `Your parent speaks in their own language. ${productName} does the task in the apps already on their phone, asks twice before anything final, and keeps the family in the loop.`,
  taglineScript: { text: "बोलो, हो जाएगा।", lang: "hi" },
  description:
    `${productName} is a voice-first Android helper for older parents in India. They speak in their own language, and it books rides and groceries in their own apps, asking twice before anything final.`,
};

export const nav: NavLink[] = [
  { label: "How it works", href: "#how-it-works" },
  { label: "See it work", href: "#see-it-work" },
  { label: "For families", href: "#families" },
  { label: "Safety", href: "#safety" },
];

export const header = { skip: "Skip to content", navigation: "Sections" };

export const hero = {
  primaryCta: "See how it works",
  primaryHref: "#how-it-works",
  demoCta: "Watch the 2-minute demo",
  phoneCaption: `Asha asks for an auto in Hindi. ${site.name} books it with Cash after two yeses.`,
};

export const problem = {
  heading: "Your parents have the phone. The apps were not built for them.",
  intro:
    "Many older Indians now have a smartphone, but booking a ride or ordering groceries means small buttons, English screens and the fear of a wrong tap. Their children often live in another city.",
};

export const stats: Stat[] = [
  {
    value: "149 million",
    label: "Indians were 60 or older in 2022, a number projected to reach 347 million by 2050.",
    source: {
      title: "India Ageing Report 2023",
      url: "https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf",
      year: 2023,
    },
  },
  {
    value: "66%",
    label: "of older Indians find digital tools too confusing, and 51% avoid them for fear of making a mistake.",
    source: {
      title: "HelpAge India survey, reported by Outlook Money",
      url: "https://www.outlookmoney.com/news/digital-divide-among-elderly-66-find-digital-tools-too-confusing",
      year: 2025,
    },
  },
  {
    value: "₹4,005 crore",
    label: "lost by senior citizens to cyber fraud in 2025, across 1,03,488 complaints.",
    source: {
      title: "Asianet Newsable",
      url: "https://newsable.asianetnews.com/india/senior-citizens-women-lost-rs-7-769-crore-to-cyber-fraud-in-2025-articleshow-u9oad8w",
      year: 2025,
    },
  },
  {
    value: "₹25,000 to ₹30,000",
    label: "a month for a full-time helper at home, for the families who can find one.",
    source: {
      title: "Samarth, cost of in-home care in India",
      url: "https://care.samarth.community/blog/long-distance-care-giving/24x7-in-home-care-cost-india/",
      year: 2026,
    },
  },
];

export const howItWorks = {
  heading: "How it works",
  steps: [
    {
      title: "Speak in your own language",
      body: "Press the one big button and say what you need. No menus and no typing.",
      example: { text: "हनुमान मंदिर जाना है, एक ऑटो बुला दो।", lang: "hi", gloss: "I need to go to Hanuman Mandir. Call me an auto." },
    },
    {
      title: "Hear it back, then say “haan” twice",
      body: `${site.name} reads the request back in your language. Before anything final, it asks twice and waits for your yes.`,
      example: { text: "पक्का? हाँ बोलिए तो मैं आगे बढ़ूँ।", lang: "hi", gloss: "Are you sure? Say yes and I will go ahead." },
    },
    {
      title: "Watch it happen. Your family hears too.",
      body: "It does the task in your own apps while a banner shows each step. Then it tells your family.",
      example: { text: "Ride booked: auto to Hanuman Mandir, ₹120, cash", lang: "en", gloss: "" },
    },
  ],
};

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
  heading: "See it work",
  intro: "Follow a ride booking, a grocery order, or a missed reminder from the first request to the result.",
  note: "Illustrated walkthroughs with example prices and times.",
  tabs: [
    { kind: "ride", label: "Ride (Hindi)" },
    { kind: "grocery", label: "Groceries (Bengali)" },
    { kind: "reminder", label: "Missed medicine" },
  ] as const,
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
  pause: "Pause",
  replay: "Play again",
  previous: "Previous step",
  next: "Next step",
  transcript: "Read the full conversation",
  step: "Step {n} of {total}",
  consent: "Confirmed {n} of 2 times",
  time: "7:30",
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
  heading: "For families",
  intro:
    "Install the same app on your own phone and choose family mode. You hear at once about what matters, and you can read the rest whenever you like.",
  points: [
    { title: "Alerts only for what matters", body: "A missed medicine, a scam message, or a payment screen it refused to touch." },
    { title: "A daily summary", body: "Everything else arrives once a day, in one short note." },
    { title: "The same log your parent sees", body: "Every step in order, and it shows if anyone changed an entry." },
  ],
  phoneTime: "8:21",
  notification: { app: site.name, title: `${site.name}: Asha`, body: "Missed medicine: BP ki dawai", time: "now" },
  timelineHeading: "Today",
  phoneHeading: "Family activity",
  timeline: [
    { time: "8:20", text: "Missed medicine: BP ki dawai", risk: "high", note: "Alert sent to 2 family phones" },
    { time: "8:00", text: "Reminder: BP ki dawai", risk: "none" },
    { time: "7:31", text: "Ride booked: auto to Hanuman Mandir, ₹120, cash", risk: "low" },
    { time: "7:30", text: "Asha said yes twice", risk: "none" },
  ] as TimelineEvent[],
  verifiedLabel: "Log checked: no entry has been changed",
  dashboardCta: "Open the family dashboard demo",
};

export const safety = {
  heading: "The rules live in code, not in the AI",
  intro: "The model understands the request and reads the screen. Fixed rules decide what it is allowed to do.",
  rules: [
    { title: "Only apps on the list", body: "It works only inside a short list of apps and sites, such as Uber, Blinkit and Google Maps. It never opens WhatsApp, banking or UPI apps." },
    { title: "No payment screens", body: "It only chooses Cash or Cash on Delivery. A screen that asks for a UPI PIN, an OTP, a CVV or a card number stops the task at once." },
    { title: "A spending cap", body: "It refuses anything over ₹1,500 and tells the family. The family can change the limit." },
    { title: "Two yeses before anything final", body: "Booking, ordering, submitting a form or placing a call needs two spoken or tapped yeses." },
    { title: "Rehearsal mode", body: "On by default. It stops one tap before any final button, so a practice run never books a real ride." },
    { title: "One word stops it", body: "Say “ruko” or press the stop button and the task ends straight away." },
  ],
  privacyHeading: "Privacy",
  privacy: [
    "Your parent sees the same log the family sees.",
    "Family members join with the code or link shown on your parent's phone at setup.",
  ],
};

export const comparisonSection = {
  heading: "Built for a different person",
  intro: "Some assistants can now use apps for you. Gemini, Siri and dots are built for a fluent English-speaking owner on a new phone.",
  checked: "Checked on 28 November 2026.",
  ourLine:
    `${site.name} is built for a parent who speaks Hindi, Tamil, Bengali or another Indian language, on the phone they already have, with their child in the loop. It never touches their money.`,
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

export const builtWith = {
  heading: "Built with",
  items: [
    { name: "Wispr Flow", role: `We planned and built ${site.name} by voice with Flow, and the parent's text box accepts Flow dictation.` },
    { name: "Claude Sonnet 5.5", role: "Understands each request and plans the steps. The safety rules sit outside the model." },
    { name: "ElevenLabs", role: "Speech to text that detects the language, and the voice that answers in it." },
    { name: "Supabase", role: "Server functions that hold every key, and the family log." },
    { name: "Firebase Cloud Messaging", role: "Push alerts to family phones." },
  ],
  hackathon: "Made for India Runs on Voice, the Wispr Flow hackathon.",
};

export const roadmapSection = {
  heading: "What comes next",
};

export const roadmap: string[] = [
  "A WhatsApp front end, so a parent can send a voice note instead of opening an app.",
  "Routines the family sets up, and Android AppFunctions, designed to fit Play Store rules.",
  "More Indian languages as speech models add them.",
  "Doctor appointments.",
  "Step-by-step help with the pension life certificate.",
];

export const footer = {
  team: `Made by the ${site.name} team. Names to be added.`,
  contactLabel: "Contact",
  contact: "team@example.com",
  prototypeNote: `${site.name} is a hackathon prototype. It runs on the team's own test phones and is not on the Play Store.`,
  sourcesHeading: "Sources",
};

export const links: Links = {
  demoVideoUrl: null,
  dashboardDemoUrl: null,
};

/** Every source cited on the page, for the footer list. */
export const sources: Source[] = [
  ...stats.map((s) => s.source),
  // The comparison was checked in November 2026; the Perplexity article is from January 2025.
  ...comparison.map((c) => ({ ...c.source, year: c.source.url.includes("techcrunch.com/2025/") ? 2025 : 2026 })),
];

/** Everything above, for the content tests. */
export const allContent = {
  site,
  header,
  nav,
  hero,
  problem,
  stats,
  howItWorks,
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
  builtWith,
  roadmapSection,
  roadmap,
  footer,
  links,
  sources,
};
