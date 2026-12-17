package com.cavetale.farming;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Color;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/**
 * Colors multiplied onto a plant model. The resource pack reads the
 * first custom model data color, which defaults to white.
 */
@Getter
@RequiredArgsConstructor
public enum PlantTint {
    NONE(null),
    THIRSTY(Color.fromRGB(0xD8CC94)),
    SICK(Color.fromRGB(0x8C7050)),
    ;

    private final Color color;

    /** Change the displayed item only if the tint differs. */
    public void apply(final ItemDisplay display) {
        final ItemStack item = display.getItemStack();
        if (item.isEmpty() || this == of(item)) return;
        if (color == null) {
            item.unsetData(DataComponentTypes.CUSTOM_MODEL_DATA);
        } else {
            item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addColor(color).build());
        }
        display.setItemStack(item);
    }

    public static PlantTint of(final ItemStack item) {
        final CustomModelData data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data == null || data.colors().isEmpty()) return NONE;
        final Color color = data.colors().getFirst();
        for (final PlantTint tint : values()) {
            if (color.equals(tint.color)) return tint;
        }
        return null;
    }
}
