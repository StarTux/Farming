package com.cavetale.farming.crop;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.Climate;
import com.cavetale.farming.CropGroup;
import com.cavetale.farming.Farming;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.fruiting.FalsePickle;
import com.cavetale.farming.pest.Pest;
import com.cavetale.farming.pest.Weed;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.stats.EndReason;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Endermite;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Player;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Wolf;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.Farming.farming;
import static com.cavetale.farming.stats.FarmStats.stats;

/**
 * Pests and diseases of ground crops. A loaded crop checks once per
 * growth day of real time. Missed days are never simulated, so an
 * unloaded farm is safe. Rates are first estimates for playtesting.
 */
public final class CropPests {
    /** Per same-group crop within {@link #FIELD_RADIUS}, the plant itself included. */
    static final double BUG_CHANCE = 0.0004;
    /** Per cause: rain, shade, crowding or a weed next to it. */
    static final double FUNGUS_CHANCE = 0.004;
    static final double WITHERING_CHANCE = 0.05;
    static final double RABBIT_CHANCE = 0.006;
    /** Per crop within {@link #FIELD_RADIUS}, the plant itself included. */
    static final double CROW_CHANCE = 0.0006;
    static final double WEED_CHANCE = 0.02;
    /** Only near standing water. */
    static final double ROOT_ROT_CHANCE = 0.002;
    static final double ROOT_ROT_SPREAD_CHANCE = 0.1;
    /** Like the reach of water hydrating vanilla farmland. */
    public static final int WATER_RADIUS = 4;
    static final double SPREAD_CHANCE = 0.2;
    static final double CARRIER_CHANCE = 0.25;
    static final double DAMAGE_CHANCE = 0.5;
    /** Pesticide leaves a collectible Bug, otherwise the bug flees as a silverfish. */
    static final double BUG_DROP_CHANCE = 0.1;
    public static final int FIELD_RADIUS = 3;
    /** Green Thumb warns once the bug chance reaches that of so many crops of one group. */
    static final int BUG_WARNING = 20;
    static final int COMPANION_RADIUS = 2;
    static final int GUARD_RADIUS = 12;
    static final int SCARECROW_RADIUS = 16;
    /** Dry, sunny checks until mildew fades. */
    static final int FUNGUS_RECOVERY = 3;
    /** Neighbors out of eight, below which a plant sits at the edge of the field. */
    static final int EDGE_NEIGHBORS = 5;
    static final int SUNNY_SKY_LIGHT = 14;
    static final int SHADE_SKY_LIGHT = 13;
    /** Scale attribute of the silverfish released by bugs. */
    static final double SILVERFISH_SCALE = 0.5;
    /** Scale attribute of the endermite released by bugs on End crops. */
    static final double ENDERMITE_SCALE = 0.5;
    /** Scale attribute of the magma cube released by bugs on Nether crops. */
    static final double MAGMA_CUBE_SCALE = 0.5;
    /** Scale attribute of the rabbit flushed from its burrow. */
    static final double RABBIT_SCALE = 0.5;
    private static final Set<CropGroup> ALLIUMS = EnumSet.of(CropGroup.ONION, CropGroup.GARLIC, CropGroup.LEEK);
    /** Game rules, loosely based on gardening advice. Only onions against carrot fly hold up in trials. */
    private static final Map<CropGroup, Set<CropGroup>> BUG_COMPANIONS = Map.of(
        CropGroup.CARROT, ALLIUMS,
        CropGroup.PARSNIP, ALLIUMS,
        CropGroup.CABBAGE, EnumSet.of(CropGroup.RADISH),
        CropGroup.TOMATO, EnumSet.of(CropGroup.GARLIC),
        CropGroup.POTATO, EnumSet.of(CropGroup.GARLIC)
    );

    private CropPests() { }

    /** The condition on this plant, if any. */
    public static Pest of(final PersistentDataContainer tag) {
        final Pest pest = Pest.ofKey(FarmingKeys.PEST.getString(tag));
        return pest != null && pest.isCondition() ? pest : null;
    }

    /** The last incident, reported until the plant ripens again. */
    public static Pest incident(final PersistentDataContainer tag) {
        return Pest.ofKey(FarmingKeys.PEST_INCIDENT.getString(tag));
    }

