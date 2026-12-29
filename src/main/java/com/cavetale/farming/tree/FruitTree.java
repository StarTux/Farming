package com.cavetale.farming.tree;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.Climate;
import com.cavetale.farming.Farming;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.GrowthLock;
import com.cavetale.farming.PlantBehavior;
import com.cavetale.farming.PlantCondition;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.PlantWater;
import com.cavetale.farming.fruiting.FruitTimer;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.inspection.PlantOverview;
import com.cavetale.farming.pest.Pest;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.segment.PlantSegments;
import com.cavetale.farming.stats.EndReason;
import com.cavetale.farming.tree.FruitTreeParts.Kind;
import com.cavetale.farming.tree.FruitTreeParts.Part;
import com.cavetale.farming.tree.FruitTreeProfile.Shape;
import com.cavetale.mytems.block.BlockPlacements;
import com.cavetale.mytems.block.BlockRegistry;
import com.cavetale.mytems.block.BlockType;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import static com.cavetale.farming.crop.CropTick.MINIMUM_SKY_LIGHT;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.farming.tree.TreeGrowthRules.FIRST_LOG_DAY;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

/** An orchard tree with independently owned roots, wood, foliage, and fruit. */
public final class FruitTree implements PlantBehavior, PlantSegments.Grower {
    static final int GERMINATION_DAY = 3;
    static final int WATERING_DAYS = 3;
    static final List<BlockFace> FACES = List.of(BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH,
                                                BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST);
    static final List<BlockFace> HORIZONTAL = FACES.subList(2, 6);

    private final FruitTreeRules rules;
    private final FruitTreeProfile profile;
    private final FruitTreeParts parts;
    private final TreeRenderers displays;
    private final TreeDestruction destruction;
    private final TreeFruit fruit;
    private final TreeCanopy canopy;
    private final TreeWood wood;
    private final TreeSapling sapling;
    private final TreeInspection inspection;
    private final TreeDiseases diseases;

    public FruitTree(final Plugin owner, final BlockRegistry registry, final PlantVariety variety, final FruitTreeRules rules) {
        this.rules = rules;
        this.profile = rules.profile();
        final BlockType blockType = registry.register(owner, variety.getHarvestItem().getId(), this, BlockType.EditPolicy.PROTECT_EXCEPT_BREAK);
        parts = new FruitTreeParts(registry.getPlacements(), blockType);
        displays = new TreeRenderers(parts, profile, variety);
        destruction = new TreeDestruction(parts, profile, displays);
        fruit = new TreeFruit(parts, profile, variety, rules.fruit(), displays, destruction);
        canopy = new TreeCanopy(parts, profile, displays, destruction);
        wood = new TreeWood(parts, profile, destruction, canopy);
        sapling = new TreeSapling(parts, profile, rules.tree(), displays, wood, canopy);
        inspection = new TreeInspection(parts, profile, rules, variety, wood, fruit);
        diseases = new TreeDiseases(this, parts, profile);
    }

    @Override
    public boolean needsSeason() {
        return true;
    }

