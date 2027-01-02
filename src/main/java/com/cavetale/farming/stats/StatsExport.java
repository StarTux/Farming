package com.cavetale.farming.stats;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.economy.FarmPrice;
import com.cavetale.farming.economy.FarmPrices;
import com.cavetale.farming.economy.SeedShop;
import com.cavetale.farming.economy.ShippingValue;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;

/** All statistics but the tests, as a zip file of tables or as a short summary. */
@RequiredArgsConstructor
final class StatsExport {
    private final List<SQLPlant> plants;
    private final List<SQLTrade> trades;
    private final List<SQLPlayerDay> playerDays;
    /** How many plants were left out. */
    private final int tests;

    Set<UUID> players() {
        final Set<UUID> result = new TreeSet<>();
        for (final SQLPlant plant : plants) result.add(plant.getPlanter());
        for (final SQLTrade trade : trades) {
            if (trade.getPlayer() != null) result.add(trade.getPlayer());
        }
        for (final SQLPlayerDay day : playerDays) result.add(day.getPlayer());
        return result;
    }

    List<String> summary() {
        final long ended = plants.stream().filter(plant -> plant.getEnded() != null).count();
        final long harvests = plants.stream().mapToLong(SQLPlant::getHarvests).sum();
        final long items = plants.stream().mapToLong(SQLPlant::getItems).sum();
        final long farmers = plants.stream().map(SQLPlant::getPlanter).distinct().count();
        double earned = 0.0;
        double spent = 0.0;
        long rubies = 0L;
        for (final SQLTrade trade : trades) {
            if (Trade.Kind.SELL.name().equals(trade.getKind())) {
                earned += trade.getCoins();
            } else {
                spent += trade.getCoins();
                rubies += trade.getRubies();
            }
        }
        return List.of("Recorded: " + period(),
                       "Plants: " + plants.size() + " by " + farmers + " farmers, " + (plants.size() - ended) + " still growing, "
                       + tests + " tests left out",
                       "Harvests: " + harvests + " with " + items + " items",
                       "Emerald Coins: " + Math.round(earned) + " earned, " + Math.round(spent) + " spent",
                       "Rubies: " + rubies + " spent");
    }

    /** The first and last day with any player online. */
    private String period() {
        final String first = playerDays.stream().map(SQLPlayerDay::getDay).min(String::compareTo).orElse(null);
        final String last = playerDays.stream().map(SQLPlayerDay::getDay).max(String::compareTo).orElse(null);
        return first == null ? "nothing yet" : first.equals(last) ? first : first + " to " + last;
    }

    /** Write a new file and return its path. */
    Path write(final Path folder, final Map<UUID, String> names, final Instant now) throws IOException {
        Files.createDirectories(folder);
        final String time = now.truncatedTo(ChronoUnit.SECONDS).toString();
        final Path file = folder.resolve("farming-stats-" + time.replace(":", "") + ".zip");
        // A failed export must not look like a finished one.
        final Path part = folder.resolve(file.getFileName() + ".part");
        try (OutputStream out = Files.newOutputStream(part); ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            write(zip, "readme.txt", readme(time));
            write(zip, "plants.csv", plantLines(names));
            write(zip, "trades.csv", tradeLines(names));
            write(zip, "player_days.csv", playerDayLines(names));
            write(zip, "prices.csv", priceLines());
            write(zip, "tool_prices.csv", toolLines());
        }
        return Files.move(part, file);
    }

