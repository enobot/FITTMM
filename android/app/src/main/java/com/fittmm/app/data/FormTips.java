package com.fittmm.app.data;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Form pointers shown on an exercise's page. Same wording and rules as the
 * server's form_tips (backend/core/exercise_library.py): the first movement
 * pattern that matches the name, then tips for the category and equipment,
 * then general tips if there are fewer than four. Six at most.
 */
public final class FormTips {
    private FormTips() {}

    private static final class PatternTips {
        final String[] keywords;
        final List<String> tips;

        PatternTips(String[] keywords, String... tips) {
            this.keywords = keywords;
            this.tips = Arrays.asList(tips);
        }
    }

    private static String[] words(String... keywords) {
        return keywords;
    }

    // Matched against the lowercased exercise name, most specific first
    private static final List<PatternTips> PATTERN_TIPS = Arrays.asList(
            new PatternTips(words("romanian", "stiff-legged", "stiff leg", "good morning"),
                    "Push your hips back with a soft knee bend; stop when you feel a strong hamstring stretch.",
                    "Keep the weight close to your legs and your back flat the whole time."),
            new PatternTips(words("deadlift", "rack pull"),
                    "Brace your core and keep a neutral spine; your back shouldn't round as the weight leaves the floor.",
                    "Push the floor away with your legs and keep the bar close, dragging it up your shins and thighs.",
                    "Lock out by squeezing your glutes, not by leaning back."),
            new PatternTips(words("bulgarian", "split squat", "lunge", "step-up", "step up"),
                    "Keep your front knee tracking over your toes and your torso tall.",
                    "Lower under control until your back knee nearly touches the floor, then drive through your front heel.",
                    "Start lighter than you think; balance is the limiting factor at first."),
            new PatternTips(words("squat"),
                    "Brace your core before each rep and keep your chest up.",
                    "Push your knees out in line with your toes and keep your whole foot on the floor.",
                    "Go as deep as you can while your lower back stays neutral, then drive up through mid-foot."),
            new PatternTips(words("hip thrust", "glute bridge", "bridge"),
                    "Tuck your chin and keep your ribs down so the movement comes from your hips, not your lower back.",
                    "Drive through your heels and pause for a second with your glutes squeezed at the top."),
            new PatternTips(words("bench press", "floor press", "chest press", "push-up", "pushup", "push up"),
                    "Set your shoulder blades back and down before the first rep and keep them there.",
                    "Keep your elbows about 45 degrees from your body rather than flared straight out.",
                    "Lower under control to your mid-chest; don't bounce the weight."),
            new PatternTips(words("fly", "flye", "crossover"),
                    "Keep a slight, fixed bend in your elbows; the movement is a hug, not a press.",
                    "Only lower as far as your shoulders feel comfortable, and control the stretch."),
            new PatternTips(words("overhead press", "military press", "shoulder press", "arnold", "push press"),
                    "Squeeze your glutes and brace so your lower back doesn't arch.",
                    "Press in a straight line and move your head back slightly to let the weight pass.",
                    "Finish with the weight stacked over your mid-foot and your arms locked out."),
            new PatternTips(words("lateral raise", "front raise", "rear delt"),
                    "Use a light weight and lead with your elbows, stopping around shoulder height.",
                    "Don't swing; if you need momentum, the weight is too heavy."),
            new PatternTips(words("pull-up", "pullup", "chin-up", "chinup", "pulldown"),
                    "Start each rep by pulling your shoulder blades down, then drive your elbows toward your ribs.",
                    "Control the way down to a full stretch instead of dropping."),
            new PatternTips(words("row"),
                    "Keep your back flat and your torso still; pull with your elbows, not your hands.",
                    "Squeeze your shoulder blades together at the top and lower slowly."),
            new PatternTips(words("curl"),
                    "Keep your elbows pinned at your sides and avoid swinging your torso.",
                    "Lower the weight slowly; the way down builds strength too."),
            new PatternTips(words("extension", "pushdown", "skullcrusher", "kickback", "dip"),
                    "Keep your upper arms still so the work stays on the target muscle.",
                    "Move through a full range of motion without locking out hard at the joint."),
            new PatternTips(words("calf raise"),
                    "Pause at the bottom stretch and at the top squeeze; avoid bouncing."),
            new PatternTips(words("plank", "crunch", "sit-up", "situp", "leg raise", "ab"),
                    "Keep your lower back from arching; brace like you're about to be poked in the stomach.",
                    "Breathe steadily and stop the set when your form slips.")
    );

    private static final Map<String, List<String>> CATEGORY_TIPS = new HashMap<>();
    private static final Map<String, String> EQUIPMENT_TIPS = new HashMap<>();

    static {
        CATEGORY_TIPS.put("stretching", Arrays.asList(
                "Ease into the stretch and hold it; never bounce.",
                "You should feel tension, not pain. Back off if anything pinches."));
        CATEGORY_TIPS.put("plyometrics", Arrays.asList(
                "Land softly with bent knees, absorbing the impact through your hips.",
                "Rest fully between sets; jumps are about quality, not fatigue."));
        CATEGORY_TIPS.put("cardio", Arrays.asList(
                "Warm up at an easy pace for a few minutes before pushing the intensity."));
        CATEGORY_TIPS.put("olympic weightlifting", Arrays.asList(
                "Learn the movement with a light bar or PVC pipe first; these lifts are technical.",
                "Consider a coach to check your technique before adding heavy weight."));

        EQUIPMENT_TIPS.put("barbell", "Use collars on the bar, and set safety pins or spotter arms for heavy sets.");
        EQUIPMENT_TIPS.put("machine", "Adjust the seat and pads so the machine's pivot lines up with your joint.");
        EQUIPMENT_TIPS.put("cable", "Stand where the cable stays under tension for the whole rep.");
        EQUIPMENT_TIPS.put("kettlebells", "Keep a firm grip and a neutral wrist; let your hips do the work on swings.");
    }

    private static final List<String> GENERAL_TIPS = Arrays.asList(
            "Warm up with a lighter set before your working sets.",
            "Pick a weight you can move with good form for every rep; stop a set when form breaks down.");

    /** Matches at a word start so "row" doesn't hit "throw"; "ab" must be a whole word. */
    static boolean mentions(String name, String keyword) {
        String tail = "ab".equals(keyword) ? "\\b" : "";
        return Pattern.compile("\\b" + Pattern.quote(keyword) + tail).matcher(name).find();
    }

    public static List<String> forExercise(String exerciseName, @Nullable String category, @Nullable String equipment) {
        String name = exerciseName == null ? "" : exerciseName.toLowerCase(Locale.US);
        List<String> tips = new ArrayList<>();
        for (PatternTips pattern : PATTERN_TIPS) {
            boolean matched = false;
            for (String keyword : pattern.keywords) {
                if (mentions(name, keyword)) {
                    matched = true;
                    break;
                }
            }
            if (matched) {
                tips.addAll(pattern.tips);
                break;
            }
        }
        List<String> categoryTips = CATEGORY_TIPS.get(category == null ? "" : category.toLowerCase(Locale.US));
        if (categoryTips != null) {
            tips.addAll(categoryTips);
        }
        String equipmentTip = EQUIPMENT_TIPS.get(equipment == null ? "" : equipment.toLowerCase(Locale.US));
        if (equipmentTip != null) {
            tips.add(equipmentTip);
        }
        if (tips.size() < 4) {
            tips.addAll(GENERAL_TIPS);
        }
        return tips.size() > 6 ? new ArrayList<>(tips.subList(0, 6)) : tips;
    }
}