    @Override
    public String plant(final Player player, final Block soil, final Instant now) {
        if (soil.getType() != Material.FARMLAND || placements().isMarked(soil)) return "Plant on empty farmland.";
        final String problem = rules.tree().growingSeason().plantingProblem(soil, now, rules.tree()::leafySeason);
        if (problem != null) return problem;
        final String obstacle = plantingObstacle(soil);
        if (obstacle != null) return obstacle;
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, soil)
            || !PlayerBlockAbilityQuery.Action.BUILD.query(player, soil.getRelative(0, 1, 0))
            || !PlayerBlockAbilityQuery.Action.BUILD.query(player, soil.getRelative(0, 2, 0))) {
            return "The sapling would grow into a protected plot.";
        }
        parts.plant(soil, UUID.randomUUID().toString());
        return null;
    }

    private static String plantingObstacle(final Block soil) {
        if (!soil.getChunk().isEntitiesLoaded() || !isFree(soil.getRelative(BlockFace.UP))) return "Leave space above the farmland.";
        if (soil.getRelative(BlockFace.UP).getLightFromSky() < MINIMUM_SKY_LIGHT) return "Tree seeds need daylight.";
        if (soil.getY() + 2 >= soil.getWorld().getMaxHeight()) return "The sapling needs more vertical room.";
        return null;
    }

    /**
     * Admin decoration: plant a locked tree seed, regardless of season
     * and climate. Return an error, or null on success.
     */
    public String plantDecoration(final Block soil) {
        if (soil.getType() != Material.FARMLAND || placements().isMarked(soil)) return "Plant on empty farmland.";
        final String obstacle = plantingObstacle(soil);
        if (obstacle != null) return obstacle;
        parts.plant(soil, UUID.randomUUID().toString());
        PlacedBlock.at(soil).editTag(tag -> {
                FarmingKeys.LOCKED.setBoolean(tag, true);
                return true;
            });
        return null;
    }

    /**
     * Admin decoration: lock the tree and grow it by one day,
     * regardless of season, climate, water and other supplies. Skip the
     * years between the full size and the first fruit. Return true once
     * the tree is grown and full of fruit.
     */
    public boolean growDecoration(final PlacedBlock placement, final Instant now) {
        final Block soil = placement.block();
        final Part root = parts.find(soil);
        if (root == null || root.kind() != Kind.SOIL || destruction.pending(placement) || !soil.getChunk().isEntitiesLoaded()) return false;
        final int bearingAge = rules.tree().bearingAgeDays();
        final PersistentDataContainer tag = placement.editTag(edit -> {
                FarmingKeys.LOCKED.setBoolean(edit, true);
                final int age = FarmingKeys.AGE.getInt(edit, 0);
                if (age < FIRST_LOG_DAY) {
                    PlantWater.hydrate(edit, now);
                } else if (age >= rules.tree().structuralGrowthDays() && age < bearingAge) {
                    FarmingKeys.AGE.setInt(edit, bearingAge);
                }
                return true;
            });
        final int age = FarmingKeys.AGE.getInt(tag, 0);
        if (age < FIRST_LOG_DAY && soil.getBlockData() instanceof Farmland farmland) {
            sapling.advance(placement, root, farmland, age, now, true, true);
        } else if (age >= FIRST_LOG_DAY && soil.getType() == profile.log()) {
            advanceTree(placement, root, age, null, now, true, true);
        }
        if (!isMature(soil, tag)) return false;
        final TreeSurvey state = new TreeSurvey(parts, profile, parts.find(soil));
        return state.healthy() && fruit.isFull(TreeSite.of(root, profile), state);
    }

    @Override
    public Duration tick(final PlacedBlock placement, final Instant now) {
        final PersistentDataContainer tag = placement.getTag();
        final Instant before = FarmingKeys.GROWTH_START.getInstant(tag);
        final Instant fruitBefore = FarmingKeys.NEXT_FRUIT_ATTEMPT.getInstant(tag);
        advance(placement, now, false);
        refreshCondition(placement, now);
        // Spend saved fruit attempts on the next rotations, like growth days.
        final Instant fruitAfter = FarmingKeys.NEXT_FRUIT_ATTEMPT.getInstant(tag);
        if (fruitAfter.isAfter(fruitBefore) && FruitTimer.due(tag, now)) return Duration.ZERO;
        // Saplings check more often so that they show thirst soon after running dry.
        final Duration normal = FarmingKeys.AGE.getInt(tag, 0) < FIRST_LOG_DAY ? Duration.ofMinutes(1) : Duration.ofMinutes(5);
        return GrowthClock.cooldown(tag, before, now, normal);
    }

    @Override
    public void cheatGrowth(final PlacedBlock placement, final Instant now) {
        if (wateringDays(placement, now) > 0) {
            // Supply water for the forced day only. Other conditions still apply.
            placement.editTag(tag -> {
                    PlantWater.hydrate(tag, now);
                    return true;
                });
        }
        advance(placement, now, true);
    }

    private void advance(final PlacedBlock placement, final Instant now, final boolean forced) {
        final Block soil = placement.block();
        if (!soil.getChunk().isEntitiesLoaded()) return;
        final SeasonCycle.Window current = Farming.seasons().current(now);
        if (current == null) return;
        final PersistentDataContainer tag = placement.getTag();
        final Part root = parts.find(soil);
        if (root == null || root.kind() != Kind.SOIL || FarmingKeys.LOCKED.getBoolean(tag)) return;
        final int age = FarmingKeys.AGE.getInt(tag, 0);
        if (age < FIRST_LOG_DAY && soil.getBlockData() instanceof Farmland farmland) {
            sapling.advance(placement, root, farmland, age, now, forced, false);
        } else if (age >= FIRST_LOG_DAY && soil.getType() == profile.log()) {
            final LeafShedding shedding = rules.tree().shedding();
            if (shedding != null && shedding.active(current.season())) {
                canopy.advanceLeafDrop(root, tag, now, forced, current, !shedding.isBare(current.season()));
            } else {
                advanceTree(placement, root, age, current.season(), now, forced, false);
            }
        } else {
            stats().ended(tag, EndReason.HABITAT);
            destruction.removeSubtree(root, soil);
        }
    }

    public boolean isMature(final Block soil, final PersistentDataContainer tag) {
        return soil.getType() == profile.log() && FarmingKeys.AGE.getInt(tag, 0) >= rules.tree().bearingAgeDays();
    }

    /** A decorative tree ignores the season, which can be null, and catches no disease. */
    private void advanceTree(final PlacedBlock placement, final Part root, final int age, final SeasonWindow season,
                             final Instant now, final boolean forced, final boolean decorative) {
        final Block soil = root.block();
        final PersistentDataContainer tag = placement.getTag();
        final Climate climate = Climate.of(soil);
        final boolean grow = decorative || (rules.tree().canGrow(climate, season) && (forced || GrowthClock.due(tag, now)));
        final boolean ripen = age >= rules.tree().bearingAgeDays()
            && (decorative || (rules.canRipen(climate, season) && (forced || FruitTimer.due(tag, now))));
        final boolean disease = !decorative && TreeDiseases.due(tag, now);
        if (!grow && !ripen && !disease) return;

        TreeSurvey state = new TreeSurvey(parts, profile, root);
        if (state.incomplete) return;
        final Instant since = FarmingKeys.GROWTH_START.getInstant(tag);
        final LeafShedding shedding = rules.tree().shedding();
        if (!decorative && shedding != null && Farming.seasons().endedAfter(since, now, shedding::isBare)) {
            canopy.shedCanopy(state);
            state = new TreeSurvey(parts, profile, parts.find(soil));
            FarmingKeys.GROWTH_START.setInstant(tag, now);
            placement.save();
            if (!forced || !grow || state.incomplete) return;
        }

        final TreeSite site = TreeSite.of(root, profile);
        if (grow) {
            if (!forced && Farming.seasons().endedAfter(since, now, window -> !rules.tree().canGrow(climate, window))) {
                FarmingKeys.GROWTH_START.setInstant(tag, now);
            } else {
                state = advanceWood(site, state, tag, age, now, forced);
            }
        }
        if (ripen && state.healthy()) {
            if (forced) {
                FruitTimer.resetTree(tag, now);
            } else {
                FruitTimer.spendTree(tag, now);
            }
            fruit.produce(site, state, tag, decorative);
        } else if (!grow && !disease) {
            return;
        }
        if (disease) diseases.check(parts.find(soil), state, tag, season, now);
        placement.save();
    }

    private TreeSurvey advanceWood(final TreeSite site, TreeSurvey state, final PersistentDataContainer tag,
                                   final int age, final Instant now, final boolean forced) {
        final Block soil = site.soil();
        final int top = state.logs.stream().mapToInt(log -> log.block().getY()).max().orElse(soil.getY());
        final int crownFloor = soil.getY() + Math.max(1, (top - soil.getY() + 1) / 2);
        // Temporary foliage supports a young trunk. Shed it as the living crown rises.
        if (profile.shape() == Shape.BRANCHING) {
            boolean shed = false;
            for (Part leaf : state.leaves) {
                if (leaf.block().getY() >= crownFloor || parts.find(leaf.block()) == null) continue;
                destruction.removeSubtree(leaf, null);
                shed = true;
            }
            if (shed) state = new TreeSurvey(parts, profile, parts.find(soil));
        }
        if (state.roots.size() < site.growth().roots()) {
            final GrowthStep step = wood.nextRoot(site, TreeWood.rootParents(parts.find(soil), state));
            if (step != null) wood.growRoot(step);
        }
        if (profile.shape() == Shape.ARBOR) {
            canopy.growArbor(site, state);
        } else if (profile.shape() != Shape.BRANCHING) {
            final Part tip = state.trunkTip();
            if (tip != null && state.alive(tip)) canopy.growTipCrown(site, tip);
        } else {
            canopy.growCanopy(site, state, crownFloor, top);
        }

        int nextAge = age;
        if (state.healthy()) {
            final int maturity = rules.tree().bearingAgeDays();
            nextAge = Math.min(age + 1, maturity);
            final int target = rules.tree().targetLogs(nextAge, site.growth().logs());
            if (state.logs.size() < target && TreeWood.logsRemaining(site, tag) > 0) wood.growWood(site, state, tag);
            if (profile.shape() == Shape.ARBOR && top == soil.getY() + site.growth().height()) {
                canopy.growVines(site, state);
            }
            if (age < maturity && nextAge == maturity) FruitTimer.resetTree(tag, now);
        }
        FarmingKeys.AGE.setInt(tag, nextAge);
        FarmingKeys.GROWTH_START.setInstant(tag, forced ? now : GrowthClock.advance(tag, now));
        FarmingKeys.HIBERNATING.remove(tag);
        return state;
    }

    static <T> T choose(final List<T> options) {
        return options.isEmpty() ? null : options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }

    @Override
    public void onLoad(final PlacedBlock placement) {
        destruction.onLoad(placement);
    }

    @Override
    public void onRenderersLoad(final PlacedBlock placement) {
        if (destruction.pending(placement)) return;
        displays.onLoad(placement);
        refreshCondition(placement, Instant.now());
    }

    @Override
    public void refreshCondition(final PlacedBlock root, final Instant now) {
        final Block soil = root.block();
        if (!(soil.getBlockData() instanceof Farmland)) return;
        final boolean thirsty = wateringDays(root, now) > 0
            && PlantWater.timeUntilDry(soil.getBlockData(), root.getTag(), WATERING_DAYS, now).isZero();
        showCondition(root, thirsty ? PlantCondition.THIRSTY : PlantCondition.HEALTHY);
    }

    /** Only seeds and saplings have a display that can show a condition. */
    @Override
    public boolean showCondition(final PlacedBlock root, final PlantCondition condition) {
        if (!(root.block().getBlockData() instanceof Farmland) || FarmingKeys.AGE.getInt(root.getTag(), 0) >= FIRST_LOG_DAY) {
            return false;
        }
        return displays.showSaplingCondition(root, condition);
    }

    /** Seeds and saplings drink while they grow in season, like crops. */
    @Override
    public int wateringDays(final PlacedBlock root, final Instant now) {
        final Block soil = root.block();
        final PersistentDataContainer tag = root.getTag();
        if (!(soil.getBlockData() instanceof Farmland) || FarmingKeys.LOCKED.getBoolean(tag)
            || FarmingKeys.AGE.getInt(tag, 0) >= FIRST_LOG_DAY) {
            return 0;
        }
        final SeasonCycle.Window window = Farming.seasons().current(now);
        return window != null && rules.tree().canGrow(Climate.of(soil), window.season()) ? WATERING_DAYS : 0;
    }

    @Override
    public void onPlayerInteract(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getHand() != EquipmentSlot.HAND || event.useInteractedBlock() == Event.Result.DENY) return;
        if (!destruction.pending(placement)) diseases.treat(event, placement);
    }

    /** Scorch a healthy leaf of this tree. Blight spreads between trees. */
    boolean blight(final Block block) {
        return diseases.blight(block);
    }

    void recordBlight(final Block soil) {
        diseases.recordBlight(soil);
    }

    /**
     * Admin testing: start a disease on the tree or cure it. Return
     * an error, or null on success.
     */
    public String forcePest(final PlacedBlock part, final Pest pest, final boolean cure) {
        final Block soil = part.root();
        final Part root = soil == null ? null : parts.find(soil);
        if (root == null || root.kind() != Kind.SOIL || FarmingKeys.AGE.getInt(placements().getTag(soil), 0) < FIRST_LOG_DAY) {
            return "Only trees with wood catch diseases.";
        }
        final TreeSurvey state = new TreeSurvey(parts, profile, root);
        if (state.incomplete) return "Part of the tree is unloaded.";
        if (cure) {
            diseases.cure(state, true, true);
            return null;
        }
        final boolean done = switch (pest) {
        case BLIGHT -> diseases.blightLeaf(state);
        case BARK_BEETLES -> diseases.infestLog(state);
        default -> false;
        };
        return done ? null : "Nothing could catch " + pest.getKey() + ".";
    }

    @Override
    public void onUnhandledRightClick(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (!destruction.pending(placement)) fruit.onUnhandledRightClick(event, placement);
    }

    @Override
    public void useSegment(final Player player, final PlacedBlock placement, final boolean prune) {
        if (!destruction.pending(placement)) fruit.useSegment(player, placement, prune);
    }

    @Override
    public void onBlockBreak(final BlockBreakEvent event, final PlacedBlock placement) {
        if (destruction.pending(placement)
            || !PlayerBlockAbilityQuery.Action.BUILD.query(event.getPlayer(), placement.block())) {
            event.setCancelled(true);
        }
    }

    @Override
    public void onBlockBreakAllowed(final BlockBreakEvent event, final PlacedBlock placement) {
        final Part cut = parts.find(placement.block());
        if (cut == null) return;
        final Block block = cut.block();
        final boolean locked = GrowthLock.suppressDrops(event, placement);
        // Scorched leaves are not pale oak leaves.
        if (block.getType() == FruitTreeProfile.BLIGHTED_LEAVES) event.setDropItems(false);
        int amount = 0;
        if (cut.kind() == Kind.POD) {
            if (block.getType() == Material.COCOA && event.isDropItems() && event.getPlayer().getGameMode() != GameMode.CREATIVE) {
                amount = cut.fruit();
            }
            event.setDropItems(false);
        }
        final Block soil = placement.root();
        final PlacedBlock root = soil != null ? PlacedBlock.at(soil) : null;
        if (root != null && amount > 0 && !locked) stats().harvested(event.getPlayer(), root, amount);
        if (cut.kind() == Kind.SOIL) stats().dugUp(event.getPlayer(), placement, EndReason.DUG_UP);
        destruction.breakFrom(cut, locked);
        if (amount > 0) fruit.dropFruit(block, amount);
    }

    @Override
    public PlantOverview overview(final PlacedBlock part, final Instant now) {
        return inspection.overview(part, now);
    }

    @Override
    public PlantDebug debug(final PlacedBlock part, final Instant now) {
        return inspection.debug(part, now);
    }

    static boolean isFree(final Block block) {
        return block.isEmpty() && !placements().isMarked(block);
    }

    static BlockPlacements placements() {
        return blockRegistry().getPlacements();
    }
}
