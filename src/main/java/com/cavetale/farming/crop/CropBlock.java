package com.cavetale.farming.crop;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.Climate;
import com.cavetale.farming.Farming;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.GrowthLock;
import com.cavetale.farming.PlantBehavior;
import com.cavetale.farming.PlantCondition;
import com.cavetale.farming.PlantModel;
import com.cavetale.farming.PlantVariant;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.inspection.PlantOverview;
import com.cavetale.farming.pest.Pest;
import com.cavetale.farming.pest.PestMarker;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.stats.EndReason;
import com.cavetale.mytems.block.BlockBehavior;
import com.cavetale.mytems.block.BlockRegistry;
import com.cavetale.mytems.block.BlockType;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import lombok.Getter;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

/** A soil block and the marked space reserved for its crop. */
@Getter
public final class CropBlock implements PlantBehavior, BlockBehavior.Rendered {
    private final PlantVariety variety;
    private final CropRules rules;
    private final List<CropStage> stages;
    private final BlockType blockType;

    public CropBlock(final Plugin owner, final BlockRegistry registry, final PlantVariety variety, final CropRules rules) {
        this.variety = variety;
        this.rules = rules;
        final List<PlantModel> models = variety.getCropModels();
        this.stages = IntStream.range(0, models.size())
            .mapToObj(index -> new CropStage(models.get(index), variety.getHarvestItem(), rules.emittedLight(index)))
            .toList();
        blockType = registry.register(owner, variety.getHarvestItem().getId(), this, BlockType.EditPolicy.PROTECT_EXCEPT_BREAK);
    }

    @Override
    public boolean needsSeason() {
        return rules instanceof SeasonalCropRules;
    }

    @Override
    public PlantOverview overview(final PlacedBlock part, final Instant now) {
        return CropInspection.overview(this, part.root(), now);
    }

    @Override
    public PlantDebug debug(final PlacedBlock part, final Instant now) {
        return CropInspection.debug(this, part.root(), now);
    }

    @Override
    public String plant(final Player player, final Block block, final Instant now) {
        if (!rules.accepts(block.getType())) return "Unsuitable soil.";
        final String problem = rules.plantingProblem(block, now);
        if (problem != null) return problem;
        final CropStage stage = stages.getFirst();
        if (!block.getChunk().isEntitiesLoaded() || !stage.canPlace(block)) return "Leave space above the soil.";
        final int height = stages.stream().mapToInt(s -> s.model().getShape().getHeight()).max().orElseThrow();
        for (int dy = 1; dy <= height; dy += 1) {
            if (block.getY() + dy >= block.getWorld().getMaxHeight()
                || !PlayerBlockAbilityQuery.Action.BUILD.query(player, block.getRelative(0, dy, 0))) {
                return "This crop needs room to grow outside protected areas.";
            }
        }
        blockRegistry().getPlacements().place(block, blockType);
        stage.placeParts(block, blockType);
        stage.ensureDisplay(block);
        return null;
    }

    @Override
    public void onRenderersLoad(final PlacedBlock placement) {
        final Block block = placement.block();
        final PersistentDataContainer tag = placement.getTag();
        if (tag == null || !rules.accepts(block.getType())) return;
        if (!updateFlower(block, tag)) {
            final CropStage stage = stages.get(stageIndex(tag));
            if (!stage.canPlace(block)) return;
            stage.placeParts(block, blockType);
            stage.ensureDisplay(block);
        }
        refreshCondition(placement, Instant.now());
    }

    @Override
    public void refreshCondition(final PlacedBlock root, final Instant now) {
        final int wateringDays = wateringDays(root, now);
        // Thirsty means neither water left nor any stored in the soil.
        final boolean thirsty = wateringDays > 0
            && PlantWater.timeUntilDry(root.block().getBlockData(), root.getTag(), wateringDays, now).isZero();
        final Pest pest = CropPests.of(root.getTag());
        // Disease looks worse than thirst. Damage shows in the texture either way.
        final PlantCondition condition = pest == Pest.FUNGUS ? PlantCondition.MOLDY
            : pest == Pest.WITHERING || pest == Pest.ROOT_ROT ? PlantCondition.SICK
            : thirsty ? PlantCondition.THIRSTY
            : PlantCondition.HEALTHY;
        final PlantVariant variant = pest == null ? PlantVariant.NORMAL : switch (pest) {
        case BUGS -> PlantVariant.CHEWED;
        case FUNGUS -> PlantVariant.MILDEW;
        case RABBITS -> PlantVariant.NIBBLED;
        default -> PlantVariant.NORMAL;
        };
        showCondition(root, condition, variant);
        if (root.block().getChunk().isEntitiesLoaded()) PestMarker.show(root.block(), PestMarker.of(pest));
    }

