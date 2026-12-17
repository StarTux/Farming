package com.cavetale.farming.pest;

import com.cavetale.farming.PlantVariant;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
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
    public void testOnlyGroundCropsCatchPests() {
        // Trees, vines and seaweed do not check for pests yet. Keep their groups free of them.
        for (final PlantVariety variety : PlantVariety.values()) {
            if (!(variety.getRules() instanceof CropRules)) {
                assertTrue(variety + " has pests", variety.getPests().isEmpty());
            }
        }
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
