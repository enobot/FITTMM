package com.fittmm.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * FITTMM Android – form pointers (FormTips, a port of the server's form_tips)
 * TC-F01  Each movement gets its own pointers (server TC26)
 * TC-F02  Keywords match at a word start; "ab" only as a whole word
 * TC-F03  Category and equipment tips are added, general ones fill in, six at most
 */
public class FormTipsTest {
    private static boolean anyContains(List<String> tips, String text) {
        for (String tip : tips) {
            if (tip.contains(text)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void movementsGetTheirOwnPointers() {
        assertTrue(anyContains(FormTips.forExercise("Romanian Deadlift", "strength", "barbell"), "hamstring stretch"));
        assertTrue(anyContains(FormTips.forExercise("Barbell Deadlift", "strength", "barbell"), "Lock out"));
        assertFalse(anyContains(FormTips.forExercise("Medicine Ball Throw", "plyometrics", "medicine ball"),
                "elbows, not your hands"));
        assertTrue(anyContains(FormTips.forExercise("Box Jump", "plyometrics", "other"), "Land softly"));
        int unusual = FormTips.forExercise("Something Unusual", "strength", null).size();
        assertTrue(unusual >= 1 && unusual <= 6);
    }

    @Test
    public void keywordsMatchAtAWordStart() {
        assertTrue(FormTips.mentions("bent over barbell row", "row"));
        assertFalse(FormTips.mentions("medicine ball throw", "row"));
        assertTrue(FormTips.mentions("ab roller", "ab"));
        assertFalse(FormTips.mentions("abdominal crunch", "ab"));
        assertTrue(FormTips.mentions("cable crossover", "crossover"));
        assertTrue(FormTips.mentions("stiff-legged barbell deadlift", "stiff-legged"));
    }

    @Test
    public void categoryEquipmentAndGeneralTips() {
        List<String> squat = FormTips.forExercise("Barbell Squat", "strength", "barbell");
        assertEquals(4, squat.size());   // three squat pointers and the barbell one
        assertTrue(squat.get(3).startsWith("Use collars"));

        List<String> plain = FormTips.forExercise("Something Unusual", null, null);
        assertEquals(2, plain.size());
        assertTrue(plain.get(0).startsWith("Warm up with a lighter set"));

        List<String> clean = FormTips.forExercise("Clean Deadlift", "olympic weightlifting", "barbell");
        assertEquals(6, clean.size());   // 3 deadlift + 2 olympic + 1 barbell
    }
}
