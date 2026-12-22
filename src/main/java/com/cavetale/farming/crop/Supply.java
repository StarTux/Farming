package com.cavetale.farming.crop;

import com.cavetale.mytems.Mytems;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

/**
 * What a crop drinks. Water comes from the watering can and rain.
 * Nether and End crops are fed an item by hand instead, one item per
 * drink. Either way the soil stores one drink in reserve.
 */
@Getter
@RequiredArgsConstructor
public enum Supply {
    WATER("water", null),
    MAGMA_CREAM("Magma Cream", Material.MAGMA_CREAM),
    POPPED_CHORUS_FRUIT("Popped Chorus Fruit", Material.POPPED_CHORUS_FRUIT);

    private final String displayName;
    private final Material material;

    public boolean isWater() {
        return this == WATER;
    }

    /** A vanilla item which feeds this supply. Mytems never count. */
    public boolean matches(final ItemStack item) {
        return material != null && item != null && item.getType() == material
            && Mytems.forItem(item) == null;
    }

    /** One sentence for seed lore. */
    public String lore(final int days) {
        return isWater()
            ? "Water every " + key(growthTime(days)) + "."
            : "Feed it " + key(displayName) + " every " + key(growthTime(days)) + ".";
    }
}
