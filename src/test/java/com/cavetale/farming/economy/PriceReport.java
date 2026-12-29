package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.SeasonWindow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.Assume;
import org.junit.Test;
import static com.cavetale.farming.economy.PriceTable.ROUTINES;

/**
 * Regenerate prices after changing rules, tiers or the formula in
 * PriceTable. Run with
 * {@code mvn -o test -Dtest=PriceReport -Dfarming.prices=true}.
 *
 * It writes the farming_prices.json resource, which the plugin reads,
 * and docs/farming-prices.csv and docs/farming-hours.csv for review.
 */
public final class PriceReport {
    static final Path RESOURCE = Path.of("src", "main", "resources", FarmPrices.RESOURCE);

    @Test
    public void write() throws IOException {
        Assume.assumeTrue(Boolean.getBoolean("farming.prices"));
        final PriceTable table = new PriceTable();
        final Map<PlantVariety, FarmPrice> prices = new EnumMap<>(PlantVariety.class);
        final List<String> lines = new ArrayList<>();
        lines.add("variety,tier,difficulty,days_per_week,min_hours,basis_hours,first_harvest_days,span_days,items,"
                  + "seed_value,seed_rubies,seed_emerald_coins,seed_bundle,seed_return,crop_factor,crop_value,crop_coins,"
                  + "coins_per_day,coins_per_day_1h,coins_per_day_3h,care_cost,note");
        final int oneHour = PriceTable.routine(1.0);
        final int threeHours = PriceTable.routine(3.0);
        for (PlantVariety variety : PlantVariety.values()) {
            final PriceTable.Entry entry = table.entry(variety);
            if (entry == null) {
                lines.add(String.join(",", variety.name(), SeedTier.of(variety).name(), "", "", "", "", "", "", "", "", "", "", "", "",
                                      "", "", "", "", "", "", "", "no harvest at any routine"));
                continue;
            }
            final FarmPrice price = entry.price();
            prices.put(variety, price);
            final HarvestSimulation.Result result = entry.result();
            final double cropCoins = ShippingValue.coins(price.cropValue());
            lines.add(String.join(",", variety.name(), price.tier().name(), price.difficulty().name(),
                                  Integer.toString(table.daysPerWeek(variety)),
                                  fmt(entry.minHours()), fmt(entry.basisHours()),
                                  fmt(result.firstHarvestDays()), fmt(result.spanDays()), fmt(result.items()),
                                  fmt(entry.seedValue()), price.rubies() > 0 ? Integer.toString(price.rubies()) : "",
                                  price.sold() ? Integer.toString(price.emeraldCoins()) : "",
                                  price.sold() ? Integer.toString(price.bundle()) : "",
                                  price.sold() ? fmt(result.items() * cropCoins / price.coinsPerSeed()) : "",
                                  String.format(Locale.ROOT, "%.4f", entry.cropFactor()), fmt(price.cropValue()),
                                  String.format(Locale.ROOT, "%.4f", cropCoins),
                                  coinsPerDay(result, price.coinsPerSeed(), cropCoins),
                                  coinsPerDay(table.result(variety, oneHour), price.coinsPerSeed(), cropCoins),
                                  coinsPerDay(table.result(variety, threeHours), price.coinsPerSeed(), cropCoins),
                                  fmt(PriceTable.careCost(variety, result)),
                                  price.sold() ? result.note() : "placeholder, set by hand"));
        }
        Files.writeString(RESOURCE, FarmPrices.serialize(prices));
        Files.write(Path.of("docs", "farming-prices.csv"), lines);
    }

    /**
     * Items per planting for each daily routine, and the least hours
     * a day for a first harvest and for half and 90% of the yield of a
     * farm loaded all day. Writes docs/farming-hours.csv.
     */
    @Test
    public void hours() throws IOException {
        Assume.assumeTrue(Boolean.getBoolean("farming.prices"));
        final PriceTable table = new PriceTable();
        final List<String> lines = new ArrayList<>();
        final StringBuilder header = new StringBuilder("variety,tier,min_hours,hours_50,hours_90");
        for (double hours : ROUTINES) header.append(",items_").append(fmt(hours)).append('h');
        lines.add(header.toString());
        for (PlantVariety variety : PlantVariety.values()) {
            final double[] items = new double[ROUTINES.length];
            for (int i = 0; i < ROUTINES.length; i += 1) items[i] = table.result(variety, i).items();
            final double max = items[items.length - 1];
            final StringBuilder line = new StringBuilder(variety.name()).append(',').append(SeedTier.of(variety).name());
            line.append(',').append(leastHours(items, Math.min(1e-9, max)));
            line.append(',').append(leastHours(items, max * 0.5));
            line.append(',').append(leastHours(items, max * 0.9));
            for (double it : items) line.append(',').append(fmt(it));
            lines.add(line.toString());
        }
        Files.write(Path.of("docs", "farming-hours.csv"), lines);
    }

    private static String leastHours(final double[] items, final double target) {
        if (target <= 0 && items[items.length - 1] <= 0) return "";
        for (int i = 0; i < items.length; i += 1) {
            if (items[i] > 0 && items[i] >= target) return fmt(ROUTINES[i]);
        }
        return "";
    }

    /** Print which seeds the shop offers at the start of each window. */
    @Test
    public void availability() {
        Assume.assumeTrue(Boolean.getBoolean("farming.prices"));
        for (SeasonWindow window : SeasonWindow.values()) {
            final Map<SeedTier, List<String>> offered = new EnumMap<>(SeedTier.class);
            for (PlantVariety variety : SeedAvailability.offered(window, SeedAvailability.AVERAGE_WINDOW_DAYS)) {
                offered.computeIfAbsent(SeedTier.of(variety), t -> new ArrayList<>()).add(variety.name());
            }
            System.out.println("SHOP " + window + " " + offered);
        }
    }

    /** Emerald Coins earned per day of span for a routine, less the coins in the seed price. */
    private static String coinsPerDay(final HarvestSimulation.Result result, final double seed, final double crop) {
        if (!result.viable()) return fmt(-seed / Math.max(1.0, result.spanDays()));
        return fmt((result.items() * crop - seed) / result.spanDays());
    }

    private static String fmt(final double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
