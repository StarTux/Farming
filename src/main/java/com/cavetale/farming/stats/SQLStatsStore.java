package com.cavetale.farming.stats;

import com.cavetale.core.connect.NetworkServer;
import com.cavetale.core.playercache.PlayerCache;
import com.winthier.sql.SQLDatabase;
import com.winthier.sql.SQLRow;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Saves the statistics with the SQL plugin. Batches are written with
 * plain statements because counters are added to the rows, which the
 * servers share. All queries run on the database's own worker, except
 * for the last save during shutdown.
 */
final class SQLStatsStore implements StatsStore {
    static final List<Class<? extends SQLRow>> TABLES = List.of(SQLPlant.class, SQLTrade.class, SQLPlayerDay.class);
    private final JavaPlugin plugin;
    private final SQLDatabase database;
    private final String server;
    /** Read and written by the thread which saves. */
    private volatile boolean tablesReady;
    private volatile String lastError;

    SQLStatsStore(final JavaPlugin plugin) {
        this.plugin = plugin;
        this.database = new SQLDatabase(plugin);
        this.server = NetworkServer.current().name().toLowerCase(Locale.ROOT);
        database.registerTables(TABLES);
    }

    @Override
    public Future<Boolean> save(final StatsBatch batch) {
        final CompletableFuture<Boolean> result = new CompletableFuture<>();
        database.scheduleAsyncTask(() -> {
                boolean success = false;
                try {
                    success = saveNow(batch);
                } finally {
                    result.complete(success);
                }
            });
        return result;
    }

    @Override
    public boolean saveNow(final StatsBatch batch) {
        try {
            createTables();
            write(database.getConnection(), batch);
            lastError = null;
            return true;
        } catch (SQLException | RuntimeException error) {
            // An outage fails again every minute. Report it once.
            final String message = rootMessage(error);
            if (!message.equals(lastError)) plugin.getLogger().warning("Saving farming statistics: " + message);
            lastError = message;
            return false;
        }
    }

    private static String rootMessage(final Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.toString();
    }

    /** The database may appear after the server has started. */
    private void createTables() {
        if (tablesReady) return;
        if (!database.createAllTables()) throw new IllegalStateException("Cannot create tables");
        tablesReady = true;
    }

    private String table(final Class<? extends SQLRow> row) {
        return "`" + database.getTable(row).getTableName() + "`";
    }

