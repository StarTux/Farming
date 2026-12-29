package com.cavetale.farming.tree;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.crop.PlantWater;
import com.cavetale.farming.pest.Pest;
import com.cavetale.farming.season.Season;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.tree.FruitTreeParts.Kind;
import com.cavetale.farming.tree.FruitTreeParts.Part;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.farming.tree.FruitTree.choose;
import static com.cavetale.farming.tree.FruitTree.placements;
import static com.cavetale.farming.tree.TreeGrowthRules.FIRST_LOG_DAY;

/**
 * Blight and bark beetles. A loaded tree checks once per growth day
 * of real time outside of leaf shedding. The disease lives in the
 * block materials, so it survives unloading without extra data.
 * Rates are first estimates for playtesting.
 *
 * Blight starts in the rain and scorches single leaves, which spread
 * it to leaves nearby, even of other trees. Cutting a scorched leaf
 * removes it. Shedding drops scorched leaves with the others.
 *
 * Bark beetles fly in late spring and summer. Bigger trees attract
 * more of them. They eat their way through the wood and fly on to
 * trees of the same variety. Cutting the infested wood removes them,
 * along with everything it carries.
 */
@RequiredArgsConstructor
final class TreeDiseases {
    /** Per check while it rains on the tree. */
    static final double BLIGHT_CHANCE = 0.003;
    static final double BLIGHT_SPREAD_RAIN = 0.3;
    static final double BLIGHT_SPREAD_DRY = 0.05;
    static final int BLIGHT_REACH = 2;
    private static final int BLIGHT_SPREAD_TRIES = 8;
    /** Per healthy log and check during the flight season. */
    static final double BEETLE_CHANCE = 0.00003;
    static final double BEETLE_GNAW_CHANCE = 0.05;
    static final double BEETLE_FLIGHT_CHANCE = 0.02;
    static final int BEETLE_RANGE = 16;

    private final FruitTree tree;
    private final FruitTreeParts parts;
    private final FruitTreeProfile profile;

    static boolean due(final PersistentDataContainer tag, final Instant now) {
        return !FarmingKeys.PEST_CHECK.has(tag)
            || Duration.between(FarmingKeys.PEST_CHECK.getInstant(tag), now).compareTo(GrowthClock.DAY) >= 0;
    }

    static boolean flightSeason(final SeasonWindow season) {
        return season == SeasonWindow.LATE_SPRING || season.getSeason() == Season.SUMMER;
    }

    /** The daily check of a tree with wood. The caller saves the tag. */
    void check(final Part root, final TreeSurvey state, final PersistentDataContainer tag, final SeasonWindow season,
               final Instant now) {
        FarmingKeys.PEST_CHECK.setInstant(tag, now);
        final boolean raining = isRaining(root.block());
        if (!state.blighted.isEmpty()) {
            if (roll(raining ? BLIGHT_SPREAD_RAIN : BLIGHT_SPREAD_DRY)) spreadBlight(choose(state.blighted).block());
        } else if (raining && roll(BLIGHT_CHANCE)) {
            if (blightLeaf(state)) stats().caughtPest(tag);
        }
        if (!flightSeason(season)) return;
        if (!state.infested.isEmpty()) {
            if (roll(BEETLE_GNAW_CHANCE)) gnaw(state);
            if (roll(BEETLE_FLIGHT_CHANCE)) fly(root);
        } else if (roll(BEETLE_CHANCE * healthyLogs(state).size())) {
            if (infestLog(state)) stats().caughtPest(tag);
        }
    }

    private static boolean roll(final double chance) {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    /** Rain falling on the top of the tree. */
    private static boolean isRaining(final Block soil) {
        if (!soil.getWorld().hasStorm()) return false;
        return PlantWater.isRaining(soil.getWorld().getHighestBlockAt(soil.getLocation()), null);
    }

    /** Scorch a random healthy leaf without fruit. */
    boolean blightLeaf(final TreeSurvey state) {
        final List<Part> options = new ArrayList<>();
        for (Part leaf : state.leaves) {
            if (leaf.block().getType() == profile.leaves() && leaf.fruit() == 0) options.add(leaf);
        }
        final Part leaf = choose(options);
        return leaf != null && blight(leaf.block());
    }

    /** Scorch a healthy leaf of this tree. */
    boolean blight(final Block block) {
        final Part part = parts.find(block);
        if (part == null || part.kind() != Kind.LEAF || part.fruit() > 0 || block.getType() != profile.leaves()) return false;
        final Leaves data = (Leaves) FruitTreeProfile.BLIGHTED_LEAVES.createBlockData();
        data.setPersistent(true);
        block.setBlockData(data, false);
        return true;
    }

    /** Spread to a leaf nearby, which may belong to another fruit tree. */
    private void spreadBlight(final Block from) {
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < BLIGHT_SPREAD_TRIES; i += 1) {
            final Block target = from.getRelative(random.nextInt(-BLIGHT_REACH, BLIGHT_REACH + 1),
                                                  random.nextInt(-BLIGHT_REACH, BLIGHT_REACH + 1),
                                                  random.nextInt(-BLIGHT_REACH, BLIGHT_REACH + 1));
            if (!FruitTreeParts.loaded(target)) continue;
            final PlacedBlock placement = placements().findAt(target);
            if (placement != null && placement.type().behavior() instanceof FruitTree other && other.blight(target)) {
                other.recordBlight(placement.root());
                return;
            }
        }
    }

