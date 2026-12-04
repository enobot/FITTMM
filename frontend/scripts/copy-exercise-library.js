// Copies the exercise library the API seeds (backend/data/exercise_library.json)
// into public/data so standalone builds can serve it as a static file.
// Runs before `npm start` and `npm run build`.
const fs = require("fs");
const path = require("path");

const source = path.join(__dirname, "..", "..", "backend", "data", "exercise_library.json");
const target = path.join(__dirname, "..", "public", "data", "exercise-library.json");

if (!fs.existsSync(source)) {
  console.error(`Exercise library not found at ${source}`);
  process.exit(1);
}

const library = JSON.parse(fs.readFileSync(source, "utf8"));
if (!Array.isArray(library.exercises) || library.exercises.length === 0) {
  console.error("Exercise library has no exercises");
  process.exit(1);
}

fs.mkdirSync(path.dirname(target), { recursive: true });
// Minified: about a third smaller than the pretty-printed source
fs.writeFileSync(target, JSON.stringify(library));
console.log(`Copied ${library.exercises.length} exercises to public/data/exercise-library.json`);
