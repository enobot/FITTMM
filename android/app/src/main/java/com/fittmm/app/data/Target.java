package com.fittmm.app.data;

import java.util.Objects;

/** What to aim for on one planned exercise. Any part can be left empty. */
public final class Target {
    public Integer sets;
    public Integer reps;
    /** Top of the rep range; empty means a single number of reps. */
    public Integer repsMax;
    public Integer restSeconds;
    public String progression;

    public Target() {}

    public Target(Integer sets, Integer reps, Integer repsMax, Integer restSeconds, String progression) {
        this.sets = sets;
        this.reps = reps;
        this.repsMax = repsMax;
        this.restSeconds = restSeconds;
        this.progression = progression;
    }

    public Target copy() {
        return new Target(sets, reps, repsMax, restSeconds, progression);
    }

    public boolean isEmpty() {
        return sets == null && reps == null && repsMax == null && restSeconds == null
                && (progression == null || progression.isEmpty());
    }

    /** "4 × 8–12 · rest 2 min", the same as the website. */
    public String summary() {
        String range = reps == null ? "" : String.valueOf(reps);
        if (reps != null && repsMax != null && !repsMax.equals(reps)) {
            range = reps + "–" + repsMax;
        }
        String work = "";
        if (sets != null && !range.isEmpty()) {
            work = sets + " × " + range;
        } else if (sets != null) {
            work = sets + " sets";
        } else if (!range.isEmpty()) {
            work = range + " reps";
        }
        if (restSeconds == null) {
            return work;
        }
        String rest = "rest " + (restSeconds >= 120 && restSeconds % 60 == 0
                ? restSeconds / 60 + " min" : restSeconds + " s");
        return work.isEmpty() ? rest : work + " · " + rest;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof Target)) {
            return false;
        }
        Target t = (Target) other;
        return Objects.equals(sets, t.sets) && Objects.equals(reps, t.reps) && Objects.equals(repsMax, t.repsMax)
                && Objects.equals(restSeconds, t.restSeconds) && Objects.equals(progression, t.progression);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sets, reps, repsMax, restSeconds, progression);
    }
}
