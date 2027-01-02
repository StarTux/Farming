package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.pest.Pest;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.item.garden.PlantSpray;
import java.util.EnumMap;
import java.util.Map;

/**
 * The price formula. Turns simulated yields into seed and crop prices.
 * PriceReport writes the result to the farming_prices.json resource.
 */
public final class PriceTable {
    /** Profit a small farm of starter crops makes per real day, in rubies. */
    static final double RUBIES_PER_FARM_DAY = 10.0;
    /** Plots in that farm. */
    static final int STARTER_PLOTS_PER_FARM = 20;
    /** Profit of one starter plot per real day, before tier and difficulty. */
    static final double PROFIT_PER_PLOT_DAY = RUBIES_PER_FARM_DAY / STARTER_PLOTS_PER_FARM;
    /** A planting yields crops worth this many times its seed value. */
    static final double RETURN = 2.5;
    /** Seeds in a bundle, for seeds worth less than the given Emerald Coins. */
    static final int BUNDLE = 4;
    static final double BUNDLE_BELOW_COINS = 5.0;
    /** Daily routine the prices assume, unless a crop needs more. */
    static final double BASIS_HOURS = 2.0;
    /** Fewer days of visits a week are not told apart. */
    static final int MIN_DAYS_PER_WEEK = 4;
    /** Daily routines to simulate, up to a farm left loaded all day. */
    static final double[] ROUTINES = {0.5, 1, 1.5, 2, 3, 4, 6, 8, 12, 24};

    /**
     * Loot crops need care that visits cannot measure: special supplies,
     * timing or slow growth. Their difficulty is set by hand.
     */
    static final Map<PlantVariety, CareDifficulty> LOOT_DIFFICULTY = Map.ofEntries(
        Map.entry(PlantVariety.MIDNIGHT_DRAGONBLOOM, CareDifficulty.VERY_DEMANDING),
        Map.entry(PlantVariety.FALSE_PICKLE, CareDifficulty.VERY_DEMANDING),
        Map.entry(PlantVariety.BLUESHELL_BANANA, CareDifficulty.VERY_DEMANDING),
        Map.entry(PlantVariety.TURBO_COFFEE, CareDifficulty.DEMANDING),
        Map.entry(PlantVariety.CANDY_GRAPE, CareDifficulty.DEMANDING),
        Map.entry(PlantVariety.SUNSET_TEA, CareDifficulty.DEMANDING),
        Map.entry(PlantVariety.GLOOMROT_NETHER_WART, CareDifficulty.DEMANDING),
        Map.entry(PlantVariety.ETHEREAL_CHORUS_FRUIT, CareDifficulty.DEMANDING),
        Map.entry(PlantVariety.SPICY_FIG, CareDifficulty.DEMANDING));

    /**
     * Emerald Coins for one harvested item of each loot crop. Nobody
     * can buy the seeds and harvests never return them, so the finds
     * limit the income. Crops with a single harvest pay a lot for it.
     * Those that keep bearing earn 0.7 to 1.6 coins a day, by effort,
     * where a tree earns one.
     */
    static final Map<PlantVariety, Double> LOOT_COINS = Map.ofEntries(
        // Single harvest
        Map.entry(PlantVariety.INFERNAL_NETHER_WART, 2.0),
        Map.entry(PlantVariety.ASHEN_NETHER_WART, 3.0),
        Map.entry(PlantVariety.GLOWROOT, 3.0),
        Map.entry(PlantVariety.GLOOMROT_NETHER_WART, 4.0),
        Map.entry(PlantVariety.ETHEREAL_CHORUS_FRUIT, 5.0),
        // Keeps bearing
        Map.entry(PlantVariety.BRIGHT_GLOW_BERRY, 1.5),
        Map.entry(PlantVariety.WARPAL_BERRY, 0.75),
        Map.entry(PlantVariety.SPICY_FIG, 2.0),
        Map.entry(PlantVariety.CANDY_GRAPE, 2.0),
        Map.entry(PlantVariety.TURBO_COFFEE, 1.5),
        Map.entry(PlantVariety.SUNSET_TEA, 0.5),
        Map.entry(PlantVariety.MIDNIGHT_DRAGONBLOOM, 1.0),
        Map.entry(PlantVariety.BLUESHELL_BANANA, 0.5),
        Map.entry(PlantVariety.FALSE_PICKLE, 1.0));

    private final Map<PlantVariety, HarvestSimulation.Result[]> results = new EnumMap<>(PlantVariety.class);
    private final Map<PlantVariety, Integer> daysPerWeek = new EnumMap<>(PlantVariety.class);
    private final HarvestSimulation[] sims = new HarvestSimulation[ROUTINES.length];

    /**
     * Coin treatments a plant needs per farming year when nothing
     * prevents the pest. Rough guesses for playtesting. Prices do not
     * compensate them, but they must not eat the profit.
     */
    static final Map<Pest, Double> TREATMENTS_PER_YEAR = Map.of(
        Pest.ROOT_ROT, 1.0,
        Pest.BLIGHT, 1.0,
        Pest.BARK_BEETLES, 0.5);
    static final Map<Pest, Mytems> TREATMENTS = Map.of(
        Pest.ROOT_ROT, Mytems.ROOT_TONIC,
        Pest.BLIGHT, Mytems.BLIGHT_TREATMENT,
        Pest.BARK_BEETLES, Mytems.BARK_SPRAY);

