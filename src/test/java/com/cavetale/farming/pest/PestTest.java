package com.cavetale.farming.pest;

import com.cavetale.farming.PlantVariant;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.tree.FruitTreeRules;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class PestTest {
    @Test
    public void testFalsePickleSpreadsWitheringWithoutCatchingIt() {
        assertFalse(PlantVariety.FALSE_PICKLE.getPests().contains(Pest.WITHERING));
        assertTrue(PlantVariety.FALSE_PICKLE.getPests().contains(Pest.BUGS));
        assertTrue(PlantVariety.GARDEN_CUCUMBER.getPests().contains(Pest.WITHERING));
    }

    @Test
    public void testOnlyGroundCropsAndTreesCatchPests() {
        // Other plants never run a pest check, so their lore would warn of pests which never come.
        final Set<Pest> treePests = EnumSet.of(Pest.BLIGHT, Pest.BARK_BEETLES);
        for (final PlantVariety variety : PlantVariety.values()) {
            if (variety.getRules() instanceof FruitTreeRules) {
                assertEquals(variety.name(), treePests, variety.getPests());
            } else if (!(variety.getRules() instanceof CropRules)) {
                assertTrue(variety + " has pests", variety.getPests().isEmpty());
            } else {
                assertTrue(variety + " has tree pests", Collections.disjoint(treePests, variety.getPests()));
            }
        }
    }

    @Test
    public void testDragonbloomIsImmune() {
        // Its seed lore says so.
        assertTrue(PlantVariety.MIDNIGHT_DRAGONBLOOM.getPests().isEmpty());
    }

    @Test
    public void testKeysRoundTrip() {
        for (final Pest pest : Pest.values()) {
            assertEquals(pest, Pest.ofKey(pest.getKey()));
        }
        assertNull(Pest.ofKey("unknown"));
        assertNull(PlantVariant.NORMAL.getKey());
        assertEquals("mildew", PlantVariant.MILDEW.getKey());
    }
}
