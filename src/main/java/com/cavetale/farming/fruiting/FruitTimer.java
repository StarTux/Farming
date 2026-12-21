package com.cavetale.farming.fruiting;

import com.cavetale.farming.FarmingKeys;
import java.time.Duration;
import java.time.Instant;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * Trees and glow berries roll for fruit independently of their growth day.
 * Glow berries roll once an hour while loaded. Trees earn a few attempts
 * a day and keep up to one day of them while unloaded, so a daily visit
 * collects the whole day and a farm loaded all day gains nothing more.
 */
public final class FruitTimer {
    private static final Duration INTERVAL = Duration.ofHours(1);
    public static final int TREE_ATTEMPTS_PER_DAY = 4;
    private static final Duration TREE_INTERVAL = Duration.ofDays(1).dividedBy(TREE_ATTEMPTS_PER_DAY);

    private FruitTimer() { }

    public static void reset(final PersistentDataContainer tag, final Instant now) {
        FarmingKeys.NEXT_FRUIT_ATTEMPT.setInstant(tag, now.plus(INTERVAL));
    }

    /** Start a tree's fruit attempts, with the first one interval away. */
    public static void resetTree(final PersistentDataContainer tag, final Instant now) {
        FarmingKeys.NEXT_FRUIT_ATTEMPT.setInstant(tag, now.plus(TREE_INTERVAL));
    }

    /** Tree attempts that are due now, including saved ones. */
    public static int dueTreeAttempts(final PersistentDataContainer tag, final Instant now) {
        final Instant next = FarmingKeys.NEXT_FRUIT_ATTEMPT.getInstant(tag);
        if (now.isBefore(next)) return 0;
        final long saved = Duration.between(next, now).dividedBy(TREE_INTERVAL);
        return (int) Math.min(TREE_ATTEMPTS_PER_DAY, saved + 1);
    }

    /** Spend one due tree attempt. Saved attempts never exceed one day's worth. */
    public static void spendTree(final PersistentDataContainer tag, final Instant now) {
        final Instant earliest = now.minus(Duration.ofDays(1)).plus(TREE_INTERVAL);
        final Instant next = FarmingKeys.NEXT_FRUIT_ATTEMPT.getInstant(tag);
        FarmingKeys.NEXT_FRUIT_ATTEMPT.setInstant(tag, (next.isBefore(earliest) ? earliest : next).plus(TREE_INTERVAL));
    }

    /** The caller saves the tag after the attempt, including unsuccessful rolls. */
    public static boolean due(final PersistentDataContainer tag, final Instant now) {
        return !now.isBefore(FarmingKeys.NEXT_FRUIT_ATTEMPT.getInstant(tag));
    }

    public static boolean tryAttempt(final PersistentDataContainer tag, final Instant now, final boolean forced) {
        if (!forced && !due(tag, now)) return false;
        reset(tag, now);
        return true;
    }
}