    private static List<Part> healthyLogs(final TreeSurvey state) {
        final List<Part> result = new ArrayList<>();
        for (Part log : state.logs) {
            if (state.alive(log)) result.add(log);
        }
        return result;
    }

    /** Infest a random healthy log. The soil log is never infested, or the tree would die. */
    boolean infestLog(final TreeSurvey state) {
        final Part log = choose(healthyLogs(state));
        return log != null && infest(log);
    }

    private boolean infest(final Part log) {
        final Block block = log.block();
        if ((log.kind() != Kind.TRUNK && log.kind() != Kind.BRANCH) || block.getType() != profile.log()) return false;
        final BlockData data = profile.infestedLog().createBlockData();
        if (block.getBlockData() instanceof Orientable old && data instanceof Orientable stripped) stripped.setAxis(old.getAxis());
        block.setBlockData(data, false);
        return true;
    }

    /** Eat into the next log, toward the trunk or along the branch. */
    private void gnaw(final TreeSurvey state) {
        final Part from = choose(state.infested);
        final List<Part> options = new ArrayList<>();
        final Part parent = from.parent() != null ? parts.find(from.parent()) : null;
        if (parent != null) options.add(parent);
        options.addAll(parts.children(from, false).parts());
        options.removeIf(part -> part.block().getType() != profile.log() || (part.kind() != Kind.TRUNK && part.kind() != Kind.BRANCH));
        final Part next = choose(options);
        if (next != null) infest(next);
    }

    /** Fly to another tree of the same variety nearby. */
    private void fly(final Part root) {
        final Location center = root.block().getLocation().add(0.5, 0.5, 0.5);
        final List<Block> others = new ArrayList<>(placements().nearbyRoots(tree, center, BEETLE_RANGE));
        others.remove(root.block());
        final Block other = choose(others);
        if (other == null || other.getType() != profile.log()) return;
        final PlacedBlock placement = PlacedBlock.at(other);
        if (placement == null || FarmingKeys.LOCKED.getBoolean(placement.getTag())
            || FarmingKeys.AGE.getInt(placement.getTag(), 0) < FIRST_LOG_DAY) {
            return;
        }
        final Part otherRoot = parts.find(other);
        if (otherRoot == null || otherRoot.kind() != Kind.SOIL) return;
        final TreeSurvey state = new TreeSurvey(parts, profile, otherRoot);
        if (state.incomplete) return;
        final boolean healthy = state.infested.isEmpty();
        if (infestLog(state) && healthy) stats().caughtPest(placement.getTag());
    }

    /** Count the first scorched leaf on a tree, which may have caught it from another. */
    void recordBlight(final Block soil) {
        final Part root = soil == null ? null : parts.find(soil);
        if (root == null || root.kind() != Kind.SOIL) return;
        final TreeSurvey state = new TreeSurvey(parts, profile, root);
        if (!state.incomplete && state.blighted.size() == 1) stats().caughtPest(placements().getTag(soil));
    }

    /** Restore the diseased parts. Return what was cured. */
    List<Pest> cure(final TreeSurvey state, final boolean blight, final boolean beetles) {
        final List<Pest> result = new ArrayList<>();
        if (blight && !state.blighted.isEmpty()) {
            for (Part leaf : state.blighted) {
                final Leaves data = (Leaves) profile.leaves().createBlockData();
                data.setPersistent(true);
                leaf.block().setBlockData(data, false);
            }
            result.add(Pest.BLIGHT);
        }
        if (beetles && !state.infested.isEmpty()) {
            for (Part log : state.infested) {
                final BlockData data = profile.log().createBlockData();
                if (log.block().getBlockData() instanceof Orientable old && data instanceof Orientable healthy) healthy.setAxis(old.getAxis());
                log.block().setBlockData(data, false);
            }
            result.add(Pest.BARK_BEETLES);
        }
        return result;
    }

    /** Treat the whole tree from any of its parts. Return true if the event was handled. */
    boolean treat(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return false;
        final ItemStack item = event.getItem();
        final Mytems mytems = item == null ? null : Mytems.forItem(item);
        if (mytems != Mytems.BLIGHT_TREATMENT && mytems != Mytems.BARK_SPRAY) return false;
        event.setCancelled(true);
        final Player player = event.getPlayer();
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, placement.block())) return true;
        final Block soil = placement.root();
        final Part root = soil == null ? null : parts.find(soil);
        final TreeSurvey state = root == null || root.kind() != Kind.SOIL ? null : new TreeSurvey(parts, profile, root);
        final List<Pest> cured = state == null || state.incomplete ? List.of()
            : cure(state, mytems == Mytems.BLIGHT_TREATMENT, mytems == Mytems.BARK_SPRAY);
        if (cured.isEmpty()) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.6f, 0.7f);
            return true;
        }
        stats().treated(player, PlacedBlock.at(soil));
        final Location location = event.getClickedBlock().getLocation().add(0.5, 0.5, 0.5);
        location.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, location, 12, 0.5, 0.5, 0.5, 0.0);
        location.getWorld().playSound(location, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.5f, 1.4f);
        if (player.getGameMode() != GameMode.CREATIVE) player.damageItemStack(EquipmentSlot.HAND, 1);
        return true;
    }
}
