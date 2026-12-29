package com.cavetale.farming.stats;

import java.time.Instant;
import java.util.UUID;

/**
 * What happened to one plant since the last save. Counters are added to
 * the saved row, so a plant never has to be loaded from the database.
 */
final class PlantStats {
    /** Set only in the batch where the plant was planted. */
    Planting planting;
    boolean test;
    Instant firstRipe;
    Instant firstHarvest;
    Instant lastHarvest;
    int harvests;
    int items;
    int itemsByOthers;
    int timesDry;
    int pestsCaught;
    int pestsTreated;
    int lostToPests;
    int lostToSeason;
    Instant ended;
    EndReason endReason;

    /** What is known when a seed goes into the ground. The season is null while it is unknown. */
    record Planting(UUID planter, String plant, String climate, String season, Instant time) { }

    /** Only the first reason counts. */
    void end(final Instant time, final EndReason reason) {
        if (ended != null) return;
        ended = time;
        endReason = reason;
    }

    void ripen(final Instant time) {
        firstRipe = earlier(firstRipe, time);
    }

    void harvest(final Instant time, final int amount, final boolean byOther) {
        firstHarvest = earlier(firstHarvest, time);
        lastHarvest = later(lastHarvest, time);
        harvests += 1;
        items += amount;
        if (byOther) itemsByOthers += amount;
    }

    /** Add what happened after this. */
    void add(final PlantStats next) {
        if (planting == null) planting = next.planting;
        test |= next.test;
        firstRipe = earlier(firstRipe, next.firstRipe);
        firstHarvest = earlier(firstHarvest, next.firstHarvest);
        lastHarvest = later(lastHarvest, next.lastHarvest);
        harvests += next.harvests;
        items += next.items;
        itemsByOthers += next.itemsByOthers;
        timesDry += next.timesDry;
        pestsCaught += next.pestsCaught;
        pestsTreated += next.pestsTreated;
        lostToPests += next.lostToPests;
        lostToSeason += next.lostToSeason;
        if (next.ended != null) end(next.ended, next.endReason);
    }

    private static Instant earlier(final Instant a, final Instant b) {
        if (a == null) return b;
        return b == null || a.isBefore(b) ? a : b;
    }

    private static Instant later(final Instant a, final Instant b) {
        if (a == null) return b;
        return b == null || a.isAfter(b) ? a : b;
    }
}
