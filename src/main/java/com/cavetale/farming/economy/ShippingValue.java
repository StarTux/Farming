package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.mytems.Mytems;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.inventory.ItemStack;

/**
 * What the shipping bin pays for crops. Only harvests of seeds sold
 * in the shop have a value. Loot crops wait for prices set by hand.
 */
public final class ShippingValue {
    /** Share of a shipment's value paid in Emerald Coins. */
    public static final double EMERALD_COIN_SHARE = 0.1;
    private static Map<Mytems, Double> values;

    private ShippingValue() { }

    /**
     * A payment in whole rubies and Emerald Coins. The credit is the
     * fraction of a ruby left over for the next shipment.
     */
    public record Payment(int rubies, int emeraldCoins, double credit) {
        public boolean isEmpty() {
            return rubies == 0 && emeraldCoins == 0;
        }
    }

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

    /**
     * Pay a value in rubies. A share goes to whole Emerald Coins and
     * the rest to whole rubies.
     */
    public static Payment pay(final double value) {
        if (value <= 0.0) return new Payment(0, 0, 0.0);
        final int emeraldCoins = (int) Math.floor(value * EMERALD_COIN_SHARE / FarmPrices.EMERALD_COIN_RUBIES);
        final double rest = value - emeraldCoins * FarmPrices.EMERALD_COIN_RUBIES;
        // Guard against rounding errors just below a whole ruby.
        final int rubies = (int) Math.floor(rest + 1e-9);
        return new Payment(rubies, emeraldCoins, Math.max(0.0, rest - rubies));
    }
}