    @Override
    public boolean showCondition(final PlacedBlock root, final PlantCondition condition, final PlantVariant variant) {
        final ItemDisplay display = root.getCustomData(ItemDisplay.class);
        if (display == null || !display.isValid()) return false;
        condition.apply(display, variant);
        return true;
    }

    @Override
    public int wateringDays(final PlacedBlock root, final Instant now) {
        final PersistentDataContainer tag = root.getTag();
        if (FarmingKeys.LOCKED.getBoolean(tag)) return 0;
        final CropProgress progress = new CropProgress(rules, tag);
        if (!(rules instanceof SeasonalCropRules seasonal)) return progress.wateringDays(progress.phase(null, null));
        if (!seasonal.needsWater()) return 0;
        final SeasonCycle.Window window = Farming.seasons().current(now);
        if (window == null) return 0;
        return progress.wateringDays(progress.phase(Climate.of(root.block()), window.season()));
    }

    @Override
    public Duration tick(final PlacedBlock placement, final Instant now) {
        final Block block = placement.block();
        if (!block.equals(placement.root()) || !block.getChunk().isEntitiesLoaded()) return Duration.ZERO;
        final PersistentDataContainer tag = placement.getTag();
        if (tag == null) return Duration.ZERO;
        final Instant before = FarmingKeys.GROWTH_START.getInstant(tag);
        final int index = stageIndex(tag);
        if (!rules.accepts(block.getType()) || !stages.get(index).canPlace(block)) {
            stats().ended(tag, EndReason.HABITAT);
            removePlant(block, index);
            return Duration.ZERO;
        }
        if (!FarmingKeys.LOCKED.getBoolean(tag)) {
            if (expired(tag, block, now)) {
                stats().ended(tag, EndReason.OLD_AGE);
                removePlant(block, index);
                return Duration.ZERO;
            }
            new CropTick(this, placement, now, index).run();
            CropPests.check(this, placement, now, false);
            // Withering can kill the plant.
            if (PlacedBlock.at(block) != placement) return Duration.ZERO;
            Pollination.checkBees(this, placement, now);
        }
        refreshCondition(placement, now);
        return rules instanceof DragonbloomRules ? Duration.ZERO : GrowthClock.cooldown(tag, before, now, Duration.ofMinutes(1));
    }

    @Override
    public void cheatGrowth(final PlacedBlock placement, final Instant now) {
        if (GrowthLock.isLocked(placement)) return;
        if (rules instanceof SeasonalCropRules && Farming.seasons().current(now) == null) return;
        final boolean drinks = wateringDays(placement, now) > 0;
        placement.editTag(tag -> {
                final Instant start = now.minus(CropTick.GROWTH_DAY);
                FarmingKeys.GROWTH_START.setInstant(tag, start);
                // Supply water for the forced day only. Other conditions still apply.
                if (drinks) PlantWater.hydrate(tag, start);
                return true;
            });
        tick(placement, now);
    }

    /**
     * Admin decoration: plant a locked crop at any stage, regardless
     * of season and climate. Return an error, or null on success.
     */
    public String plantDecoration(final Block soil, final int index) {
        if (!rules.accepts(soil.getType())) return "Unsuitable soil.";
        if (blockRegistry().getPlacements().isMarked(soil)) return "This spot is taken.";
        final CropStage stage = stages.get(index);
        if (!soil.getChunk().isEntitiesLoaded() || !stage.canPlace(soil)) return "Leave space above the soil.";
        blockRegistry().getPlacements().place(soil, blockType);
        stage.placeParts(soil, blockType);
        stage.ensureDisplay(soil);
        decorate(PlacedBlock.at(soil), index);
        return null;
    }

