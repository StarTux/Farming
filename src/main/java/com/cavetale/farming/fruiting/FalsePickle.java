package com.cavetale.farming.fruiting;

import com.cavetale.farming.PlantLore;
import com.cavetale.farming.crop.CropPests;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.pest.Pest;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Instant;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.FarmingKeys.WITHERING_NEIGHBORS;
import static com.cavetale.farming.PlantLore.key;
import static com.cavetale.farming.inspection.PlantDebug.field;

/**
 * A plague plant. It never withers itself, spreads withering to its
 * neighbors and only bears fruit among withering plants.
 */
public final class FalsePickle implements FruitingRequirement {
    public static final int NEIGHBORS = 3;

    public static int witheringNeighbors(final PersistentDataContainer tag) {
        return WITHERING_NEIGHBORS.getInt(tag, 0);
    }

    @Override
    public boolean collect(final PlacedBlock root, final Instant now, final boolean raining) {
        final int count = CropPests.neighbors(root.block(), 1, crop -> true).stream()
            .mapToInt(other -> CropPests.of(other.getTag()) == Pest.WITHERING ? 1 : 0)
            .sum();
        final PersistentDataContainer tag = root.getTag();
        if (count == witheringNeighbors(tag)) return false;
        WITHERING_NEIGHBORS.setInt(tag, count);
        return true;
    }

    @Override
    public boolean isSatisfied(final PersistentDataContainer tag) {
        return witheringNeighbors(tag) >= NEIGHBORS;
    }

    @Override
    public String craving() {
        return "Longs for sickly company";
    }

    @Override
    public void debug(final PersistentDataContainer tag, final PlantDebug debug) {
        debug.row(field("Withering neighbors", witheringNeighbors(tag) + "/" + NEIGHBORS));
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Never withers, but spreads withering to its neighbors. Bears fruit only with at least "
                       + key(NEIGHBORS + " withering plants") + " next to it.");
    }
}
