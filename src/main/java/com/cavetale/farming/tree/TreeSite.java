package com.cavetale.farming.tree;

import com.cavetale.farming.tree.FruitTreeParts.Part;
import com.cavetale.mytems.block.PlacedBlock;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import static com.cavetale.farming.tree.FruitTreeParts.key;
import static com.cavetale.farming.tree.FruitTreeParts.loaded;

/**
 * Dimensions stay fixed while this root is loaded. Like vanilla trees,
 * growth ignores claims. Only planting checks build permission.
 */
record TreeSite(Block soil, String tree, FruitTreeGrowth growth) {
    /** Planting permissions which older trees saved. No longer used. */
    private static final NamespacedKey LEGACY_DENIED = key("orchard_denied");

    static TreeSite of(final Part root, final FruitTreeProfile profile) {
        final PlacedBlock placement = PlacedBlock.at(root.block());
        return placement.getCustomData(TreeSite.class, () -> {
                placement.editTag(tag -> {
                        if (!tag.has(LEGACY_DENIED)) return false;
                        tag.remove(LEGACY_DENIED);
                        return true;
                    });
                return new TreeSite(root.block(), root.tree(), FruitTreeGrowth.of(root.tree(), profile));
            });
    }

    boolean allows(final Block block) {
        return growth.contains(soil, block) && loaded(block)
            && block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight();
    }
}
