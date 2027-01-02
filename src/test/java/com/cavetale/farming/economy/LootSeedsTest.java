package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.mytems.loot.Loot;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class LootSeedsTest {
    /** Mytems cannot see the tiers, so its loot lists could fall behind. */
    @Test
    public void primeLootCoversTheLootTier() {
        for (PlantVariety variety : PlantVariety.values()) {
            final boolean loot = SeedTier.of(variety) == SeedTier.LOOT;
            final boolean single = variety.getRules() instanceof CropRules rules && !rules.doesRegrow();
            assertEquals(variety.name(), loot && single, Loot.SINGLE_HARVEST.contains(variety.getPlantingItem()));
            assertEquals(variety.name(), loot && !single, Loot.KEEPS_BEARING.contains(variety.getPlantingItem()));
        }
    }
}
