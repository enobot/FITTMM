package com.fittmm.app.logic;

import androidx.annotation.Nullable;

import com.fittmm.app.data.WeightEntry;

import java.util.ArrayList;
import java.util.List;

/** The Body card's numbers: recent weigh-ins and how far along the goal weight is (same as the website). */
public final class BodyTrend {
    private BodyTrend() {}

    public static class Goal {
        /** 0 to 1: how much of the way from the starting weight to the goal is done. */
        public final double share;
        /** Pounds still to go, either direction. */
        public final double leftLbs;

        Goal(double share, double leftLbs) {
            this.share = share;
            this.leftLbs = leftLbs;
        }

        public boolean reached() {
            return leftLbs < 0.05;
        }
    }

    /**
     * Progress toward the goal, measured from the oldest weigh-in on the card.
     * Moving the wrong way counts as no progress. Null without a goal or a weight.
     */
    @Nullable
    public static Goal goal(double currentLbs, @Nullable Double goalLbs, double startLbs) {
        if (goalLbs == null || goalLbs <= 0 || currentLbs <= 0) {
            return null;
        }
        double start = startLbs > 0 ? startLbs : currentLbs;
        double total = Math.abs(start - goalLbs);
        double done = Math.abs(start - currentLbs);
        double left = Math.abs(currentLbs - goalLbs);
        boolean towardGoal = Math.signum(goalLbs - start) == Math.signum(currentLbs - start) || done == 0;
        double share = total == 0 ? 1 : towardGoal ? Math.min(1, done / total) : 0;
        return new Goal(share, left);
    }

    /** The newest few weigh-ins, oldest first for drawing. The API sends them newest first. */
    public static List<WeightEntry> recent(List<WeightEntry> newestFirst, int count) {
        List<WeightEntry> list = new ArrayList<>();
        for (int i = Math.min(count, newestFirst.size()) - 1; i >= 0; i--) {
            list.add(newestFirst.get(i));
        }
        return list;
    }
}