    /** Admin decoration: lock the crop at a stage. Return false if it does not fit. */
    public boolean setDecorativeStage(final PlacedBlock root, final int index) {
        final Block soil = root.block();
        if (!soil.getChunk().isEntitiesLoaded()) return false;
        // A glowing stage leaves a light block, which must go before a darker stage fits.
        final CropStage oldStage = stages.get(stageIndex(root.getTag()));
        final CropStage newStage = stages.get(index);
        oldStage.remove(soil, blockType);
        final boolean fits = newStage.canPlace(soil);
        final CropStage shown = fits ? newStage : oldStage;
        shown.placeParts(soil, blockType);
        shown.ensureDisplay(soil);
        if (!fits) return false;
        decorate(root, index);
        return true;
    }

    private void decorate(final PlacedBlock root, final int index) {
        root.editTag(tag -> {
                // The age matches the stage in case the plant is unlocked later.
                new CropProgress(rules, tag).setTotalAge(ageForStage(index));
                FarmingKeys.GROWTH_STAGE.setInt(tag, index);
                FarmingKeys.HIBERNATING.remove(tag);
                FarmingKeys.RIPE_SINCE.remove(tag);
                FarmingKeys.LOCKED.setBoolean(tag, true);
                return true;
            });
        refreshCondition(root, Instant.now());
    }

    /** The first age which shows a stage. The last stage is ripe. */
    private int ageForStage(final int index) {
        return index == stages.size() - 1 ? rules.growthDays() : Math.ceilDiv(index * rules.growthDays(), stages.size() - 1);
    }

    int stageIndex(final PersistentDataContainer tag) {
        return Math.clamp(FarmingKeys.GROWTH_STAGE.getInt(tag, 0), 0, stages.size() - 1);
    }

    public int stageForAge(final Block block, final int age) {
        if (rules instanceof DragonbloomRules && age >= rules.growthDays()) {
            return flowerStage(DragonbloomRules.blooms(block.getWorld()));
        }
        return age * (stages.size() - 1) / rules.growthDays();
    }

    private int flowerStage(final boolean open) {
        return stages.size() - (open ? 1 : 2);
    }

    /** Reconcile the display independently of the growth timer. */
    public boolean updateFlower(final Block block, final PersistentDataContainer tag) {
        if (!(rules instanceof DragonbloomRules)) return false;
        if (tag == null || !isRipe(tag) || FarmingKeys.LOCKED.getBoolean(tag) || !rules.accepts(block.getType())) {
            return false;
        }
        final boolean open = DragonbloomRules.blooms(block.getWorld());
        final int index = stageIndex(tag);
        final int next = flowerStage(open);
        if (index == next || !stages.get(next).canPlace(block)) return false;
        blockRegistry().getPlacements().editTag(block, writable -> {
                FarmingKeys.GROWTH_STAGE.setInt(writable, next);
                return true;
            });
        replaceStage(block, index, next);
        return true;
    }

    boolean isRipe(final PersistentDataContainer tag) {
        return new CropProgress(rules, tag).ripe();
    }

    void replaceStage(final Block block, final int oldIndex, final int newIndex) {
        if (oldIndex == newIndex) return;
        stages.get(oldIndex).remove(block, blockType);
        final CropStage newStage = stages.get(newIndex);
        newStage.placeParts(block, blockType);
        newStage.ensureDisplay(block);
    }

    void removePlant(final Block block, final int index) {
        if (block.getChunk().isEntitiesLoaded()) PestMarker.show(block, null);
        stages.get(index).remove(block, blockType);
        blockRegistry().getPlacements().remove(block, blockType);
    }

    @Override
    public void onBlockBreak(final BlockBreakEvent event, final PlacedBlock placement) {
        final Block block = placement.block();
        if (!block.equals(placement.root()) || !block.getChunk().isEntitiesLoaded()
            || !PlayerBlockAbilityQuery.Action.BUILD.query(event.getPlayer(), block)) {
            event.setCancelled(true);
        }
    }

