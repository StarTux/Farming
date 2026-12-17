package com.cavetale.farming;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.Locale;
import org.bukkit.inventory.ItemStack;

/**
 * Damage baked into the texture of a crop model. The resource pack
 * generates each variant from the crop's own textures and selects it
 * by the first custom model data string.
 */
public enum PlantVariant {
    NORMAL,
    /** White mildew speckles. */
    MILDEW,
    /** Small holes eaten into the leaves. */
    CHEWED,
    /** Bites taken from the top and edges. */
    NIBBLED,
    ;

    /** The custom model data string, or null for the normal model. */
    public String getKey() {
        return this == NORMAL ? null : name().toLowerCase(Locale.ROOT);
    }

    public static PlantVariant of(final ItemStack item) {
        final CustomModelData data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data == null || data.strings().isEmpty()) return NORMAL;
        final String key = data.strings().getFirst();
        for (final PlantVariant variant : values()) {
            if (key.equals(variant.getKey())) return variant;
        }
        return NORMAL;
    }
}
