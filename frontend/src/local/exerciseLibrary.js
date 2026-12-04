/**
 * The exercise library for standalone builds: the same 876 exercises the API
 * seeds (free-exercise-db, public domain), loaded from public/data, plus the
 * form pointers from backend/core/exercise_library.py.
 */
import { publicPath } from "../config/mode";

// Photos from free-exercise-db, pinned to a commit (same as the API's default)
export const EXERCISE_IMAGE_BASE_URL =
  "https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@f00c92c7dcf1216a928a52c3706c7ce8e2f71ed5/exercises/";

let libraryPromise = null;

/** Library rows with stable ids (1-based position in the data file). */
export function loadLibrary() {
  if (!libraryPromise) {
    libraryPromise = fetch(publicPath("data/exercise-library.json"))
      .then((res) => {
        if (!res.ok) throw new Error("Could not load the exercise library.");
        return res.json();
      })
      .then((data) => (data.exercises || []).map((e, i) => ({ ...e, id: i + 1, userid: null })));
    libraryPromise.catch(() => {
      libraryPromise = null;
    });
  }
  return libraryPromise;
}

export function imageUrl(path) {
  if (!path) return "";
  if (/^(https?:)?\/\//.test(path) || path.startsWith("/")) return path;
  return EXERCISE_IMAGE_BASE_URL + path;
}

export function exerciseImages(ex) {
  let urls = (ex.images || []).filter(Boolean).map(imageUrl);
  if (!urls.length && ex.image) urls = [imageUrl(ex.image)];
  return urls;
}

/** Same shape as the API's ExerciseReturn. */
export function exerciseOut(ex) {
  const images = exerciseImages(ex);
  return {
    id: ex.id,
    name: ex.name,
    description: ex.description || "",
    image: images[0] || "",
    body_part: ex.body_part ?? null,
    userid: ex.userid ?? null,
    slug: ex.slug ?? null,
    category: ex.category ?? null,
    equipment: ex.equipment ?? null,
    level: ex.level ?? null,
    primary_muscles: ex.primary_muscles || [],
    images,
  };
}

export function tutorialQuery(name) {
  return `how to do ${name} proper form`;
}

export function normalizeQuery(q) {
  return String(q || "").trim().toLowerCase().replace(/\s+/g, " ").slice(0, 200);
}

export function youtubeSearchUrl(q) {
  return `https://www.youtube.com/results?search_query=${encodeURIComponent(q).replace(/%20/g, "+")}`;
}

// Everyday names the plan builder's quick picks use, mapped to library entries
export const EVERYDAY_NAMES = {
  squats: "Barbell Squat",
  deadlifts: "Barbell Deadlift",
  "hip thrusts": "Barbell Hip Thrust",
  "front squat": "Front Barbell Squat",
  "glute bridges": "Barbell Glute Bridge",
  "split squats": "Split Squat with Dumbbells",
  bulgarians: "Split Squat with Dumbbells",
};

// ---------- Form pointers (matched against the lowercased name, most specific first) ----------
const PATTERN_TIPS = [
  [["romanian", "stiff-legged", "stiff leg", "good morning"], [
    "Push your hips back with a soft knee bend; stop when you feel a strong hamstring stretch.",
    "Keep the weight close to your legs and your back flat the whole time.",
  ]],
  [["deadlift", "rack pull"], [
    "Brace your core and keep a neutral spine; your back shouldn't round as the weight leaves the floor.",
    "Push the floor away with your legs and keep the bar close, dragging it up your shins and thighs.",
    "Lock out by squeezing your glutes, not by leaning back.",
  ]],
  [["bulgarian", "split squat", "lunge", "step-up", "step up"], [
    "Keep your front knee tracking over your toes and your torso tall.",
    "Lower under control until your back knee nearly touches the floor, then drive through your front heel.",
    "Start lighter than you think; balance is the limiting factor at first.",
  ]],
  [["squat"], [
    "Brace your core before each rep and keep your chest up.",
    "Push your knees out in line with your toes and keep your whole foot on the floor.",
    "Go as deep as you can while your lower back stays neutral, then drive up through mid-foot.",
  ]],
  [["hip thrust", "glute bridge", "bridge"], [
    "Tuck your chin and keep your ribs down so the movement comes from your hips, not your lower back.",
    "Drive through your heels and pause for a second with your glutes squeezed at the top.",
  ]],
  [["bench press", "floor press", "chest press", "push-up", "pushup", "push up"], [
    "Set your shoulder blades back and down before the first rep and keep them there.",
    "Keep your elbows about 45 degrees from your body rather than flared straight out.",
    "Lower under control to your mid-chest; don't bounce the weight.",
  ]],
  [["fly", "flye", "crossover"], [
    "Keep a slight, fixed bend in your elbows; the movement is a hug, not a press.",
    "Only lower as far as your shoulders feel comfortable, and control the stretch.",
  ]],
  [["overhead press", "military press", "shoulder press", "arnold", "push press"], [
    "Squeeze your glutes and brace so your lower back doesn't arch.",
    "Press in a straight line and move your head back slightly to let the weight pass.",
    "Finish with the weight stacked over your mid-foot and your arms locked out.",
  ]],
  [["lateral raise", "front raise", "rear delt"], [
    "Use a light weight and lead with your elbows, stopping around shoulder height.",
    "Don't swing; if you need momentum, the weight is too heavy.",
  ]],
  [["pull-up", "pullup", "chin-up", "chinup", "pulldown"], [
    "Start each rep by pulling your shoulder blades down, then drive your elbows toward your ribs.",
    "Control the way down to a full stretch instead of dropping.",
  ]],
  [["row"], [
    "Keep your back flat and your torso still; pull with your elbows, not your hands.",
    "Squeeze your shoulder blades together at the top and lower slowly.",
  ]],
  [["curl"], [
    "Keep your elbows pinned at your sides and avoid swinging your torso.",
    "Lower the weight slowly; the way down builds strength too.",
  ]],
  [["extension", "pushdown", "skullcrusher", "kickback", "dip"], [
    "Keep your upper arms still so the work stays on the target muscle.",
    "Move through a full range of motion without locking out hard at the joint.",
  ]],
  [["calf raise"], ["Pause at the bottom stretch and at the top squeeze; avoid bouncing."]],
  [["plank", "crunch", "sit-up", "situp", "leg raise", "ab"], [
    "Keep your lower back from arching; brace like you're about to be poked in the stomach.",
    "Breathe steadily and stop the set when your form slips.",
  ]],
];

const CATEGORY_TIPS = {
  stretching: [
    "Ease into the stretch and hold it; never bounce.",
    "You should feel tension, not pain. Back off if anything pinches.",
  ],
  plyometrics: [
    "Land softly with bent knees, absorbing the impact through your hips.",
    "Rest fully between sets; jumps are about quality, not fatigue.",
  ],
  cardio: ["Warm up at an easy pace for a few minutes before pushing the intensity."],
  "olympic weightlifting": [
    "Learn the movement with a light bar or PVC pipe first; these lifts are technical.",
    "Consider a coach to check your technique before adding heavy weight.",
  ],
};

const GENERAL_TIPS = [
  "Warm up with a lighter set before your working sets.",
  "Pick a weight you can move with good form for every rep; stop a set when form breaks down.",
];

const EQUIPMENT_TIPS = {
  barbell: "Use collars on the bar, and set safety pins or spotter arms for heavy sets.",
  machine: "Adjust the seat and pads so the machine's pivot lines up with your joint.",
  cable: "Stand where the cable stays under tension for the whole rep.",
  kettlebells: "Keep a firm grip and a neutral wrist; let your hips do the work on swings.",
};

const escapeRegex = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");

// Python's \b counts letters, digits and underscore as word characters, as JS does
function mentions(name, keyword) {
  const tail = keyword === "ab" ? "\\b" : "";
  return new RegExp(`\\b${escapeRegex(keyword)}${tail}`).test(name);
}

export function formTips(ex) {
  const name = String(ex.name || "").toLowerCase();
  const tips = [];
  for (const [keywords, patternTips] of PATTERN_TIPS) {
    if (keywords.some((k) => mentions(name, k))) {
      tips.push(...patternTips);
      break;
    }
  }
  tips.push(...(CATEGORY_TIPS[String(ex.category || "").toLowerCase()] || []));
  const equipmentTip = EQUIPMENT_TIPS[String(ex.equipment || "").toLowerCase()];
  if (equipmentTip) tips.push(equipmentTip);
  if (tips.length < 4) tips.push(...GENERAL_TIPS);
  return tips.slice(0, 6);
}
