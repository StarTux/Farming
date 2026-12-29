package com.cavetale.farming.stats;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything recorded since the last save. */
final class StatsBatch {
    final Map<UUID, PlantStats> plants = new LinkedHashMap<>();
    final Map<PlayerDay, PlayerDayStats> playerDays = new LinkedHashMap<>();
    final List<Trade> trades = new ArrayList<>();

    record PlayerDay(UUID player, LocalDate day) { }

    PlantStats plant(final UUID id) {
        return plants.computeIfAbsent(id, ignored -> new PlantStats());
    }

    PlayerDayStats playerDay(final UUID player, final LocalDate day) {
        return playerDays.computeIfAbsent(new PlayerDay(player, day), ignored -> new PlayerDayStats());
    }

    int size() {
        return plants.size() + playerDays.size() + trades.size();
    }

    boolean isEmpty() {
        return size() == 0;
    }

    /** Add what was recorded after this. */
    void add(final StatsBatch next) {
        next.plants.forEach((id, stats) -> plant(id).add(stats));
        next.playerDays.forEach((key, stats) -> playerDay(key.player(), key.day()).add(stats));
        trades.addAll(next.trades);
    }
}
