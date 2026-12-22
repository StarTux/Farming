package com.cavetale.farming.fruiting;

import com.cavetale.farming.PlantLore;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.FarmingKeys.RAIN_MILLIS;
import static com.cavetale.farming.PlantLore.key;
import static com.cavetale.farming.inspection.PlantDebug.field;

public final class SunsetTea implements FruitingRequirement {
    public static final Duration PER_HARVEST = Duration.ofMinutes(5);
    public static final int CAPACITY = 4;
    private static final long MAX_MILLIS = PER_HARVEST.toMillis() * CAPACITY;
    private static final class RainSample {
        private Instant lastRain;
    }

    public static long stored(final PersistentDataContainer tag) {
        return RAIN_MILLIS.getLong(tag, 0L);
    }

    /** Persist partial charges, but only count time between nearby wet samples while loaded. */
    @Override
    public boolean collect(final PlacedBlock root, final Instant now, final boolean raining) {
        final RainSample sample = root.getCustomData(RainSample.class, RainSample::new);
        final PersistentDataContainer tag = root.getTag();
        final long stored = stored(tag);
        final Instant previous = sample.lastRain;
        sample.lastRain = raining && stored < MAX_MILLIS ? now : null;
        if (previous == null || sample.lastRain == null) return false;
        final long elapsed = Duration.between(previous, now).toMillis();
        if (elapsed <= 0 || elapsed > Duration.ofMinutes(2).toMillis()) return false;
        RAIN_MILLIS.setLong(tag, Math.min(MAX_MILLIS, stored + elapsed));
        return true;
    }

    @Override
    public boolean isSatisfied(final PersistentDataContainer tag) {
        return stored(tag) >= PER_HARVEST.toMillis();
    }

    @Override
    public void consume(final PersistentDataContainer tag) {
        RAIN_MILLIS.setLong(tag, stored(tag) - PER_HARVEST.toMillis());
    }

    @Override
    public String craving() {
        return "Dreaming of rain";
    }

    @Override
    public void debug(final PersistentDataContainer tag, final PlantDebug debug) {
        debug.row(field("Rain charges", stored(tag) / PER_HARVEST.toMillis() + "/" + CAPACITY), field("Per harvest", 1));
        if (stored(tag) < MAX_MILLIS) {
            debug.row(field("Rain toward next charge", (stored(tag) % PER_HARVEST.toMillis()) / 1000
                            + "/" + PER_HARVEST.toSeconds() + " seconds"));
        }
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Leave the bush exposed to " + key("rain") + ". Every " + key(PER_HARVEST.toMinutes() + " minutes")
                       + " of rain gives one charge. Stores up to " + key(CAPACITY) + " charges and uses one per harvest.");
    }
}