    @Override
    public void onBlockBreakAllowed(final BlockBreakEvent event, final PlacedBlock placement) {
        final Block block = placement.block();
        final PersistentDataContainer tag = placement.getTag();
        if (tag == null) return;
        GrowthLock.suppressDrops(event, placement);
        final boolean rotten = CropPests.of(tag) == Pest.ROOT_ROT && !FarmingKeys.LOCKED.getBoolean(tag);
        // Rot spoils farmland along with the harvest.
        final boolean spoiled = rotten && block.getType() == Material.FARMLAND;
        final boolean harvest = !spoiled && rules.accepts(block.getType()) && event.isDropItems()
            && event.getPlayer().getGameMode() != GameMode.CREATIVE && canHarvest(tag, block, Instant.now());
        final int amount = harvest ? Pollination.harvestAmount(variety, tag, rules.yield().roll()) : 0;
        if (harvest) stats().harvested(event.getPlayer(), placement, amount);
        stats().dugUp(event.getPlayer(), placement, rotten ? EndReason.ROOT_ROT
                      : harvest && !rules.doesRegrow() ? EndReason.PICKED : EndReason.DUG_UP);
        removePlant(block, stageIndex(tag));
        if (rotten) CropPests.spoilSoil(block);
        if (harvest) dropCrop(block, amount);
    }

