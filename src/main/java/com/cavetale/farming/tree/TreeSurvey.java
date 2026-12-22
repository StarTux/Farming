package com.cavetale.farming.tree;

import com.cavetale.farming.tree.FruitTreeParts.Kind;
import com.cavetale.farming.tree.FruitTreeParts.Part;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import static com.cavetale.farming.crop.CropTick.MINIMUM_SKY_LIGHT;

/**
 * A snapshot of the currently loaded structure. Rebuild after pruning.
 * Diseased parts are listed with the healthy ones and once more on
 * their own. Everything beyond infested wood is starved: it neither
 * counts as daylit nor bears fruit nor grows.
 */
final class TreeSurvey {
    private final FruitTreeParts parts;
    private final FruitTreeProfile profile;
    final List<Part> logs = new ArrayList<>();
    final List<Part> roots = new ArrayList<>();
    final List<Part> leaves = new ArrayList<>();
    final List<Part> vines = new ArrayList<>();
    final List<Part> shoots = new ArrayList<>();
    final List<Part> blighted = new ArrayList<>();
    final List<Part> infested = new ArrayList<>();
    final Set<Block> starved = new HashSet<>();
    boolean incomplete;
    int daylitLeaves;
    int sunlitLeaves;
    int fruit;

    Part trunkTip() {
        return logs.stream().filter(part -> part.kind() == Kind.TRUNK)
            .max(Comparator.comparingInt(part -> part.block().getY())).orElse(null);
    }

    int requiredRoots() {
        return 1 + logs.size() / 12;
    }

    int requiredLeaves() {
        return 1 + logs.size() / 8;
    }

    boolean healthy() {
        return !incomplete && roots.size() >= requiredRoots() && daylitLeaves >= requiredLeaves();
    }

    /** Neither diseased nor beyond infested wood. */
    boolean alive(final Part part) {
        final Material material = part.block().getType();
        return !starved.contains(part.block()) && material != FruitTreeProfile.BLIGHTED_LEAVES && material != profile.infestedLog();
    }

    TreeSurvey(final FruitTreeParts parts, final FruitTreeProfile profile, final Part root) {
        this.parts = parts;
        this.profile = profile;
        surveyChildren(root, false);
    }

    private void surveyChildren(final Part parent, final boolean starving) {
        final FruitTreeParts.Children children = parts.children(parent, false);
        incomplete |= children.incomplete();
        for (Part part : children.parts()) {
            final Material material = part.block().getType();
            if (!profile.matches(part.kind(), material)) continue;
            switch (part.kind()) {
            case TRUNK, BRANCH -> logs.add(part);
            case ROOT -> roots.add(part);
            case VINE_TIP, VINE_BUD, VINE -> vines.add(part);
            case LEAF -> leaves.add(part);
            case TRUNK_SHOOT, BRANCH_SHOOT -> shoots.add(part);
            default -> { }
            }
            if (material == FruitTreeProfile.BLIGHTED_LEAVES) blighted.add(part);
            final boolean infestedLog = material != profile.material(part.kind()) && (part.kind() == Kind.TRUNK || part.kind() == Kind.BRANCH);
            if (infestedLog) infested.add(part);
            if (starving) starved.add(part.block());
            if (!starving && material == profile.leaves() && part.block().getLightFromSky() >= MINIMUM_SKY_LIGHT) {
                daylitLeaves += 1;
            }
            if (!starving && part.kind() == Kind.LEAF && material == profile.leaves()
                && part.block().getRelative(BlockFace.UP).getLightFromSky() == 15) {
                sunlitLeaves += 1;
            }
            if ((part.kind() == Kind.LEAF || part.kind() == Kind.POD || part.kind() == Kind.VINE) && part.fruit() > 0) fruit += 1;
            surveyChildren(part, starving || infestedLog);
        }
    }
}
