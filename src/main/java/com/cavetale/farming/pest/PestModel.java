package com.cavetale.farming.pest;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/**
 * Resource-pack models for pest markers and weeds. Until their
 * textures exist, the pack shows the fallback model. The bug marker
 * shares the model of the Bug item.
 */
@Getter
@RequiredArgsConstructor
public enum PestModel {
    BUG("mytems:item/bug", false),
    BURROW("minecraft:block/coarse_dirt", false),
    WEED_0("minecraft:block/short_dry_grass", true),
    WEED_1("minecraft:block/tall_dry_grass", true),
    WEED_2("minecraft:block/dead_bush", true),
    ;

    private final String fallbackModel;
    /** Cross models share the tinted plant template once textured. */
    private final boolean cross;

    public String getAssetKey() {
        return "farming_" + name().toLowerCase(Locale.ROOT);
    }

    public NamespacedKey getNamespacedKey() {
        return NamespacedKey.fromString("mytems:" + getAssetKey());
    }

    public boolean isModelOf(final ItemStack item) {
        final Key key = item.getData(DataComponentTypes.ITEM_MODEL);
        return key != null && key.asString().equals(getNamespacedKey().asString());
    }

    public static PestModel of(final ItemDisplay display) {
        final ItemStack item = display.getItemStack();
        for (final PestModel model : values()) {
            if (model.isModelOf(item)) return model;
        }
        return null;
    }
}
