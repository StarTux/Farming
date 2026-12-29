package com.cavetale.farming.tree;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.GrowthLock;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.tree.FruitTreeParts.Kind;
import com.cavetale.farming.tree.FruitTreeParts.Part;
import com.cavetale.farming.tree.FruitTreeProfile.Shape;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Cocoa;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.farming.tree.FruitTree.HORIZONTAL;
import static com.cavetale.farming.tree.FruitTree.choose;
import static com.cavetale.farming.tree.FruitTree.isFree;
import static com.cavetale.farming.tree.FruitTree.placements;
import static com.cavetale.farming.tree.FruitTreeParts.FRUIT;

@RequiredArgsConstructor
final class TreeFruit {
    private final FruitTreeParts parts;
    private final FruitTreeProfile profile;
    private final PlantVariety variety;
    private final FruitProductionRules rules;
    private final TreeRenderers displays;
    private final TreeDestruction destruction;

    /** A decorative tree always succeeds and needs no special supplies. */
    void produce(final TreeSite site, final TreeSurvey state, final PersistentDataContainer tag, final boolean decorative) {
        if (!(decorative || variety.getFruiting().isSatisfied(tag)) || state.fruit >= rules.capacity(state.sunlitLeaves)) return;
        final List<FruitSite> sites = fruitSites(site, state);
        if (sites.isEmpty()) return;
        if (!decorative && ThreadLocalRandom.current().nextInt(100) >= fruitChance(sites.size())) return;
        final int amount = profile.shape() == Shape.BANANA ? ThreadLocalRandom.current().nextInt(3, 6) : 1;
        if (placeFruit(choose(sites), amount) && !decorative) {
            variety.getFruiting().consume(tag);
            stats().ripened(tag, Instant.now());
        }
    }

    boolean isFull(final TreeSite site, final TreeSurvey state) {
        return state.fruit >= rules.capacity(state.sunlitLeaves) || availableSites(site, state) == 0;
    }

    int availableSites(final TreeSite site, final TreeSurvey state) {
        return fruitSites(site, state).size();
    }

    void useSegment(final Player player, final PlacedBlock placement, final boolean prune) {
        final Block block = placement.block();
        final Part part = parts.find(block);
        if (part == null || !part.kind().isVine() || !block.getChunk().isEntitiesLoaded()
            || !PlayerBlockAbilityQuery.Action.BUILD.query(player, block)) {
            return;
        }
        if (prune) {
            destruction.removeSubtree(part, null);
        } else if (part.fruit() > 0 && !GrowthLock.isLocked(placement)) {
            placements().editTag(block, tag -> {
                    tag.remove(FRUIT);
                    return true;
                });
            displays.renderVine(block);
            stats().harvested(player, PlacedBlock.at(placement.root()), part.fruit());
            dropFruit(block, part.fruit());
        }
    }

    private record FruitSite(Block block, Part support) { }

    private List<FruitSite> fruitSites(final TreeSite site, final TreeSurvey state) {
        final List<FruitSite> emptySites = new ArrayList<>();
        if (profile.shape() == Shape.ARBOR) {
            for (final Part vine : state.vines) {
                if (vine.kind() == Kind.VINE && vine.fruit() == 0 && state.alive(vine) && vine.block().getChunk().isEntitiesLoaded()) {
                    emptySites.add(new FruitSite(vine.block(), null));
                }
            }
            return emptySites;
        }
        if (profile.fruitOnWood()) {
            final Set<Block> seen = new HashSet<>();
            for (Part wood : state.logs) {
                if (!state.alive(wood)) continue;
                for (BlockFace face : HORIZONTAL) {
                    final Block target = wood.block().getRelative(face);
                    if (site.allows(target) && target.getChunk().isEntitiesLoaded() && isFree(target) && seen.add(target)) {
                        emptySites.add(new FruitSite(target, wood));
                    }
                }
            }
            return emptySites;
        }
        final Block soil = site.soil();
        for (Part leaf : state.leaves) {
            final Block block = leaf.block();
            if (profile.shape() == Shape.PALM && (Math.abs(block.getX() - soil.getX()) > 1 || Math.abs(block.getZ() - soil.getZ()) > 1)) continue;
            if (block.getType() != profile.leaves() || !state.alive(leaf) || !block.getChunk().isEntitiesLoaded()
                || !block.getRelative(BlockFace.DOWN).isEmpty()) {
                continue;
            }
            final Part current = parts.find(block);
            if (current == null || current.kind() != Kind.LEAF || !current.tree().equals(leaf.tree())) continue;
            if (profile.shape() == Shape.BANANA && (current.parent().getY() != block.getY()
                    || Math.abs(block.getX() - soil.getX()) + Math.abs(block.getZ() - soil.getZ()) != 1)) {
                continue;
            }
            if (current.fruit() == 0) emptySites.add(new FruitSite(block, null));
        }
        return emptySites;
    }

