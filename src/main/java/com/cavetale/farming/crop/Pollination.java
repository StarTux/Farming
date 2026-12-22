package com.cavetale.farming.crop;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.Climate;
import com.cavetale.farming.CropGroup;
import com.cavetale.farming.Farming;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * Some crops flower while they fruit and yield more when pollinated.
 * Bees nearby do it for free, a Pollinator Brush by hand. One
 * pollination covers one harvest.
 *
 * Shares follow how much each crop depends on insects: blueberries
 * and pitaya a lot, cane berries and coffee somewhat, grapes and tea
 * little. Pineapples are better off without.
 */
public final class Pollination {
    /** Bees forage well beyond their hive. */
    public static final int BEE_RADIUS = 12;
    private static final Duration BEE_CHECK = Duration.ofSeconds(30);
    /** Share of the harvest lost without pollination. */
    private static final Map<CropGroup, Double> SHARES = Map.of(
        CropGroup.BLUEBERRY, 0.5,
        CropGroup.PITAYA, 0.5,
        CropGroup.RASPBERRY, 0.3,
        CropGroup.BLACKBERRY, 0.3,
        CropGroup.GOOSEBERRY, 0.3,
        CropGroup.COFFEE, 0.25,
        CropGroup.GRAPE, 0.1,
        CropGroup.TEA, 0.1
    );

    /** Transient, so that an unloaded farm costs nothing. */
    private static final class BeeCheck {
        private Instant last = Instant.EPOCH;
    }

    private Pollination() { }

    public static double share(final PlantVariety variety) {
        return SHARES.getOrDefault(variety.getCropGroup(), 0.0);
    }

    public static boolean isPollinated(final PersistentDataContainer tag) {
        return FarmingKeys.POLLINATED.getBoolean(tag);
    }

    /** Flowering and waiting for pollination. */
    public static boolean isFlowering(final CropBlock plant, final PlacedBlock root, final Instant now) {
        final PersistentDataContainer tag = root.getTag();
        if (share(plant.getVariety()) <= 0.0 || isPollinated(tag) || FarmingKeys.LOCKED.getBoolean(tag)) return false;
        if (!(plant.getRules() instanceof SeasonalCropRules)) return false;
        final SeasonCycle.Window window = Farming.seasons().current(now);
        if (window == null) return false;
        return new CropProgress(plant.getRules(), tag).phase(Climate.of(root.block()), window.season()) == CropPhase.FRUITING;
    }

    /** Let bees visit a flowering plant, at most twice a minute. */
    static void checkBees(final CropBlock plant, final PlacedBlock root, final Instant now) {
        if (share(plant.getVariety()) <= 0.0 || isPollinated(root.getTag())) return;
        final BeeCheck check = root.getCustomData(BeeCheck.class, BeeCheck::new);
        if (now.isBefore(check.last.plus(BEE_CHECK))) return;
        check.last = now;
        if (!isFlowering(plant, root, now)) return;
        final Location center = root.block().getLocation().add(0.5, 1.0, 0.5);
        if (center.getNearbyEntitiesByType(Bee.class, BEE_RADIUS).isEmpty()) return;
        pollinate(root);
    }

    /** Pollinate by hand with a brush. Return true if the event was handled. */
    static boolean brush(final CropBlock plant, final PlayerInteractEvent event, final PlacedBlock root) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return false;
        final ItemStack item = event.getItem();
        if (item == null || Mytems.forItem(item) != Mytems.POLLINATOR_BRUSH) return false;
        event.setCancelled(true);
        final Player player = event.getPlayer();
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, root.block())) return true;
        if (!isFlowering(plant, root, Instant.now())) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.6f, 0.7f);
            return true;
        }
        pollinate(root);
        if (player.getGameMode() != GameMode.CREATIVE) player.damageItemStack(EquipmentSlot.HAND, 1);
        return true;
    }

    private static void pollinate(final PlacedBlock root) {
        FarmingKeys.POLLINATED.setBoolean(root.getTag(), true);
        root.save();
        final Block soil = root.block();
        final Location location = soil.getLocation().add(0.5, 1.4, 0.5);
        soil.getWorld().spawnParticle(Particle.WAX_ON, location, 8, 0.3, 0.3, 0.3, 0.0);
        soil.getWorld().playSound(location, Sound.ENTITY_BEE_POLLINATE, SoundCategory.BLOCKS, 1f, 1.2f);
    }

    /** The harvest after pollination is accounted for. Call before the harvest clears the flag. */
    public static int harvestAmount(final PlantVariety variety, final PersistentDataContainer tag, final int amount) {
        final double share = share(variety);
        if (share <= 0.0 || isPollinated(tag)) return amount;
        return Math.max(1, (int) Math.round(amount * (1.0 - share)));
    }
}