    public static void setCondition(final PersistentDataContainer tag, final Pest pest) {
        FarmingKeys.PEST_RECOVERY.remove(tag);
        if (pest == null) {
            FarmingKeys.PEST.remove(tag);
        } else {
            FarmingKeys.PEST.setString(tag, pest.getKey());
        }
    }

    /** Crop roots around the soil on the same level, not counting the soil itself. */
    public static List<PlacedBlock> neighbors(final Block soil, final int radius, final Predicate<CropBlock> filter) {
        final List<PlacedBlock> result = new ArrayList<>();
        for (int dz = -radius; dz <= radius; dz += 1) {
            for (int dx = -radius; dx <= radius; dx += 1) {
                if (dx == 0 && dz == 0) continue;
                final Block block = soil.getRelative(dx, 0, dz);
                if (!soil.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) continue;
                final PlacedBlock placement = PlacedBlock.at(block);
                if (placement == null || !(placement.type().behavior() instanceof CropBlock crop) || !block.equals(placement.root())) continue;
                if (filter.test(crop)) result.add(placement);
            }
        }
        return result;
    }

    private static boolean isActive(final CropBlock plant, final PlacedBlock root, final Instant now) {
        if (FarmingKeys.LOCKED.getBoolean(root.getTag())) return false;
        // Plants without a growing season ignore the season.
        final SeasonWindow season;
        if (plant.getRules() instanceof SeasonalCropRules) {
            final SeasonCycle.Window window = Farming.seasons().current(now);
            if (window == null) return false;
            season = window.season();
        } else {
            season = null;
        }
        final CropPhase phase = new CropProgress(plant.getRules(), root.getTag()).phase(Climate.of(root.block()), season);
        return phase == CropPhase.GROWING || phase == CropPhase.FRUITING || phase == CropPhase.RIPE;
    }

    private static boolean isRipe(final CropBlock plant, final PlacedBlock root, final Instant now) {
        return plant.canHarvest(root.getTag(), root.block(), now);
    }

    /**
     * Run the daily check when it is due, or right away if forced.
     * Resting, locked and pest-free varieties are skipped.
     */
    public static void check(final CropBlock plant, final PlacedBlock root, final Instant now, final boolean force) {
        final boolean carrier = plant.getVariety().getFruiting() instanceof FalsePickle;
        if (plant.getVariety().getPests().isEmpty() && !carrier) return;
        if (!isActive(plant, root, now)) return;
        final PersistentDataContainer tag = root.getTag();
        trackRipeness(plant, root, now);
        if (!force) {
            if (!FarmingKeys.PEST_CHECK.has(tag)) {
                FarmingKeys.PEST_CHECK.setInstant(tag, now);
                root.save();
                return;
            }
            if (Duration.between(FarmingKeys.PEST_CHECK.getInstant(tag), now).compareTo(GrowthClock.DAY) < 0) return;
        }
        FarmingKeys.PEST_CHECK.setInstant(tag, now);
        root.save();
        final Block soil = root.block();
        final Pest current = of(tag);
        if (current != null) {
            worsen(plant, root, current);
        } else {
            infect(plant, root);
        }
        if (PlacedBlock.at(soil) != root) return;
        if (carrier) spread(root, Pest.WITHERING, 1, CARRIER_CHANCE);
        if (plant.getVariety().getPests().contains(Pest.CROWS)) crows(plant, root, now);
        if (ThreadLocalRandom.current().nextDouble() < WEED_CHANCE) sproutWeed(soil, now);
    }

    /** Remember when the harvest became ready. Crows only take fruit left on the plant. */
    private static void trackRipeness(final CropBlock plant, final PlacedBlock root, final Instant now) {
        final PersistentDataContainer tag = root.getTag();
        final boolean ripe = isRipe(plant, root, now);
        if (ripe == FarmingKeys.RIPE_SINCE.has(tag)) return;
        if (ripe) {
            FarmingKeys.RIPE_SINCE.setInstant(tag, now);
            FarmingKeys.PEST_INCIDENT.remove(tag);
        } else {
            FarmingKeys.RIPE_SINCE.remove(tag);
        }
        root.save();
    }