    static int fruitChance(final int sites) {
        return sites == 0 ? 0 : Math.min(50, 10 + sites);
    }

    private boolean placeFruit(final FruitSite site, final int amount) {
        final Block block = site.block();
        if (site.support() != null) {
            final Cocoa pod = (Cocoa) Material.COCOA.createBlockData();
            pod.setFacing(block.getFace(site.support().block()));
            pod.setAge(pod.getMaximumAge());
            parts.add(block, site.support(), Kind.POD, 0);
            block.setBlockData(pod, false);
        }
        final PersistentDataContainer saved = placements().editTag(block, tag -> {
                tag.set(FRUIT, PersistentDataType.INTEGER, amount);
                return true;
            });
        if (saved == null) return false;
        if (profile.shape() == Shape.ARBOR) {
            displays.renderVine(block);
        } else if (site.support() == null) {
            displays.reconcileDisplay(placements().findAt(block), variety.getHarvestItem().createItemStack(), false);
        }
        block.getWorld().playSound(displays.fruitLocation(block), Sound.ENTITY_ITEM_PICKUP, SoundCategory.MASTER, 0.4f, 1.4f);
        return true;
    }

    void onUnhandledRightClick(final PlayerInteractEvent event, final PlacedBlock placement) {
        final Block block = placement.block();
        final Material fruitBlock = profile.fruitOnWood() ? Material.COCOA : profile.leaves();
        if (block.getType() != fruitBlock || !block.getChunk().isEntitiesLoaded()) return;
        final int amount = placement.getTag().getOrDefault(FRUIT, PersistentDataType.INTEGER, 0);
        if (amount < 1 || GrowthLock.isLocked(placement) || !PlayerBlockAbilityQuery.Action.BUILD.query(event.getPlayer(), block)) return;
        // An unlocked part has a root.
        final PlacedBlock root = PlacedBlock.at(placement.root());
        if (profile.fruitOnWood()) {
            final Part pod = parts.find(block);
            if (pod == null || pod.kind() != Kind.POD) return;
            stats().harvested(event.getPlayer(), root, amount);
            destruction.removePart(pod, null);
        } else {
            stats().harvested(event.getPlayer(), root, amount);
            placements().editTag(block, writable -> {
                    writable.remove(FRUIT);
                    return true;
                });
            displays.reconcileDisplay(placement, null, false);
        }
        dropFruit(block, amount);
        event.setCancelled(true);
    }

    void dropFruit(final Block block, final int amount) {
        final Location drop = displays.fruitLocation(block).subtract(0.0, 0.15, 0.0);
        block.getWorld().dropItem(drop, variety.getHarvestItem().createItemStack(amount),
                                  item -> item.setVelocity(new Vector()));
        block.getWorld().playSound(drop, Sound.ENTITY_SNIFFER_DROP_SEED, SoundCategory.MASTER, 0.8f, 1.1f);
        block.getWorld().playSound(drop, Sound.BLOCK_LEAF_LITTER_FALL, SoundCategory.MASTER, 0.35f, 1.0f);
    }
}
