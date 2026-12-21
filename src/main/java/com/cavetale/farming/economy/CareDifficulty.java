package com.cavetale.farming.economy;

/**
 * Daily care a crop needs: the least hours a day of presence that
 * reach a first harvest. Harder crops earn a little more per day to
 * make up for the risk of losing the seed.
 */
public enum CareDifficulty {
    EASY(1.0, 0.5),
    MEDIUM(1.25, 1.5),
    HARD(1.5, Double.MAX_VALUE);

    public final double profitFactor;
    public final double maxHours;

    CareDifficulty(final double profitFactor, final double maxHours) {
        this.profitFactor = profitFactor;
        this.maxHours = maxHours;
    }

    public static CareDifficulty of(final double hours) {
        for (CareDifficulty it : values()) {
            if (hours <= it.maxHours) return it;
        }
        return HARD;
    }
}