    private static boolean roll(final double chance) {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    private static void infect(final CropBlock plant, final PlacedBlock root) {
        final Set<Pest> pests = plant.getVariety().getPests();
        final Block soil = root.block();
        if (pests.contains(Pest.WITHERING) && hasWitheringSource(soil) && roll(WITHERING_CHANCE)) {
            setPest(root, Pest.WITHERING);
        } else if (pests.contains(Pest.ROOT_ROT) && roll(ROOT_ROT_CHANCE) && hasStandingWater(soil)) {
            setPest(root, Pest.ROOT_ROT);
        } else if (pests.contains(Pest.FUNGUS) && roll(FUNGUS_CHANCE * fungusCauses(root))) {
            setPest(root, Pest.FUNGUS);
        } else if (pests.contains(Pest.BUGS) && roll(bugChance(plant, soil))) {
            setPest(root, Pest.BUGS);
        } else if (pests.contains(Pest.RABBITS) && roll(rabbitChance(soil)) && !isGuarded(soil)) {
            setPest(root, Pest.RABBITS);
        }
    }

    private static void worsen(final CropBlock plant, final PlacedBlock root, final Pest pest) {
        final Block soil = root.block();
        switch (pest) {
        case BUGS -> spread(root, pest, 1, SPREAD_CHANCE);
        case FUNGUS -> {
            if (isSunnyAndDry(root)) {
                final int recovery = FarmingKeys.PEST_RECOVERY.getInt(root.getTag(), 0) + 1;
                if (recovery >= FUNGUS_RECOVERY) {
                    setPest(root, null);
                    return;
                }
                FarmingKeys.PEST_RECOVERY.setInt(root.getTag(), recovery);
                root.save();
            }
            spread(root, pest, 1, SPREAD_CHANCE);
        }
        case WITHERING -> {
            spread(root, pest, 1, SPREAD_CHANCE);
            if (roll(DAMAGE_CHANCE) && !setBack(plant, root)) {
                stats().ended(root.getTag(), EndReason.WITHERED);
                plant.removePlant(soil, plant.stageIndex(root.getTag()));
                soil.getWorld().playSound(soil.getLocation().add(0.5, 1.0, 0.5), Sound.ENTITY_WITHER_SKELETON_STEP,
                                          SoundCategory.BLOCKS, 1f, 0.6f);
            }
        }
        case ROOT_ROT -> spread(root, pest, 1, ROOT_ROT_SPREAD_CHANCE);
        case RABBITS -> {
            if (isGuarded(soil)) {
                flushRabbit(root);
            } else if (roll(DAMAGE_CHANCE)) {
                setBack(plant, root);
            }
        }
        default -> { }
        }
    }

    /** Infect one random neighbor which can catch the pest. Bugs stay within their crop group. */
    private static void spread(final PlacedBlock root, final Pest pest, final int radius, final double chance) {
        if (!roll(chance)) return;
        final CropGroup group = ((CropBlock) root.type().behavior()).getVariety().getCropGroup();
        final List<PlacedBlock> options = neighbors(root.block(), radius, crop -> crop.getVariety().getPests().contains(pest)
                                                    && (pest != Pest.BUGS || crop.getVariety().getCropGroup() == group));
        options.removeIf(other -> FarmingKeys.LOCKED.getBoolean(other.getTag()) || of(other.getTag()) != null
                         || !isActive((CropBlock) other.type().behavior(), other, Instant.now()));
        if (options.isEmpty()) return;
        setPest(options.get(ThreadLocalRandom.current().nextInt(options.size())), pest);
    }

    /** Store the condition and show it. Pass null to cure. */
    public static void setPest(final PlacedBlock root, final Pest pest) {
        if (pest != null && of(root.getTag()) == null) stats().caughtPest(root.getTag());
        setCondition(root.getTag(), pest);
        root.save();
        ((CropBlock) root.type().behavior()).refreshCondition(root, Instant.now());
    }

    private static boolean hasWitheringSource(final Block soil) {
        for (int dy = -1; dy <= 1; dy += 1) {
            for (int dz = -2; dz <= 2; dz += 1) {
                for (int dx = -2; dx <= 2; dx += 1) {
                    final Material material = soil.getRelative(dx, dy, dz).getType();
                    if (material == Material.SOUL_SAND || material == Material.SOUL_SOIL || material == Material.WITHER_ROSE) return true;
                }
            }
        }
        return false;
    }

    /** Water near the roots, at the level of the soil or just below, keeps it soggy. */
    static boolean hasStandingWater(final Block soil) {
        for (int dy = -1; dy <= 0; dy += 1) {
            for (int dz = -WATER_RADIUS; dz <= WATER_RADIUS; dz += 1) {
                for (int dx = -WATER_RADIUS; dx <= WATER_RADIUS; dx += 1) {
                    final Block block = soil.getRelative(dx, dy, dz);
                    if (!soil.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) continue;
                    if (block.getType() == Material.WATER) return true;
                    if (block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged()) return true;
                }
            }
        }
        return false;
    }

    /** A plant pulled with root rot leaves spoiled soil behind. */
    public static void spoilSoil(final Block soil) {
        if (soil.getType() != Material.FARMLAND) return;
        soil.setType(Material.COARSE_DIRT);
        soil.getWorld().playSound(soil.getLocation().add(0.5, 1.0, 0.5), Sound.BLOCK_MUD_BREAK, SoundCategory.BLOCKS, 1f, 0.8f);
    }

    /** No side is open to let air in. */
    static boolean isCrowded(final Block soil) {
        return neighbors(soil, 1, crop -> true).size() == 8;
    }

    /** Other crops of the same group which raise the chance of bugs. */
    static int sameKind(final CropBlock plant, final Block soil) {
        final CropGroup group = plant.getVariety().getCropGroup();
        return neighbors(soil, FIELD_RADIUS, crop -> crop.getVariety().getCropGroup() == group).size();
    }

    /** Flowers and companions lower the chance, so a field with them may be bigger. */
    static boolean isMonotonous(final CropBlock plant, final Block soil) {
        return bugChance(plant, soil) > BUG_CHANCE * (BUG_WARNING - 0.5);
    }

    private static int fungusCauses(final PlacedBlock root) {
        final Block soil = root.block();
        int result = 0;
        if (soil.getRelative(0, 1, 0).getLightFromSky() < SHADE_SKY_LIGHT) result += 1;
        if (PlantWater.isRaining(soil, root.getCustomData(ItemDisplay.class))) result += 1;
        if (isCrowded(soil)) result += 1;
        for (int dz = -1; dz <= 1; dz += 1) {
            for (int dx = -1; dx <= 1; dx += 1) {
                final PlacedBlock placement = PlacedBlock.at(soil.getRelative(dx, 0, dz));
                if (placement != null && placement.type().behavior() instanceof Weed) {
                    return result + 1;
                }
            }
        }
        return result;
    }

    private static boolean isSunnyAndDry(final PlacedBlock root) {
        final Block above = root.block().getRelative(0, 1, 0);
        return above.getLightFromSky() >= SUNNY_SKY_LIGHT && !PlantWater.isRaining(root.block(), root.getCustomData(ItemDisplay.class))
            && root.block().getWorld().isDayTime();
    }

    private static double bugChance(final CropBlock plant, final Block soil) {
        final CropGroup group = plant.getVariety().getCropGroup();
        double chance = BUG_CHANCE * (1 + sameKind(plant, soil));
        if (hasFlowers(soil)) chance *= 0.5;
        final Set<CropGroup> companions = BUG_COMPANIONS.get(group);
        if (companions != null && !neighbors(soil, COMPANION_RADIUS, crop -> companions.contains(crop.getVariety().getCropGroup())).isEmpty()) {
            chance *= 0.5;
        }
        return chance;
    }

    /** Flower borders feed the insects which eat bugs. */
    private static boolean hasFlowers(final Block soil) {
        for (int dz = -COMPANION_RADIUS; dz <= COMPANION_RADIUS; dz += 1) {
            for (int dx = -COMPANION_RADIUS; dx <= COMPANION_RADIUS; dx += 1) {
                for (int dy = 0; dy <= 1; dy += 1) {
                    if (Tag.FLOWERS.isTagged(soil.getRelative(dx, dy, dz).getType())) return true;
                }
            }
        }
        return false;
    }

    /** Rabbits raid the edges of a field. Alliums nearby keep them off. */
    private static double rabbitChance(final Block soil) {
        if (neighbors(soil, 1, crop -> true).size() >= EDGE_NEIGHBORS) return 0.0;
        final boolean alliums = !neighbors(soil, COMPANION_RADIUS, crop -> ALLIUMS.contains(crop.getVariety().getCropGroup())).isEmpty();
        return alliums ? RABBIT_CHANCE * 0.25 : RABBIT_CHANCE;
    }

    /** A tamed dog or cat nearby keeps rabbits away. */
    static boolean isGuarded(final Block soil) {
        final Location center = soil.getLocation().add(0.5, 1.0, 0.5);
        for (final Entity entity : center.getNearbyLivingEntities(GUARD_RADIUS)) {
            if (entity instanceof Wolf wolf && wolf.isTamed()) return true;
            if (entity instanceof Cat cat && cat.isTamed()) return true;
        }
        return false;
    }

    /** Any visible armor stand wearing a helmet and a chestplate. */
    static boolean hasScarecrow(final Block soil) {
        final Location center = soil.getLocation().add(0.5, 1.0, 0.5);
        for (final ArmorStand stand : center.getNearbyEntitiesByType(ArmorStand.class, SCARECROW_RADIUS)) {
            final EntityEquipment equipment = stand.getEquipment();
            if (stand.isVisible() && !equipment.getHelmet().isEmpty() && !equipment.getChestplate().isEmpty()) return true;
        }
        return false;
    }

    /** Crows take a harvest left on the plant for a day. Bigger fields attract more of them. */
    private static void crows(final CropBlock plant, final PlacedBlock root, final Instant now) {
        final PersistentDataContainer tag = root.getTag();
        if (!FarmingKeys.RIPE_SINCE.has(tag)) return;
        if (Duration.between(FarmingKeys.RIPE_SINCE.getInstant(tag), now).compareTo(GrowthClock.DAY) < 0) return;
        final int field = 1 + neighbors(root.block(), FIELD_RADIUS, crop -> true).size();
        if (!roll(CROW_CHANCE * field) || hasScarecrow(root.block())) return;
        steal(plant, root);
    }

    /**
     * Crows take the harvest without counting it as a pick. A crop
     * that is harvested only once loses a stage instead.
     */
    public static boolean steal(final CropBlock plant, final PlacedBlock root) {
        final Block soil = root.block();
        if (!isRipe(plant, root, Instant.now())) return false;
        if (plant.getRules().doesRegrow()) {
            final int oldIndex = plant.stageIndex(root.getTag());
            final CropProgress progress = new CropProgress(plant.getRules(), root.getTag());
            final int newIndex = plant.stageForAge(soil, progress.age());
            if (!plant.getStages().get(newIndex).canPlace(soil)) return false;
            progress.clearFruit();
            FarmingKeys.GROWTH_STAGE.setInt(root.getTag(), newIndex);
            root.save();
            plant.replaceStage(soil, oldIndex, newIndex);
        } else if (!setBack(plant, root)) {
            return false;
        }
        stats().lostToPests(root.getTag());
        FarmingKeys.RIPE_SINCE.remove(root.getTag());
        FarmingKeys.PEST_INCIDENT.setString(root.getTag(), Pest.CROWS.getKey());
        root.save();
        final Location location = soil.getLocation().add(0.5, 1.5, 0.5);
        soil.getWorld().dropItem(location, Mytems.CROW_FEATHER.createItemStack());
        soil.getWorld().playSound(location, Sound.ENTITY_PARROT_AMBIENT, SoundCategory.NEUTRAL, 1.5f, 0.5f);
        plant.refreshCondition(root, Instant.now());
        return true;
    }

    /**
     * Take back one model stage of growth, fruit first. Return false
     * if nothing was left to take.
     */
    static boolean setBack(final CropBlock plant, final PlacedBlock root) {
        final Block soil = root.block();
        final PersistentDataContainer tag = root.getTag();
        final CropProgress progress = new CropProgress(plant.getRules(), tag);
        final int total = progress.age() + progress.fruitAge();
        if (total == 0) return false;
        final int perStage = Math.max(1, Math.ceilDiv(plant.getRules().growthDays(), Math.max(1, plant.getStages().size() - 1)));
        final int remaining = Math.max(0, total - perStage);
        final int oldIndex = plant.stageIndex(tag);
        final int newIndex = plant.stageForAge(soil, remaining);
        if (!plant.getStages().get(newIndex).canPlace(soil)) return false;
        final int age = Math.min(progress.age(), remaining);
        if (age > 0) {
            FarmingKeys.AGE.setInt(tag, age);
        } else {
            FarmingKeys.AGE.remove(tag);
        }
        if (remaining > age) {
            FarmingKeys.FRUIT_AGE.setInt(tag, remaining - age);
        } else {
            FarmingKeys.FRUIT_AGE.remove(tag);
        }
        FarmingKeys.GROWTH_STAGE.setInt(tag, newIndex);
        FarmingKeys.RIPE_SINCE.remove(tag);
        root.save();
        plant.replaceStage(soil, oldIndex, newIndex);
        return true;
    }

    /**
     * Cut the plant back to its first stage. It keeps its harvest
     * count and lifetime, but grows up again from the start.
     */
    static boolean cutBack(final CropBlock plant, final PlacedBlock root) {
        final Block soil = root.block();
        final PersistentDataContainer tag = root.getTag();
        final int oldIndex = plant.stageIndex(tag);
        final int newIndex = plant.stageForAge(soil, 0);
        if (!plant.getStages().get(newIndex).canPlace(soil)) return false;
        new CropProgress(plant.getRules(), tag).clearFruit();
        FarmingKeys.AGE.remove(tag);
        FarmingKeys.GROWTH_STAGE.setInt(tag, newIndex);
        FarmingKeys.RIPE_SINCE.remove(tag);
        root.save();
        plant.replaceStage(soil, oldIndex, newIndex);
        return true;
    }

    private static void sproutWeed(final Block soil, final Instant now) {
        final List<Block> options = new ArrayList<>();
        for (final BlockFace face : Weed.SIDES) {
            final Block other = soil.getRelative(face);
            if (Weed.canGrowOn(other)) options.add(other);
        }
        if (options.isEmpty()) return;
        farming().getWeed().sprout(options.get(ThreadLocalRandom.current().nextInt(options.size())), now);
    }

    /**
     * Bugs leave as a small mob, after a harvest or a spray. End crops
     * have endermites, Nether crops magma cubes, all others silverfish.
     */
    static void releaseBug(final CropBlock plant, final Block soil) {
        final Location location = soil.getLocation().add(0.5, 1.2, 0.5);
        switch (plant.getVariety().getCropGroup()) {
        case CHORUS, BERRY -> {
            spawnBug(location, Endermite.class, ENDERMITE_SCALE);
            soil.getWorld().playSound(location, Sound.ENTITY_ENDERMITE_AMBIENT, SoundCategory.HOSTILE, 1f, 1.2f);
        }
        case NETHER_WART, FIG -> {
            spawnBug(location, MagmaCube.class, MAGMA_CUBE_SCALE);
            soil.getWorld().playSound(location, Sound.ENTITY_MAGMA_CUBE_JUMP, SoundCategory.HOSTILE, 1f, 1.2f);
        }
        default -> {
            spawnBug(location, Silverfish.class, SILVERFISH_SCALE);
            soil.getWorld().playSound(location, Sound.ENTITY_SILVERFISH_AMBIENT, SoundCategory.HOSTILE, 1f, 1.2f);
        }
        }
    }

    private static <T extends LivingEntity> void spawnBug(final Location location, final Class<T> type, final double scale) {
        location.getWorld().spawn(location, type, entity -> {
                entity.setPersistent(false);
                entity.setRemoveWhenFarAway(true);
                if (entity instanceof MagmaCube cube) cube.setSize(1);
                entity.getAttribute(Attribute.SCALE).setBaseValue(scale);
            });
    }

    private static void flushRabbit(final PlacedBlock root) {
        final Block soil = root.block();
        final Location location = soil.getLocation().add(0.8, 1.0, 0.8);
        final Rabbit rabbit = soil.getWorld().spawn(location, Rabbit.class, entity -> {
                entity.setPersistent(false);
                entity.setRemoveWhenFarAway(true);
                if (entity.getRabbitType() == Rabbit.Type.THE_KILLER_BUNNY) entity.setRabbitType(Rabbit.Type.BROWN);
                entity.getAttribute(Attribute.SCALE).setBaseValue(RABBIT_SCALE);
            });
        soil.getWorld().playSound(location, Sound.ENTITY_RABBIT_JUMP, SoundCategory.NEUTRAL, 1f, 1f);
        setPest(root, null);
    }

    /**
     * Cure the plant with the held item. Return true if the event was
     * handled, even when there was nothing to cure.
     */
    static boolean treat(final CropBlock plant, final PlayerInteractEvent event, final PlacedBlock root) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return false;
        final ItemStack item = event.getItem();
        if (item == null || item.isEmpty()) return false;
        final Mytems mytems = Mytems.forItem(item);
        final Pest cures;
        if (mytems == Mytems.PESTICIDE) {
            cures = Pest.BUGS;
        } else if (mytems == Mytems.FUNGICIDE) {
            cures = Pest.FUNGUS;
        } else if (mytems == Mytems.ROOT_TONIC) {
            cures = Pest.ROOT_ROT;
        } else if (item.getType() == Material.SHEARS) {
            // Shears cut back withering, or a rotten plant to its first stage.
            cures = of(root.getTag()) == Pest.ROOT_ROT ? Pest.ROOT_ROT : Pest.WITHERING;
        } else if (mytems == null && Tag.ITEMS_SHOVELS.isTagged(item.getType())) {
            cures = Pest.RABBITS;
        } else {
            return false;
        }
        final boolean spray = mytems == Mytems.PESTICIDE || mytems == Mytems.FUNGICIDE || mytems == Mytems.ROOT_TONIC;
        final Player player = event.getPlayer();
        final Block soil = root.block();
        if (cures != of(root.getTag())) {
            if (!spray) return false;
            event.setCancelled(true);
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.6f, 0.7f);
            return true;
        }
        event.setCancelled(true);
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, soil)) return true;
        stats().treated(player, root);
        final Location location = soil.getLocation().add(0.5, 1.4, 0.5);
        switch (cures) {
        case BUGS -> {
            setPest(root, null);
            if (ThreadLocalRandom.current().nextDouble() < BUG_DROP_CHANCE) {
                soil.getWorld().dropItem(location, Mytems.BUG.createItemStack());
            } else {
                releaseBug(plant, soil);
            }
            soil.getWorld().playSound(location, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.4f, 1.6f);
        }
        case FUNGUS -> {
            setPest(root, null);
            soil.getWorld().playSound(location, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.4f, 1.6f);
        }
        case ROOT_ROT -> {
            if (spray) {
                soil.getWorld().playSound(location, Sound.ITEM_BOTTLE_EMPTY, SoundCategory.PLAYERS, 1f, 0.8f);
            } else {
                cutBack(plant, root);
                soil.getWorld().playSound(location, Sound.ENTITY_SHEEP_SHEAR, SoundCategory.PLAYERS, 1f, 0.8f);
            }
            setPest(root, null);
        }
        case WITHERING -> {
            setBack(plant, root);
            setPest(root, null);
            soil.getWorld().dropItem(location, Mytems.WITHERED_CLIPPINGS.createItemStack());
            soil.getWorld().playSound(location, Sound.ENTITY_SHEEP_SHEAR, SoundCategory.PLAYERS, 1f, 0.8f);
        }
        case RABBITS -> {
            flushRabbit(root);
            soil.getWorld().playSound(location, Sound.ITEM_SHOVEL_FLATTEN, SoundCategory.PLAYERS, 1f, 1f);
        }
        default -> { }
        }
        soil.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, location, 6, 0.25, 0.25, 0.25, 0.0);
        if (player.getGameMode() != GameMode.CREATIVE) player.damageItemStack(EquipmentSlot.HAND, 1);
        return true;
    }
}
