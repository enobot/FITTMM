import Foundation

/// Form pointers, with the same wording and rules as the server and Android app: the first movement
/// pattern that matches the name, then tips for the category and equipment, then general tips if
/// there are fewer than four. Six at most.
public enum FormTips {
    // Matched against the lowercased exercise name, most specific first
    private static let patterns: [(keywords: [String], tips: [String])] = [
        (["romanian", "stiff-legged", "stiff leg", "good morning"], [
            "Push your hips back with a soft knee bend; stop when you feel a strong hamstring stretch.",
            "Keep the weight close to your legs and your back flat the whole time."]),
        (["deadlift", "rack pull"], [
            "Brace your core and keep a neutral spine; your back shouldn't round as the weight leaves the floor.",
            "Push the floor away with your legs and keep the bar close, dragging it up your shins and thighs.",
            "Lock out by squeezing your glutes, not by leaning back."]),
        (["bulgarian", "split squat", "lunge", "step-up", "step up"], [
            "Keep your front knee tracking over your toes and your torso tall.",
            "Lower under control until your back knee nearly touches the floor, then drive through your front heel.",
            "Start lighter than you think; balance is the limiting factor at first."]),
        (["squat"], [
            "Brace your core before each rep and keep your chest up.",
            "Push your knees out in line with your toes and keep your whole foot on the floor.",
            "Go as deep as you can while your lower back stays neutral, then drive up through mid-foot."]),
        (["hip thrust", "glute bridge", "bridge"], [
            "Tuck your chin and keep your ribs down so the movement comes from your hips, not your lower back.",
            "Drive through your heels and pause for a second with your glutes squeezed at the top."]),
        (["bench press", "floor press", "chest press", "push-up", "pushup", "push up"], [
            "Set your shoulder blades back and down before the first rep and keep them there.",
            "Keep your elbows about 45 degrees from your body rather than flared straight out.",
            "Lower under control to your mid-chest; don't bounce the weight."]),
        (["fly", "flye", "crossover"], [
            "Keep a slight, fixed bend in your elbows; the movement is a hug, not a press.",
            "Only lower as far as your shoulders feel comfortable, and control the stretch."]),
        (["overhead press", "military press", "shoulder press", "arnold", "push press"], [
            "Squeeze your glutes and brace so your lower back doesn't arch.",
            "Press in a straight line and move your head back slightly to let the weight pass.",
            "Finish with the weight stacked over your mid-foot and your arms locked out."]),
        (["lateral raise", "front raise", "rear delt"], [
            "Use a light weight and lead with your elbows, stopping around shoulder height.",
            "Don't swing; if you need momentum, the weight is too heavy."]),
        (["pull-up", "pullup", "chin-up", "chinup", "pulldown"], [
            "Start each rep by pulling your shoulder blades down, then drive your elbows toward your ribs.",
            "Control the way down to a full stretch instead of dropping."]),
        (["row"], [
            "Keep your back flat and your torso still; pull with your elbows, not your hands.",
            "Squeeze your shoulder blades together at the top and lower slowly."]),
        (["curl"], [
            "Keep your elbows pinned at your sides and avoid swinging your torso.",
            "Lower the weight slowly; the way down builds strength too."]),
        (["extension", "pushdown", "skullcrusher", "kickback", "dip"], [
            "Keep your upper arms still so the work stays on the target muscle.",
            "Move through a full range of motion without locking out hard at the joint."]),
        (["calf raise"], [
            "Pause at the bottom stretch and at the top squeeze; avoid bouncing."]),
        (["plank", "crunch", "sit-up", "situp", "leg raise", "ab"], [
            "Keep your lower back from arching; brace like you're about to be poked in the stomach.",
            "Breathe steadily and stop the set when your form slips."])
    ]

    private static let categoryTips: [String: [String]] = [
        "stretching": [
            "Ease into the stretch and hold it; never bounce.",
            "You should feel tension, not pain. Back off if anything pinches."],
        "plyometrics": [
            "Land softly with bent knees, absorbing the impact through your hips.",
            "Rest fully between sets; jumps are about quality, not fatigue."],
        "cardio": ["Warm up at an easy pace for a few minutes before pushing the intensity."],
        "olympic weightlifting": [
            "Learn the movement with a light bar or PVC pipe first; these lifts are technical.",
            "Consider a coach to check your technique before adding heavy weight."]
    ]

    private static let equipmentTips = [
        "barbell": "Use collars on the bar, and set safety pins or spotter arms for heavy sets.",
        "machine": "Adjust the seat and pads so the machine's pivot lines up with your joint.",
        "cable": "Stand where the cable stays under tension for the whole rep.",
        "kettlebells": "Keep a firm grip and a neutral wrist; let your hips do the work on swings."
    ]

    private static let general = [
        "Warm up with a lighter set before your working sets.",
        "Pick a weight you can move with good form for every rep; stop a set when form breaks down."
    ]

    /// Matches at a word start so "row" doesn't hit "throw"; "ab" must be a whole word.
    static func mentions(_ name: String, _ keyword: String) -> Bool {
        let tail = keyword == "ab" ? "\\b" : ""
        let pattern = "\\b" + NSRegularExpression.escapedPattern(for: keyword) + tail
        return name.range(of: pattern, options: .regularExpression) != nil
    }

    public static func forExercise(_ exerciseName: String, category: String?, equipment: String?) -> [String] {
        let name = exerciseName.lowercased()
        var tips = patterns.first { $0.keywords.contains { mentions(name, $0) } }?.tips ?? []
        tips += categoryTips[(category ?? "").lowercased()] ?? []
        if let tip = equipmentTips[(equipment ?? "").lowercased()] {
            tips.append(tip)
        }
        if tips.count < 4 {
            tips += general
        }
        return Array(tips.prefix(6))
    }
}
