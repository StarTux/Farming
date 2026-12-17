package com.cavetale.farming;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Color;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/**
 * How a plant display shows trouble. The resource pack multiplies the
 * first custom model data color onto the model, which defaults to
 * white. A squashed display makes the leaves look like they hang,
 * which does not depend on telling colors apart.
 */
@Getter
@RequiredArgsConstructor
public enum PlantCondition {
    HEALTHY(null, 1.0f),
    THIRSTY(Color.fromRGB(0xD8CC94), 14.0f / 16.0f),
    SICK(Color.fromRGB(0x8C7050), 13.0f / 16.0f),
    ;

    private final Color color;
    /** Fraction of the full height. */
    private final float heightFactor;

    /** Change the displayed item only if the condition differs. */
    public void apply(final ItemDisplay display) {
        final ItemStack item = display.getItemStack();
        if (item.isEmpty() || this == of(item)) return;
        if (color == null) {
            item.unsetData(DataComponentTypes.CUSTOM_MODEL_DATA);
        } else {
            item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addColor(color).build());
        }
        display.setItemStack(item);
        PlantModel.fit(display);
    }

    public static PlantCondition of(final ItemStack item) {
        final CustomModelData data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data == null || data.colors().isEmpty()) return HEALTHY;
        final Color color = data.colors().getFirst();
        for (final PlantCondition condition : values()) {
            if (color.equals(condition.color)) return condition;
        }
        return HEALTHY;
    }
}
