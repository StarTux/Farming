package com.cavetale.farming.stats;

/** What one player did on one day since the last save. */
final class PlayerDayStats {
    int minutes;
    int planted;
    int watered;
    int harvests;
    int treatments;

    void add(final PlayerDayStats next) {
        minutes += next.minutes;
        planted += next.planted;
        watered += next.watered;
        harvests += next.harvests;
        treatments += next.treatments;
    }
}