    /** Emerald Coins one use of the shop's treatment costs. */
    static double treatmentCost(final Pest pest) {
        final Mytems item = TREATMENTS.get(pest);
        for (SeedShop.ToolPrice tool : SeedShop.TOOLS) {
            if (tool.item() != item || tool.emeraldCoins() == 0) continue;
            return tool.emeraldCoins() / (double) PlantSpray.uses(item);
        }
        throw new IllegalStateException("Treatment not sold: " + item);
    }

    /** Emerald Coins of treatments over the span of a planting. */
    static double careCost(final PlantVariety variety, final HarvestSimulation.Result result) {
        final double years = result.spanDays() * HarvestSimulation.DAY / HarvestSimulation.YEAR;
        double cost = 0.0;
        for (Pest pest : variety.getPests()) {
            final Double perYear = TREATMENTS_PER_YEAR.get(pest);
            if (perYear != null) cost += perYear * treatmentCost(pest) * years;
        }
        return cost;
    }

    /** A priced variety with the simulation behind it. */
    public record Entry(PlantVariety variety, FarmPrice price, double minHours, double basisHours,
                        HarvestSimulation.Result result, double seedValue, double cropFactor) { }

    /** Simulate one routine on demand. */
    public HarvestSimulation.Result result(final PlantVariety variety, final int routine) {
        final HarvestSimulation.Result[] array = results.computeIfAbsent(variety, v -> new HarvestSimulation.Result[ROUTINES.length]);
        if (array[routine] == null) {
            if (sims[routine] == null) sims[routine] = new HarvestSimulation(ROUTINES[routine]);
            array[routine] = sims[routine].run(variety);
        }
        return array[routine];
    }

    /**
     * The least days a week of visits of BASIS_HOURS which reach a
     * harvest, no matter on which weekday it is planted. The result is 4
     * for 4 or less, and 8 if daily visits are not enough. Trees need
     * water only as saplings and seaweed never, so both are always 4.
     */
    int daysPerWeek(final PlantVariety variety) {
        if (!(variety.getRules() instanceof CropRules)) return MIN_DAYS_PER_WEEK;
        return daysPerWeek.computeIfAbsent(variety, PriceTable::simulateDaysPerWeek);
    }

    private static int simulateDaysPerWeek(final PlantVariety variety) {
        for (int days = 7; days >= MIN_DAYS_PER_WEEK; days -= 1) {
            for (int shift = 0; shift < 7; shift += 1) {
                if (!new HarvestSimulation(BASIS_HOURS, days, shift).run(variety).viable()) return days + 1;
                if (days == 7) break;
            }
        }
        return MIN_DAYS_PER_WEEK;
    }

    static int routine(final double hours) {
        for (int i = 0; i < ROUTINES.length; i += 1) {
            if (ROUTINES[i] == hours) return i;
        }
        throw new IllegalArgumentException("No routine of " + hours + " hours");
    }

    /** Price a variety, or null if no routine reaches a harvest. */
    public Entry entry(final PlantVariety variety) {
        int least = -1;
        for (int i = 0; i < ROUTINES.length && least < 0; i += 1) {
            if (result(variety, i).viable()) least = i;
        }
        if (least < 0) return null;
        int basis = Math.max(least, routine(BASIS_HOURS));
        while (!result(variety, basis).viable()) basis += 1;
        final HarvestSimulation.Result result = result(variety, basis);
        final SeedTier tier = SeedTier.of(variety);
        final CareDifficulty difficulty = LOOT_DIFFICULTY.getOrDefault(variety, CareDifficulty.of(daysPerWeek(variety)));
        final double profitPerDay = PROFIT_PER_PLOT_DAY * tier.profitFactor * difficulty.profitFactor;
        // Net profit per day of span = seed * (RETURN - 1) / span.
        final double value = profitPerDay * result.spanDays() / (RETURN - 1.0);
        final int rubies = Math.max(1, (int) Math.ceil(value - 1e-9));
        // The crop follows the rounded seed value, so rounding keeps its return. Loot crops are priced by hand.
        final double crop = tier == SeedTier.LOOT
            ? LOOT_COINS.get(variety) * ShippingValue.CROP_VALUE_PER_COIN
            : rubies * RETURN / result.items();
        final double factor = crop / rubies;
        final double coinsPerSeed = ShippingValue.coins(rubies * RETURN) / tier.coinReturn;
        final int bundle = coinsPerSeed < BUNDLE_BELOW_COINS ? BUNDLE : 1;
        final int coins = Math.max(1, (int) Math.round(coinsPerSeed * bundle));
        final boolean sold = tier != SeedTier.LOOT;
        final FarmPrice price = new FarmPrice(tier, difficulty, tier == SeedTier.STARTER ? rubies : tier.extraRubies,
                                              sold ? coins : 0, sold ? bundle : 1, round(crop), round(result.firstHarvestDays()));
        return new Entry(variety, price, ROUTINES[least], ROUTINES[basis], result, value, factor);
    }

    /** All prices, in variety order. */
    public Map<PlantVariety, FarmPrice> prices() {
        final Map<PlantVariety, FarmPrice> map = new EnumMap<>(PlantVariety.class);
        for (PlantVariety variety : PlantVariety.values()) {
            final Entry entry = entry(variety);
            if (entry != null) map.put(variety, entry.price());
        }
        return map;
    }

    static double round(final double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
