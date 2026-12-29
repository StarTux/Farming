package com.cavetale.farming;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public enum FarmingKeys {
    AGE,
    BLUESHELL_POINTS,
    SUGAR,
    LIGHTNING_CHARGE,
    RAIN_MILLIS,
    FRUIT_AGE,
    HARVESTS,
    DORMANCIES,
    LOCKED,
    GROWTH_STAGE,
    VINE_LIMIT,
    BERRY_DEPTH,
    GROWTH_START,
    NEXT_FRUIT_ATTEMPT,
    HIBERNATING,
    HYDRATED,
    WATERED,
    LAST_DRINK,
    NO_WATER_RESERVE,
    LAST_SEASON_CHECK,
    SEAWEED_LIMIT,
    SEAWEED_PRODUCED,
    PEST,
    PEST_CHECK,
    PEST_RECOVERY,
    PEST_INCIDENT,
    RIPE_SINCE,
    WEED_AGE,
    WITHERING_NEIGHBORS,
    POLLINATED,
    PLANT_ID,
    PLANTER,
    PLANTED,
    PLANT_TEST,
    ;

    private final NamespacedKey namespacedKey = NamespacedKey.fromString("mytems:" + name().toLowerCase(Locale.ROOT));

    public NamespacedKey getNamespacedKey() {
        return namespacedKey;
    }

    public boolean getBoolean(final PersistentDataContainer tag) {
        return tag.getOrDefault(getNamespacedKey(), PersistentDataType.BOOLEAN, false);
    }

    public void setBoolean(final PersistentDataContainer tag, final boolean value) {
        tag.set(getNamespacedKey(), PersistentDataType.BOOLEAN, value);
    }

    public long getLong(final PersistentDataContainer tag, final long dfl) {
        return tag.getOrDefault(getNamespacedKey(), PersistentDataType.LONG, dfl);
    }

    public void setLong(final PersistentDataContainer tag, final long value) {
        tag.set(getNamespacedKey(), PersistentDataType.LONG, value);
    }

    public int getInt(final PersistentDataContainer tag, final int dfl) {
        return tag.getOrDefault(getNamespacedKey(), PersistentDataType.INTEGER, dfl);
    }

    public void setInt(final PersistentDataContainer tag, final int value) {
        tag.set(getNamespacedKey(), PersistentDataType.INTEGER, value);
    }

    public String getString(final PersistentDataContainer tag) {
        return tag.get(getNamespacedKey(), PersistentDataType.STRING);
    }

    public void setString(final PersistentDataContainer tag, final String value) {
        tag.set(getNamespacedKey(), PersistentDataType.STRING, value);
    }

    /** Return null if there is none, or it is malformed. */
    public UUID getUniqueId(final PersistentDataContainer tag) {
        final String value = getString(tag);
        if (value == null) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException iae) {
            return null;
        }
    }

    public void setUniqueId(final PersistentDataContainer tag, final UUID value) {
        setString(tag, value.toString());
    }

    public Instant getInstant(final PersistentDataContainer tag) {
        return Instant.ofEpochMilli(getLong(tag, 0L));
    }

    public void setInstant(final PersistentDataContainer tag, final Instant instant) {
        setLong(tag, instant.toEpochMilli());
    }

    public boolean has(final PersistentDataContainer tag) {
        return tag.has(getNamespacedKey());
    }

    public void remove(final PersistentDataContainer tag) {
        tag.remove(getNamespacedKey());
    }
}
