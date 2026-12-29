package com.cavetale.farming.stats;

import com.cavetale.farming.PlantVariety;
import com.winthier.sql.SQLDatabase;
import com.winthier.sql.SQLRow;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class StatsExportTest {
    private static final Instant NOW = Instant.parse("2027-01-05T12:30:00Z");
    private static final UUID FARMER = new UUID(0L, 1L);
    private static final UUID STRANGER = new UUID(0L, 2L);
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private static StatsExport export() {
        final SQLPlant plant = new SQLPlant();
        plant.setPlantId(new UUID(0L, 9L));
        plant.setPlanter(FARMER);
        plant.setServer("eins");
        plant.setPlant("imperator_carrot");
        plant.setClimate("TEMPERATE");
        plant.setPlanted(Date.from(NOW));
        plant.setHarvests(1);
        plant.setItems(4);
        final SQLTrade buy = trade(FARMER, Trade.Kind.BUY, 2, 1.0);
        final SQLTrade sell = trade(null, Trade.Kind.SELL, 0, 2.25);
        final SQLPlayerDay day = new SQLPlayerDay();
        day.setPlayer(STRANGER);
        day.setDay("2027-01-05");
        day.setMinutes(30);
        return new StatsExport(List.of(plant), List.of(buy, sell), List.of(day), 3);
    }

    private static SQLTrade trade(final UUID player, final Trade.Kind kind, final int rubies, final double coins) {
        final SQLTrade trade = new SQLTrade();
        trade.setTime(Date.from(NOW));
        trade.setServer("eins");
        trade.setPlayer(player);
        trade.setKind(kind.name());
        trade.setItem("imperator_carrot");
        trade.setAmount(4);
        trade.setRubies(rubies);
        trade.setCoins(coins);
        return trade;
    }

    private static List<String> read(final ZipFile zip, final String name) throws IOException {
        return new String(zip.getInputStream(zip.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    }

    @Test
    public void zipHoldsAllTables() throws IOException {
        final StatsExport export = export();
        assertEquals(Set.of(FARMER, STRANGER), export.players());
        final Path file = export.write(folder.getRoot().toPath().resolve("exports"), Map.of(FARMER, "Farmer"), NOW);
        assertEquals("farming-stats-2027-01-05T123000Z.zip", file.getFileName().toString());
        try (ZipFile zip = new ZipFile(file.toFile())) {
            assertEquals(new UUID(0L, 9L) + ",Farmer," + FARMER + ",eins,imperator_carrot,TEMPERATE,,2027-01-05T12:30:00Z,,,,1,4,0,0,0,0,0,0,,",
                         read(zip, "plants.csv").get(1));
            final List<String> trades = read(zip, "trades.csv");
            assertEquals("2027-01-05T12:30:00Z,eins,Farmer," + FARMER + ",BUY,imperator_carrot,4,2,1.0000", trades.get(1));
            assertEquals("2027-01-05T12:30:00Z,eins,,,SELL,imperator_carrot,4,0,2.2500", trades.get(2));
            assertEquals("2027-01-05,," + STRANGER + ",30,0,0,0,0", read(zip, "player_days.csv").get(1));
            assertTrue(String.join("\n", read(zip, "readme.txt")).contains("Left out: 3 plants"));
            for (final String table : List.of("plants.csv", "trades.csv", "player_days.csv", "prices.csv", "tool_prices.csv")) {
                final List<String> lines = read(zip, table);
                for (final String line : lines) assertEquals(table, lines.getFirst().split(",", -1).length, line.split(",", -1).length);
            }
        }
    }

    @Test
    public void summaryAddsUp() {
        assertEquals(List.of("Recorded: 2027-01-05",
                             "Plants: 1 by 1 farmers, 1 still growing, 3 tests left out",
                             "Harvests: 1 with 4 items",
                             "Emerald Coins: 2 earned, 1 spent",
                             "Rubies: 2 spent"),
                     export().summary());
    }

    @Test
    public void namesFitTheirColumns() {
        for (final PlantVariety variety : PlantVariety.values()) {
            assertTrue(variety.getPlantingItem().getId().length() <= 40);
            assertTrue(variety.getHarvestItem().getId().length() <= 40);
        }
    }

    @Test
    public void tablesCanBeCreated() {
        for (final Class<? extends SQLRow> row : SQLStatsStore.TABLES) {
            assertTrue(SQLDatabase.testTableCreation(row).startsWith("CREATE TABLE"));
        }
    }
}