    private void write(final Connection connection, final StatsBatch batch) throws SQLException {
        connection.setAutoCommit(false);
        try {
            writePlants(connection, batch);
            writePlayerDays(connection, batch);
            writeTrades(connection, batch);
            connection.commit();
        } catch (SQLException | RuntimeException error) {
            connection.rollback();
            throw error;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void writePlants(final Connection connection, final StatsBatch batch) throws SQLException {
        final String insert = "INSERT INTO " + table(SQLPlant.class)
            + " (`plant_id`, `planter`, `server`, `plant`, `climate`, `season`, `planted`) VALUES (?, ?, ?, ?, ?, ?, ?)"
            + " ON DUPLICATE KEY UPDATE `plant_id` = `plant_id`";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            boolean any = false;
            for (final Map.Entry<UUID, PlantStats> entry : batch.plants.entrySet()) {
                final PlantStats.Planting planting = entry.getValue().planting;
                if (planting == null) continue;
                set(statement, entry.getKey(), planting.planter(), server, planting.plant(), planting.climate(), planting.season(),
                    planting.time());
                statement.addBatch();
                any = true;
            }
            if (any) statement.executeBatch();
        }
        // Null parameters leave the saved time alone.
        final String update = "UPDATE " + table(SQLPlant.class) + " SET"
            + " `test` = `test` OR ?,"
            + " `first_ripe` = COALESCE(LEAST(`first_ripe`, ?), `first_ripe`, ?),"
            + " `first_harvest` = COALESCE(LEAST(`first_harvest`, ?), `first_harvest`, ?),"
            + " `last_harvest` = COALESCE(GREATEST(`last_harvest`, ?), `last_harvest`, ?),"
            + " `harvests` = `harvests` + ?,"
            + " `items` = `items` + ?,"
            + " `items_by_others` = `items_by_others` + ?,"
            + " `times_dry` = `times_dry` + ?,"
            + " `pests_caught` = `pests_caught` + ?,"
            + " `pests_treated` = `pests_treated` + ?,"
            + " `lost_to_pests` = `lost_to_pests` + ?,"
            + " `lost_to_season` = `lost_to_season` + ?,"
            + " `ended` = COALESCE(`ended`, ?),"
            + " `end_reason` = COALESCE(`end_reason`, ?)"
            + " WHERE `plant_id` = ?";
        try (PreparedStatement statement = connection.prepareStatement(update)) {
            for (final Map.Entry<UUID, PlantStats> entry : batch.plants.entrySet()) {
                final PlantStats plant = entry.getValue();
                set(statement, plant.test, plant.firstRipe, plant.firstRipe, plant.firstHarvest, plant.firstHarvest,
                    plant.lastHarvest, plant.lastHarvest, plant.harvests, plant.items, plant.itemsByOthers, plant.timesDry,
                    plant.pestsCaught, plant.pestsTreated, plant.lostToPests, plant.lostToSeason, plant.ended,
                    plant.endReason != null ? plant.endReason.name() : null, entry.getKey());
                statement.addBatch();
            }
            if (!batch.plants.isEmpty()) statement.executeBatch();
        }
    }

    private void writePlayerDays(final Connection connection, final StatsBatch batch) throws SQLException {
        if (batch.playerDays.isEmpty()) return;
        final String upsert = "INSERT INTO " + table(SQLPlayerDay.class)
            + " (`player`, `day`, `minutes`, `planted`, `watered`, `harvests`, `treatments`) VALUES (?, ?, ?, ?, ?, ?, ?)"
            + " ON DUPLICATE KEY UPDATE"
            + " `minutes` = `minutes` + VALUES(`minutes`),"
            + " `planted` = `planted` + VALUES(`planted`),"
            + " `watered` = `watered` + VALUES(`watered`),"
            + " `harvests` = `harvests` + VALUES(`harvests`),"
            + " `treatments` = `treatments` + VALUES(`treatments`)";
        try (PreparedStatement statement = connection.prepareStatement(upsert)) {
            for (final Map.Entry<StatsBatch.PlayerDay, PlayerDayStats> entry : batch.playerDays.entrySet()) {
                final PlayerDayStats day = entry.getValue();
                set(statement, entry.getKey().player(), entry.getKey().day().toString(), day.minutes, day.planted, day.watered,
                    day.harvests, day.treatments);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void writeTrades(final Connection connection, final StatsBatch batch) throws SQLException {
        if (batch.trades.isEmpty()) return;
        final String insert = "INSERT INTO " + table(SQLTrade.class)
            + " (`time`, `server`, `player`, `kind`, `item`, `amount`, `rubies`, `coins`) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            for (final Trade trade : batch.trades) {
                set(statement, trade.time(), server, trade.player(), trade.kind().name(), trade.item(), trade.amount(),
                    trade.rubies(), trade.coins());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static void set(final PreparedStatement statement, final Object... values) throws SQLException {
        for (int i = 0; i < values.length; i += 1) {
            final Object value = switch (values[i]) {
            case Instant time -> Timestamp.from(time);
            case UUID uuid -> uuid.toString();
            case null, default -> values[i];
            };
            statement.setObject(i + 1, value);
        }
    }

    /** Load everything but tests on the worker. The loader's result reaches the main thread, or null after an error. */
    private <T> void load(final Loader<T> loader, final Consumer<T> callback) {
        database.scheduleAsyncTask(() -> {
                T loaded = null;
                try {
                    createTables();
                    loaded = loader.load();
                } catch (IOException | RuntimeException error) {
                    plugin.getLogger().warning("Reading farming statistics: " + rootMessage(error));
                }
                final T result = loaded;
                if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> callback.accept(result));
            });
    }

    private interface Loader<T> {
        T load() throws IOException;
    }

    private StatsExport loadExport() {
        final List<SQLPlant> plants = new ArrayList<>(database.find(SQLPlant.class).orderByAscending("id").findList());
        final int all = plants.size();
        plants.removeIf(SQLPlant::isTest);
        return new StatsExport(plants,
                               database.find(SQLTrade.class).orderByAscending("id").findList(),
                               database.find(SQLPlayerDay.class).orderByAscending("id").findList(),
                               all - plants.size());
    }

    @Override
    public void summarize(final Consumer<List<String>> callback) {
        load(() -> loadExport().summary(), callback);
    }

    /** Names come from the main thread between reading and writing. */
    @Override
    public void export(final Path folder, final Consumer<Path> callback) {
        load(this::loadExport, export -> {
                if (export == null) {
                    callback.accept(null);
                    return;
                }
                final Map<UUID, String> names = new HashMap<>();
                for (final UUID uuid : export.players()) {
                    final String name = PlayerCache.nameForUuid(uuid);
                    if (name != null) names.put(uuid, name);
                }
                load(() -> export.write(folder, names, Instant.now()), callback);
            });
    }

    @Override
    public void close() {
        database.close();
    }
}