    private static void write(final ZipOutputStream zip, final String name, final List<String> lines) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        for (final String line : lines) zip.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String csv(final Object... values) {
        final StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.length; i += 1) {
            if (i > 0) result.append(',');
            result.append(cell(values[i]));
        }
        return result.toString();
    }

    private static String cell(final Object value) {
        return switch (value) {
        case null -> "";
        case Date date -> Instant.ofEpochMilli(date.getTime()).truncatedTo(ChronoUnit.SECONDS).toString();
        case Double number -> String.format(Locale.ROOT, "%.4f", number);
        default -> {
            final String text = value.toString();
            yield text.contains(",") || text.contains("\"") ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
        }
        };
    }

    private List<String> plantLines(final Map<UUID, String> names) {
        final List<String> lines = new ArrayList<>();
        lines.add("plant_id,planter,planter_uuid,server,plant,climate,season,planted,first_ripe,first_harvest,last_harvest,harvests,items,"
                  + "items_by_others,times_dry,pests_caught,pests_treated,lost_to_pests,lost_to_season,ended,end_reason");
        for (final SQLPlant it : plants) {
            lines.add(csv(it.getPlantId(), names.get(it.getPlanter()), it.getPlanter(), it.getServer(), it.getPlant(), it.getClimate(),
                          it.getSeason(), it.getPlanted(), it.getFirstRipe(), it.getFirstHarvest(), it.getLastHarvest(), it.getHarvests(),
                          it.getItems(), it.getItemsByOthers(), it.getTimesDry(), it.getPestsCaught(), it.getPestsTreated(),
                          it.getLostToPests(), it.getLostToSeason(), it.getEnded(), it.getEndReason()));
        }
        return lines;
    }

    private List<String> tradeLines(final Map<UUID, String> names) {
        final List<String> lines = new ArrayList<>();
        lines.add("time,server,player,player_uuid,kind,item,amount,rubies,coins");
        for (final SQLTrade it : trades) {
            lines.add(csv(it.getTime(), it.getServer(), it.getPlayer() != null ? names.get(it.getPlayer()) : null, it.getPlayer(),
                          it.getKind(), it.getItem(), it.getAmount(), it.getRubies(), it.getCoins()));
        }
        return lines;
    }

    private List<String> playerDayLines(final Map<UUID, String> names) {
        final List<String> lines = new ArrayList<>();
        lines.add("day,player,player_uuid,minutes,planted,watered,harvests,treatments");
        for (final SQLPlayerDay it : playerDays) {
            lines.add(csv(it.getDay(), names.get(it.getPlayer()), it.getPlayer(), it.getMinutes(), it.getPlanted(), it.getWatered(),
                          it.getHarvests(), it.getTreatments()));
        }
        return lines;
    }

    static List<String> priceLines() {
        final List<String> lines = new ArrayList<>();
        lines.add("plant,seed,tier,difficulty,sold,rubies,coins,bundle,crop_coins,first_harvest_days");
        for (final PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (price == null) continue;
            lines.add(csv(variety.getHarvestItem().getId(), variety.getPlantingItem().getId(), price.tier(), price.difficulty(),
                          price.sold(), price.rubies(), price.emeraldCoins(), price.bundle(), ShippingValue.coins(price.cropValue()),
                          price.firstHarvestDays()));
        }
        return lines;
    }

    static List<String> toolLines() {
        final List<String> lines = new ArrayList<>();
        lines.add("item,trade_in,rubies,coins");
        for (final SeedShop.ToolPrice tool : SeedShop.TOOLS) {
            lines.add(csv(tool.item().getId(), tool.tradeIn() != null ? tool.tradeIn().getId() : null, tool.rubies(), tool.emeraldCoins()));
        }
        return lines;
    }

    private List<String> readme(final String time) {
        return """
            Farming statistics
            Exported: %s
            Period: %s
            Rows: %d plants, %d trades, %d player days
            Left out: %d plants touched in creative mode or by an admin command

            Times are UTC. A day starts at midnight UTC-11, like the farming calendar.
            Empty cells are unknown or have not happened. Names are empty if the server does not know them.
            Statistics are saved once a minute. Numbers recorded during a long database outage or a crash are missing.
            Plants from before the statistics have no row, but work on them counts in player_days.csv.

            plants.csv, one row per plant
              plant            harvest item, see prices.csv for the seed
              server           where it was planted
              climate, season  where and when it was planted, season empty if unknown
              first_ripe       first harvest ready: ripe crop, first tree fruit, glow berry or cuttable seaweed
              harvests, items  times picked, and what dropped. Each fruit picked from a tree is one harvest.
              items_by_others  part of items picked by someone other than the planter
              times_dry        times it used up its water with none left in the soil, not counting plants never watered
              pests_caught     pests and diseases. Crows only count in lost_to_pests.
              pests_treated    treatments by players. Some pests leave on their own.
              lost_to_pests    ripe crops eaten by crows or bugs
              lost_to_season   ripe crops nobody picked before the season ended. Fallen tree fruit is not counted.
              ended            empty while it still grows. This includes plants in places nobody visits.
              end_reason       %s

            trades.csv, one row per purchase from the seed shop, or per payout of a shipping bin and crop
              kind    BUY from the shop, SELL through a bin
              player  buyer, or owner of the bin
              coins   Emerald Coins. The bin pays whole coins and saves the rest for the next payout,
                      so the sum over time is right, but a single row can have a fraction.
              A Golden Watering Can also costs a Watering Can, which is not listed.

            player_days.csv, one row per player and day on all servers together
              minutes     online in survival or adventure mode, on servers with farming, including idle time
              planted, watered, harvests, treatments
                          things done, without tests. A watering counts every plant which got water.

            prices.csv and tool_prices.csv, the prices at the time of the export
              rubies, coins  a starter costs either rubies for one, or coins for a bundle.
                             Other seeds cost both for a bundle
              crop_coins     coins the bin pays for one harvested item, if the seed is sold
            """.formatted(time, period(), plants.size(), trades.size(), playerDays.size(), tests, endReasons()).lines().toList();
    }

    private static String endReasons() {
        final List<String> names = new ArrayList<>();
        for (final EndReason reason : EndReason.values()) names.add(reason.name());
        return String.join(", ", names);
    }
}