    @Override
    public void onPlayerInteract(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getHand() != EquipmentSlot.HAND || event.useInteractedBlock() == Event.Result.DENY) return;
        final Block block = placement.root();
        final PlacedBlock root = block == null ? null : PlacedBlock.at(block);
        if (root != null && root.type() == blockType && block.getChunk().isEntitiesLoaded()
            && (CropPests.treat(this, event, root) || Pollination.brush(this, event, root) || feed(event, root))) {
            return;
        }
        if (!rules.doesRegrow() && event.getAction() == Action.LEFT_CLICK_BLOCK) interact(event, placement);
    }

    @Override
    public void onUnhandledRightClick(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getHand() == EquipmentSlot.HAND && rules.doesRegrow()) interact(event, placement);
    }

    /** Feed a Nether or End crop the item it drinks. */
    private boolean feed(final PlayerInteractEvent event, final PlacedBlock root) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || !rules.supply().matches(event.getItem())) return false;
        final Player player = event.getPlayer();
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, root.block())) return false;
        final Location location = root.block().getLocation().add(0.5, 1.0, 0.5);
        if (wateringDays(root, Instant.now()) == 0 || !PlantWater.refill(root, rules, rules.supply())) {
            // A ripe plant can still be picked with the item in hand.
            if (isRipe(root.getTag())) return false;
            event.setCancelled(true);
            player.playSound(location, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.5f, 0.6f);
            return true;
        }
        event.setCancelled(true);
        stats().watered(player, root);
        if (player.getGameMode() != GameMode.CREATIVE) event.getItem().subtract(1);
        root.block().getWorld().playSound(location, Sound.ENTITY_GENERIC_EAT, SoundCategory.BLOCKS, 0.6f, 1.2f);
        refreshCondition(root, Instant.now());
        return true;
    }

    @Override
    public boolean onWater(final PlacedBlock placement) {
        if (!rules.supply().isWater() || !PlantWater.refill(placement, rules, Supply.WATER)) return false;
        stats().watered(placement);
        refreshCondition(placement, Instant.now());
        return true;
    }

    private void interact(final PlayerInteractEvent event, final PlacedBlock placement) {
        final Block block = placement.root();
        if (block == null || !block.getChunk().isEntitiesLoaded() || !rules.accepts(block.getType())) return;
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(event.getPlayer(), block)) return;
        final PlacedBlock root = PlacedBlock.at(block);
        if (root == null || root.type() != blockType) return;
        final PersistentDataContainer tag = root.getTag();
        if (!isRipe(tag) && !FarmingKeys.LOCKED.getBoolean(tag)) {
            variety.getFruiting().feed(event, root);
            return;
        }
        if (!canHarvest(tag, block, Instant.now())) return;
        final int oldIndex = stageIndex(tag);
        final CropProgress progress = new CropProgress(rules, tag);
        if (CropPests.of(tag) == Pest.BUGS) {
            event.setCancelled(true);
            loseHarvestToBugs(root, progress, oldIndex);
            return;
        }
        final int amount = Pollination.harvestAmount(variety, tag, rules.yield().roll());
        if (progress.survivesHarvest()) {
            final int newIndex = stageForAge(block, progress.age());
            if (!stages.get(newIndex).canPlace(block)) return;
            stats().harvested(event.getPlayer(), root, amount);
            blockRegistry().getPlacements().editTag(block, writable -> {
                    new CropProgress(rules, writable).harvest();
                    FarmingKeys.GROWTH_STAGE.setInt(writable, newIndex);
                    FarmingKeys.RIPE_SINCE.remove(writable);
                    FarmingKeys.PEST_INCIDENT.remove(writable);
                    return true;
                });
            replaceStage(block, oldIndex, newIndex);
        } else {
            stats().harvested(event.getPlayer(), root, amount);
            stats().ended(tag, EndReason.PICKED);
            removePlant(block, oldIndex);
        }
        event.setCancelled(true);
        dropCrop(block, amount);
    }

    /** Bugs eat the harvest without counting it as a pick. A single harvest takes the plant with it. */
    private void loseHarvestToBugs(final PlacedBlock root, final CropProgress progress, final int oldIndex) {
        final Block block = root.block();
        if (rules.doesRegrow()) {
            final int newIndex = stageForAge(block, progress.age());
            if (!stages.get(newIndex).canPlace(block)) return;
            stats().lostToPests(root.getTag());
            blockRegistry().getPlacements().editTag(block, writable -> {
                    new CropProgress(rules, writable).clearFruit();
                    FarmingKeys.GROWTH_STAGE.setInt(writable, newIndex);
                    CropPests.setCondition(writable, null);
                    return true;
                });
            replaceStage(block, oldIndex, newIndex);
            refreshCondition(root, Instant.now());
        } else {
            stats().lostToPests(root.getTag());
            stats().ended(root.getTag(), EndReason.BUGS);
            removePlant(block, oldIndex);
        }
        CropPests.releaseBug(this, block);
    }

    boolean expired(final PersistentDataContainer tag, final Block block, final Instant now) {
        if (!(rules instanceof SeasonalCropRules seasonal) || !seasonal.lifetime().limitedPerennial()) return false;
        if (seasonal.lifetime().canSurviveDormancy(FarmingKeys.DORMANCIES.getInt(tag, 0))) return false;
        final SeasonCycle.Window season = Farming.seasons().current(now);
        if (season == null) return false;
        final Climate climate = Climate.of(block);
        return !seasonal.canGrow(climate, season.season()) || skippedOffSeason(tag, climate, now);
    }

    boolean canHarvest(final PersistentDataContainer tag, final Block block, final Instant now) {
        if (FarmingKeys.LOCKED.getBoolean(tag) || !isRipe(tag) || expired(tag, block, now)) return false;
        if (rules instanceof DragonbloomRules) return DragonbloomRules.blooms(block.getWorld());
        if (!(rules instanceof SeasonalCropRules seasonal)) return true;
        final Climate climate = Climate.of(block);
        final SeasonCycle.Window season = Farming.seasons().current(now);
        return season != null && new CropProgress(rules, tag).phase(climate, season.season()) == CropPhase.RIPE
            && !skippedOffSeason(tag, climate, now) && !skippedProductionGap(tag, climate, now);
    }

    boolean skippedOffSeason(final PersistentDataContainer tag, final Climate climate, final Instant now) {
        return rules instanceof SeasonalCropRules seasonal && FarmingKeys.LAST_SEASON_CHECK.has(tag)
            && Farming.seasons().endedAfter(FarmingKeys.LAST_SEASON_CHECK.getInstant(tag), now,
                                           window -> !seasonal.canGrow(climate, window));
    }

    boolean skippedProductionGap(final PersistentDataContainer tag, final Climate climate, final Instant now) {
        return rules instanceof SeasonalCropRules field && field.production() != null
            && !field.production().season().equals(field.growingSeason()) && FarmingKeys.LAST_SEASON_CHECK.has(tag)
            && Farming.seasons().endedAfter(FarmingKeys.LAST_SEASON_CHECK.getInstant(tag), now,
                                           window -> !field.production().season().allows(climate, window));
    }

    private void dropCrop(final Block block, final int amount) {
        final Location location = block.getLocation().add(0.5, 1.0, 0.5);
        block.getWorld().dropItem(location, variety.getHarvestItem().createItemStack(amount));
        block.getWorld().playSound(location, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.MASTER, 2f, 0.8f);
        block.getWorld().playSound(location, Sound.ENTITY_SNIFFER_DROP_SEED, SoundCategory.MASTER, 0.5f, 0.5f);
        block.getWorld().spawnParticle(Particle.BLOCK, location, 16, 0.125, 0.125, 0.125, 0.0, block.getBlockData());
    }
}
