package com.cavetale.farming.stats;

import com.cavetale.farming.Climate;
import com.cavetale.farming.Farming;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.SeasonCalendar;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.mytems.block.PlacedBlock;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Records how plants and players are doing, to balance the farming
 * economy later. Everything is collected in memory on the main thread
 * and saved in the background once a minute. Without a database the
 * numbers are lost and farming works as usual.
 *
 * Plants carry an ID in their tag. Plants from before the statistics
 * have none and only count toward the days of their farmers.
 */
public final class FarmStats {
    private static final FarmStats INSTANCE = new FarmStats();
    private static final long MINUTE = 20L * 60L;
    private static final int SHUTDOWN_SECONDS = 10;
    /** Give up on numbers when the database is gone for too long. */
    static final int MAX_PENDING = 50_000;
    private JavaPlugin plugin;
    private StatsStore store;
    private StatsBatch pending = new StatsBatch();
    /** The batch being saved. It returns to the pending ones if that fails. */
    private StatsBatch saving;
    private Future<Boolean> result;
    private boolean failing;
    /** The player whose click is being handled, or null. */
    private Player interacting;

    FarmStats() { }

    public static FarmStats stats() {
        return INSTANCE;
    }

    public void enable(final JavaPlugin owner) {
        plugin = owner;
        if (!Bukkit.getPluginManager().isPluginEnabled("SQL")) {
            plugin.getLogger().info("Farming statistics are off without the SQL plugin");
            return;
        }
        try {
            enable(new SQLStatsStore(plugin));
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "Farming statistics are off", error);
            return;
        }
        Bukkit.getPluginManager().registerEvents(new StatsListener(this), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::minute, MINUTE, MINUTE);
    }

    void enable(final StatsStore newStore) {
        store = newStore;
    }

    /** Save what is left. The database worker may still be busy with the last batch. */
    public void disable() {
        if (store == null) return;
        try {
            if (result != null) result.get(SHUTDOWN_SECONDS, TimeUnit.SECONDS);
            finishSaving();
            if (!pending.isEmpty() && !store.saveNow(pending)) {
                plugin.getLogger().warning("Lost " + pending.size() + " unsaved farming statistics");
            }
            store.close();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "Farming statistics were not saved", error);
        }
        store = null;
    }

    private void minute() {
        for (final Player player : Bukkit.getOnlinePlayers()) {
            if (isFarmer(player)) playerDay(player).minutes += 1;
        }
        save();
    }

    /** Hand the recorded numbers to the database, unless it is still busy with the last ones. */
    void save() {
        if (result != null && !result.isDone()) return;
        finishSaving();
        if (pending.size() > MAX_PENDING) {
            warn("The database is not keeping up. Dropping " + pending.size() + " farming statistics");
            pending = new StatsBatch();
        }
        if (pending.isEmpty()) return;
        saving = pending;
        pending = new StatsBatch();
        result = store.save(saving);
    }

    private void finishSaving() {
        if (result == null) return;
        final boolean success = result.isDone() && Boolean.TRUE.equals(result.resultNow());
        if (!success) {
            saving.add(pending);
            pending = saving;
        }
        if (success == failing) {
            warn(success ? "Farming statistics are saved again" : "Farming statistics cannot be saved. Trying again every minute");
        }
        failing = !success;
        saving = null;
        result = null;
    }

    private void warn(final String message) {
        if (plugin != null) plugin.getLogger().warning(message);
    }

    StatsBatch getPending() {
        return pending;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    static LocalDate day(final Instant time) {
        return LocalDate.ofInstant(time, SeasonCalendar.ZONE);
    }

    /** Creative players are building or testing. */
    private static boolean isFarmer(final Player player) {
        return player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
    }

    private PlayerDayStats playerDay(final Player player) {
        return pending.playerDay(player.getUniqueId(), day(now()));
    }

    /** The numbers of a plant, or null if it has no ID or nothing is recorded. */
    private PlantStats plant(final PersistentDataContainer tag) {
        if (store == null || tag == null) return null;
        final UUID id = FarmingKeys.PLANT_ID.getUniqueId(tag);
        return id != null ? pending.plant(id) : null;
    }

    /** Remember who planted this, which Green Thumb shows, and start its statistics. */
    public void planted(final Player player, final PlacedBlock root, final PlantVariety variety, final Instant now) {
        final UUID id = UUID.randomUUID();
        final Instant time = now.truncatedTo(ChronoUnit.SECONDS);
        root.editTag(tag -> {
                FarmingKeys.PLANT_ID.setUniqueId(tag, id);
                FarmingKeys.PLANTER.setUniqueId(tag, player.getUniqueId());
                FarmingKeys.PLANTED.setInstant(tag, time);
                return true;
            });
        if (store == null) return;
        final SeasonCycle.Window season = Farming.seasons().current(now);
        pending.plant(id).planting = new PlantStats.Planting(player.getUniqueId(),
                                                             variety.getHarvestItem().getId(),
                                                             Climate.of(root.block()).name(),
                                                             season != null ? season.season().name() : null,
                                                             time);
        if (visit(player, root)) playerDay(player).planted += 1;
    }

    /** Leave a plant out of the results from now on. Call after an admin interfered with it. */
    public void markTest(final PlacedBlock root) {
        final PersistentDataContainer tag = root.getTag();
        if (!FarmingKeys.PLANT_ID.has(tag)) return;
        if (!FarmingKeys.PLANT_TEST.getBoolean(tag)) {
            FarmingKeys.PLANT_TEST.setBoolean(tag, true);
            root.save();
        }
        final PlantStats plant = plant(tag);
        if (plant != null) plant.test = true;
    }

    /**
     * Notice who works on a plant. Call before it is removed. Return
     * true if this counts for the player: they play in survival mode
     * and the plant is no test.
     */
    private boolean visit(final Player player, final PlacedBlock root) {
        if (!isFarmer(player)) markTest(root);
        return store != null && isFarmer(player) && !FarmingKeys.PLANT_TEST.getBoolean(root.getTag());
    }

    /** Call before the last harvest removes the plant. */
    public void harvested(final Player player, final PlacedBlock root, final int amount) {
        final boolean counts = visit(player, root);
        final PlantStats plant = plant(root.getTag());
        if (plant != null) {
            plant.harvest(now(), amount, !player.getUniqueId().equals(FarmingKeys.PLANTER.getUniqueId(root.getTag())));
        }
        if (counts) playerDay(player).harvests += 1;
    }

    public void watered(final Player player, final PlacedBlock root) {
        if (visit(player, root)) playerDay(player).watered += 1;
    }

    /** Watering cans water the block without naming the player, but always while they click. */
    public void watered(final PlacedBlock root) {
        if (interacting != null) watered(interacting, root);
    }

    void setInteracting(final Player player) {
        interacting = player;
    }

    public void treated(final Player player, final PlacedBlock root) {
        final boolean counts = visit(player, root);
        final PlantStats plant = plant(root.getTag());
        if (plant != null) plant.pestsTreated += 1;
        if (counts) playerDay(player).treatments += 1;
    }

    /** A player takes the plant away. Call before it is removed. */
    public void dugUp(final Player player, final PlacedBlock root, final EndReason reason) {
        visit(player, root);
        ended(root.getTag(), reason);
    }

    public void ripened(final PersistentDataContainer tag, final Instant now) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.ripen(now.truncatedTo(ChronoUnit.SECONDS));
    }

    public void ranDry(final PersistentDataContainer tag) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.timesDry += 1;
    }

    public void caughtPest(final PersistentDataContainer tag) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.pestsCaught += 1;
    }

    public void lostToPests(final PersistentDataContainer tag) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.lostToPests += 1;
    }

    public void lostToSeason(final PersistentDataContainer tag) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.lostToSeason += 1;
    }

    /** The plant is gone. Only the first reason counts, so a removed marker can report an unknown one. */
    public void ended(final PersistentDataContainer tag, final EndReason reason) {
        final PlantStats plant = plant(tag);
        if (plant != null) plant.end(now(), reason);
    }

    public void bought(final Player player, final String item, final int amount, final int rubies, final int coins) {
        if (store == null || !isFarmer(player)) return;
        pending.trades.add(new Trade(now(), player.getUniqueId(), Trade.Kind.BUY, item, amount, rubies, coins));
    }

    /** A shipping bin paid its owner, who can be unknown. */
    public void sold(final UUID owner, final String item, final int amount, final double coins) {
        if (store == null) return;
        pending.trades.add(new Trade(now(), owner, Trade.Kind.SELL, item, amount, 0, coins));
    }

    public boolean isEnabled() {
        return store != null;
    }

    /** Save first, so the command includes the last minute. */
    public void summarize(final Consumer<List<String>> callback) {
        save();
        store.summarize(callback);
    }

    public void export(final Consumer<Path> callback) {
        save();
        store.export(plugin.getDataFolder().toPath().resolve("exports"), callback);
    }
}
