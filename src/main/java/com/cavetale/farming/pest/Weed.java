package com.cavetale.farming.pest;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.crop.CropBlock;
import com.cavetale.farming.crop.PlantWater;
import com.cavetale.mytems.block.BlockBehavior;
import com.cavetale.mytems.block.BlockRegistry;
import com.cavetale.mytems.block.BlockType;
import com.cavetale.mytems.block.PlacedBlock;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

/**
 * A weed on bare farmland next to crops. It grows for a few days,
 * drains the water stored around it and finally goes to seed and
 * spreads. Players pull it by hand. The farmland is the root.
 */
@Getter
public final class Weed implements BlockBehavior.Ticking, BlockBehavior.Rendered {
    public static final String ID = "farming_weed";
    public static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
    public static final int SEEDING_AGE = 2;
    public static final double SPREAD_CHANCE = 0.25;
    private static final List<PestModel> STAGES = List.of(PestModel.WEED_0, PestModel.WEED_1, PestModel.WEED_2);
    private final BlockType blockType;

    public Weed(final Plugin owner, final BlockRegistry registry) {
        blockType = registry.register(owner, ID, this, BlockType.EditPolicy.PROTECT_EXCEPT_BREAK);
    }

    /** Bare farmland which nothing else has claimed. */
    public static boolean canGrowOn(final Block soil) {
        if (soil.getType() != Material.FARMLAND) return false;
        final Block above = soil.getRelative(BlockFace.UP);
        return above.isEmpty() && !blockRegistry().getPlacements().isMarked(soil)
            && !blockRegistry().getPlacements().isMarked(above);
    }

    public boolean sprout(final Block soil, final Instant now) {
        if (!canGrowOn(soil) || !soil.getChunk().isEntitiesLoaded()) return false;
        blockRegistry().getPlacements().place(soil, blockType);
        blockRegistry().getPlacements().editTag(soil, tag -> {
                FarmingKeys.PEST_CHECK.setInstant(tag, now);
                return true;
            });
        showStage(soil, 0);
        return true;
    }

    public static int age(final PersistentDataContainer tag) {
        return Math.clamp(FarmingKeys.WEED_AGE.getInt(tag, 0), 0, SEEDING_AGE);
    }

    @Override
    public Duration tick(final PlacedBlock placement, final Instant now) {
        final Block soil = placement.block();
        if (!soil.getChunk().isEntitiesLoaded()) return Duration.ZERO;
        if (soil.getType() != Material.FARMLAND || !soil.getRelative(BlockFace.UP).isEmpty()) {
            remove(soil);
            return Duration.ZERO;
        }
        final PersistentDataContainer tag = placement.getTag();
        if (!FarmingKeys.PEST_CHECK.has(tag)) {
            FarmingKeys.PEST_CHECK.setInstant(tag, now);
            placement.save();
            return Duration.ofMinutes(1);
        }
        // Missed days while unloaded do not count.
        if (Duration.between(FarmingKeys.PEST_CHECK.getInstant(tag), now).compareTo(GrowthClock.DAY) < 0) return Duration.ofMinutes(1);
        FarmingKeys.PEST_CHECK.setInstant(tag, now);
        final int age = age(tag);
        if (age < SEEDING_AGE) FarmingKeys.WEED_AGE.setInt(tag, age + 1);
        placement.save();
        showStage(soil, age(tag));
        drainNeighbors(soil);
        if (age >= SEEDING_AGE && ThreadLocalRandom.current().nextDouble() < SPREAD_CHANCE) spread(soil, now);
        return Duration.ofMinutes(1);
    }

    /** Take the water stored in the soil of neighboring crops. Water the plants already drank stays. */
    private static void drainNeighbors(final Block soil) {
        for (final BlockFace face : SIDES) {
            final Block other = soil.getRelative(face);
            final PlacedBlock root = PlacedBlock.at(other);
            if (root == null || !(root.type().behavior() instanceof CropBlock) || !other.equals(root.root())) continue;
            if (FarmingKeys.LOCKED.getBoolean(root.getTag()) || !PlantWater.hasWater(other.getBlockData(), root.getTag())) continue;
            PlantWater.setWater(other, root.getTag(), false);
            root.save();
        }
    }

    private void spread(final Block soil, final Instant now) {
        final List<Block> options = new ArrayList<>();
        for (final BlockFace face : SIDES) {
            final Block other = soil.getRelative(face);
            if (canGrowOn(other)) options.add(other);
        }
        if (options.isEmpty()) return;
        sprout(options.get(ThreadLocalRandom.current().nextInt(options.size())), now);
    }

    @Override
    public void onRenderersLoad(final PlacedBlock placement) {
        final Block soil = placement.block();
        if (soil.getType() != Material.FARMLAND) return;
        showStage(soil, age(placement.getTag()));
    }

    private static Location displayLocation(final Block soil) {
        return soil.getLocation().add(0.5, 1.5 - 0.0625, 0.5);
    }

    private static List<ItemDisplay> findDisplays(final Block soil) {
        return blockRegistry().getPlacements().getRenderers()
            .findItemDisplays(soil, displayLocation(soil), display -> PestModel.of(display) != null)
            .stream()
            .filter(display -> STAGES.contains(PestModel.of(display)))
            .toList();
    }

    private static void showStage(final Block soil, final int age) {
        final PestModel model = STAGES.get(age);
        final List<ItemDisplay> displays = findDisplays(soil);
        boolean found = false;
        for (final ItemDisplay display : displays) {
            if (!found && model.isModelOf(display.getItemStack())) {
                found = true;
            } else {
                display.remove();
            }
        }
        if (found) return;
        soil.getWorld().spawn(displayLocation(soil), ItemDisplay.class, display -> {
                final ItemStack item = new ItemStack(Material.SHORT_GRASS);
                item.setData(DataComponentTypes.ITEM_MODEL, model.getNamespacedKey());
                display.setItemStack(item);
                blockRegistry().getPlacements().getRenderers().bind(display, soil);
            });
    }

    public void remove(final Block soil) {
        findDisplays(soil).forEach(ItemDisplay::remove);
        blockRegistry().getPlacements().remove(soil, blockType);
    }

    @Override
    public void onPlayerInteract(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getHand() != EquipmentSlot.HAND || event.useInteractedBlock() == Event.Result.DENY) return;
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getItem() != null && !event.getItem().isEmpty()) return;
        final Block soil = placement.block();
        if (!soil.getChunk().isEntitiesLoaded() || !PlayerBlockAbilityQuery.Action.BUILD.query(event.getPlayer(), soil)) return;
        event.setCancelled(true);
        remove(soil);
        final Location location = displayLocation(soil);
        soil.getWorld().playSound(location, Sound.BLOCK_GRASS_BREAK, SoundCategory.BLOCKS, 1f, 0.8f);
        soil.getWorld().spawnParticle(Particle.BLOCK, location, 12, 0.2, 0.2, 0.2, 0.0, Material.SHORT_DRY_GRASS.createBlockData());
    }

    @Override
    public void onBlockBreakAllowed(final BlockBreakEvent event, final PlacedBlock placement) {
        remove(placement.block());
    }
}
