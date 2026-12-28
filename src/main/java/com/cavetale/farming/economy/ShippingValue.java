package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.mytems.Mytems;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;

/**
 * What the shipping bin pays for crops. Only harvests of seeds sold
 * in the shop have a value. Loot crops wait for prices set by hand.
 */
public final class ShippingValue {
    /**
     * Crop value, in rubies, which pays one Emerald Coin. This is more
     * than a coin counts for in seed prices, so that profits stay modest.
     * The bin never pays rubies, which keeps farming a ruby sink.
     */
    public static final double CROP_VALUE_PER_COIN = 6.0;
    private static Map<Mytems, Double> values;

    private ShippingValue() { }

    /**
     * A payment in whole Emerald Coins. The credit is the crop value
     * left over for the next shipment, less than one coin.
     */
    public record Payment(int emeraldCoins, double credit) { }

    /** The value of one harvested item in rubies, by harvest item. */
    public static synchronized Map<Mytems, Double> all() {
        if (values == null) values = Collections.unmodifiableMap(build(FarmPrices.all()));
        return values;
    }

    static Map<Mytems, Double> build(final Map<PlantVariety, FarmPrice> prices) {
        final Map<Mytems, Double> result = new EnumMap<>(Mytems.class);
        for (Map.Entry<PlantVariety, FarmPrice> entry : prices.entrySet()) {
            if (!entry.getValue().sold()) continue;
            final Mytems harvest = entry.getKey().getHarvestItem();
            if (result.containsKey(harvest)) throw new IllegalStateException("Duplicate harvest item: " + harvest);
            result.put(harvest, entry.getValue().cropValue());
        }
        return result;
    }

    /** The value of an item stack in rubies, or zero if it does not sell. */
    public static double of(final ItemStack item) {
        if (item == null || item.isEmpty()) return 0.0;
        final Mytems mytems = Mytems.forItem(item);
        if (mytems == null) return 0.0;
        final Double value = all().get(mytems);
        return value != null ? value * item.getAmount() : 0.0;
    }

    public static boolean sells(final ItemStack item) {
        return of(item) > 0.0;
    }

    /** Pay a crop value in whole Emerald Coins. */
    public static Payment pay(final double value) {
        if (value <= 0.0) return new Payment(0, 0.0);
        // Guard against rounding errors just below a whole coin.
        final int emeraldCoins = (int) Math.floor(coins(value) + 1e-9);
        return new Payment(emeraldCoins, Math.max(0.0, value - emeraldCoins * CROP_VALUE_PER_COIN));
    }

    /** The exact Emerald Coins a crop value is worth. */
    public static double coins(final double value) {
        return value / CROP_VALUE_PER_COIN;
    }

    /** Emerald Coins with up to two decimals, rounded down to never promise too much. */
    public static String formatCoins(final double value) {
        return BigDecimal.valueOf(coins(value) + 1e-9)
            .setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }

    /**
     * What one harvested item sells for, and how many a crop yields
     * per harvest. Return null if the harvest does not sell.
     */
    public static Component describe(final PlantVariety variety) {
        final FarmPrice price = FarmPrices.of(variety);
        if (price == null || !price.sold()) return null;
        final String amount = variety.getRules() instanceof CropRules rules
            ? ", " + rules.yield().describe() + " per harvest"
            : "";
        return textOfChildren(Mytems.EMERALD_COIN, text(formatCoins(price.cropValue()) + " each" + amount));
    }
}
