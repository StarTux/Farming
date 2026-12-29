package com.cavetale.farming.stats;

import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.FarmingTestData;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public final class FarmStatsTest {
    private static final Instant START = Instant.parse("2027-01-05T10:59:00Z");
    private final UUID id = UUID.randomUUID();
    private final PersistentDataContainer tag = FarmingTestData.tag();

    /** Keeps every batch and answers when told to. */
    private static final class TestStore implements StatsStore {
        private final List<StatsBatch> batches = new ArrayList<>();
        private CompletableFuture<Boolean> result;

        @Override
        public Future<Boolean> save(final StatsBatch batch) {
            batches.add(batch);
            result = new CompletableFuture<>();
            return result;
        }

        @Override
        public boolean saveNow(final StatsBatch batch) {
            batches.add(batch);
            return true;
        }

        @Override
        public void summarize(final Consumer<List<String>> callback) { }

        @Override
        public void export(final Path folder, final Consumer<Path> callback) { }

        @Override
        public void close() { }
    }

    private FarmStats stats(final StatsStore store) {
        FarmingKeys.PLANT_ID.setUniqueId(tag, id);
        final FarmStats stats = new FarmStats();
        stats.enable(store);
        return stats;
    }

    @Test
    public void nothingIsRecordedWithoutDatabaseOrPlantId() {
        final FarmStats off = new FarmStats();
        FarmingKeys.PLANT_ID.setUniqueId(tag, id);
        off.ranDry(tag);
        off.sold(id, "carrot", 1, 1.0);
        assertTrue(off.getPending().isEmpty());
        final FarmStats on = stats(new TestStore());
        on.ranDry(FarmingTestData.tag());
        on.ended(FarmingTestData.tag(), EndReason.UNKNOWN);
        assertTrue(on.getPending().isEmpty());
    }

    @Test
    public void onlyTheFirstEndCounts() {
        final FarmStats stats = stats(new TestStore());
        stats.ended(tag, EndReason.PICKED);
        stats.ended(tag, EndReason.UNKNOWN);
        assertEquals(EndReason.PICKED, stats.getPending().plant(id).endReason);
    }

    @Test
    public void oneBatchAtATime() {
        final TestStore store = new TestStore();
        final FarmStats stats = stats(store);
        stats.save();
        assertTrue(store.batches.isEmpty());
        stats.ranDry(tag);
        stats.save();
        stats.ranDry(tag);
        stats.save();
        assertEquals(1, store.batches.size());
        store.result.complete(true);
        stats.save();
        assertEquals(2, store.batches.size());
        assertEquals(1, store.batches.getLast().plant(id).timesDry);
    }

    @Test
    public void failedBatchesAreSavedLater() {
        final TestStore store = new TestStore();
        final FarmStats stats = stats(store);
        stats.ranDry(tag);
        stats.ended(tag, EndReason.WITHERED);
        stats.save();
        stats.ranDry(tag);
        stats.ended(tag, EndReason.UNKNOWN);
        store.result.complete(false);
        stats.save();
        final PlantStats again = store.batches.getLast().plant(id);
        assertEquals(2, again.timesDry);
        assertEquals(EndReason.WITHERED, again.endReason);
    }

    @Test
    public void shutdownSavesTheRest() {
        final TestStore store = new TestStore();
        final FarmStats stats = stats(store);
        stats.ranDry(tag);
        stats.save();
        stats.caughtPest(tag);
        store.result.complete(false);
        stats.disable();
        assertEquals(1, store.batches.getLast().plant(id).timesDry);
        assertEquals(1, store.batches.getLast().plant(id).pestsCaught);
        assertFalse(stats.isEnabled());
    }

    @Test
    public void batchesAddUp() {
        final StatsBatch first = new StatsBatch();
        final PlantStats plant = first.plant(id);
        plant.planting = new PlantStats.Planting(id, "carrot", "TEMPERATE", null, START);
        plant.harvest(START.plusSeconds(60), 3, false);
        first.playerDay(id, LocalDate.EPOCH).harvests += 1;
        final StatsBatch second = new StatsBatch();
        second.plant(id).harvest(START.plusSeconds(120), 2, true);
        second.plant(id).test = true;
        second.playerDay(id, LocalDate.EPOCH).harvests += 1;
        second.trades.add(new Trade(START, id, Trade.Kind.SELL, "carrot", 5, 0, 1.5));
        first.add(second);
        assertEquals(3, first.size());
        assertSame(plant, first.plant(id));
        assertEquals("carrot", plant.planting.plant());
        assertEquals(START.plusSeconds(60), plant.firstHarvest);
        assertEquals(START.plusSeconds(120), plant.lastHarvest);
        assertEquals(2, plant.harvests);
        assertEquals(5, plant.items);
        assertEquals(2, plant.itemsByOthers);
        assertTrue(plant.test);
        assertNull(plant.ended);
        assertEquals(2, first.playerDay(id, LocalDate.EPOCH).harvests);
    }

    @Test
    public void daysStartWithTheFarmingCalendar() {
        assertEquals(LocalDate.of(2027, 1, 4), FarmStats.day(START));
        assertEquals(LocalDate.of(2027, 1, 5), FarmStats.day(START.plusSeconds(60)));
    }
}
