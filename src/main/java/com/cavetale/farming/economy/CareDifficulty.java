package com.cavetale.farming.economy;

/**
 * How reliably a crop must be tended: the least days a week of visits
 * which reach a first harvest. A visit lasts two hours. Demanding crops
 * earn more per day to make up for the risk of losing the seed.
 */
public enum CareDifficulty {
    EASY(1.0, 4),
    MODERATE(1.0, 5),
    DEMANDING(1.25, 7),
    /** Even a visit every day is too short. */
    VERY_DEMANDING(1.5, Integer.MAX_VALUE);

    public final double profitFactor;
    public final int maxDaysPerWeek;

    CareDifficulty(final double profitFactor, final int maxDaysPerWeek) {
        this.profitFactor = profitFactor;
        this.maxDaysPerWeek = maxDaysPerWeek;
    }

    /** @param daysPerWeek The least days a week, or more than 7 if daily visits are not enough. */
    public static CareDifficulty of(final int daysPerWeek) {
        for (CareDifficulty it : values()) {
            if (daysPerWeek <= it.maxDaysPerWeek) return it;
        }
        return VERY_DEMANDING;
    }
}
