package com.cavetale.farming;

import org.junit.Assert;
import org.junit.Test;

public final class PlantingItemTest {
    /** Gooseberry seeds ran off a typical screen at 29 lines and fit at 26. */
    static final int MAX_LORE_LINES = 26;

    @Test
    public void seedLoreFitsOnScreen() {
        for (PlantVariety variety : PlantVariety.values()) {
            final int lines = PlantingItem.lore(variety).size();
            Assert.assertTrue(variety + " has " + lines + " lines", lines <= MAX_LORE_LINES);
        }
    }
}
