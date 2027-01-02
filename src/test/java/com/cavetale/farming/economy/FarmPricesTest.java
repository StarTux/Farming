package com.cavetale.farming.economy;

import com.cavetale.farming.Climate;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.GrowingSeason;
import com.cavetale.farming.season.SeasonWindow;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class FarmPricesTest {
    /** Shared, because it keeps its simulations. */
    private static final PriceTable TABLE = new PriceTable();

    /** Rules, tiers and the formula must match the shipped prices. */
    @Test
    public void resourceIsCurrent() {
        final Map<PlantVariety, FarmPrice> expected = TABLE.prices();
        assertEquals("Prices are stale. Run mvn -o test -Dtest=PriceReport -Dfarming.prices=true",
                     FarmPrices.serialize(expected), FarmPrices.serialize(FarmPrices.all()));
    }

    @Test
    public void plantingsEarnCoinsAfterSeedAndTreatments() {
        for (PlantVariety variety : PlantVariety.values()) {
            if (SeedTier.of(variety) == SeedTier.LOOT) continue;
            final PriceTable.Entry entry = TABLE.entry(variety);
            final FarmPrice price = entry.price();
            final double profit = ShippingValue.coins(entry.result().items() * price.cropValue()) - price.coinsPerSeed();
            final double cost = PriceTable.careCost(variety, entry.result());
            assertTrue(variety + " earns " + profit + " coins", profit > 0.0);
            assertTrue(variety + " spends " + cost + " of " + profit + " on treatments", cost < profit * 0.5);
        }
    }

    /** Rounding to whole coins must keep the return close to the tier's. */
    @Test
    public void seedsEarnTheirTiersReturn() {
        for (PlantVariety variety : PlantVariety.values()) {
            if (SeedTier.of(variety) == SeedTier.LOOT) continue;
            final PriceTable.Entry entry = TABLE.entry(variety);
            final FarmPrice price = entry.price();
            final double earned = ShippingValue.coins(entry.result().items() * price.cropValue());
            assertEquals(variety.name(), price.tier().coinReturn, earned / price.coinsPerSeed(), 0.15);
        }
    }

    /** Rubies alone buy only starters. Later tiers charge a few on top, which grow with the tier. */
    @Test
    public void everySeedOnSaleCostsRubies() {
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (price == null) continue;
            assertEquals(variety.name(), price.sold(), price.rubies() > 0);
            if (price.tier() != SeedTier.STARTER) assertEquals(variety.name(), price.tier().extraRubies, price.rubies());
        }
        assertEquals("Emerald Coins alone must buy starters", 0, SeedTier.STARTER.extraRubies);
        assertTrue(SeedTier.STEP.extraRubies < SeedTier.GOAL.extraRubies);
        assertTrue(SeedTier.GOAL.extraRubies < SeedTier.TREE.extraRubies);
    }

    /** The seed warns of the care it needs, and harder crops never need less. */
    @Test
    public void difficultyMatchesTheDaysOfCare() {
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (price == null || !price.sold()) continue;
            assertEquals(variety.name(), CareDifficulty.of(TABLE.daysPerWeek(variety)), price.difficulty());
        }
        assertEquals(CareDifficulty.DEMANDING, FarmPrices.of(PlantVariety.ARABICA_COFFEE).difficulty());
        assertEquals(CareDifficulty.VERY_DEMANDING, FarmPrices.of(PlantVariety.GOOSEBERRY).difficulty());
        assertEquals(CareDifficulty.EASY, FarmPrices.of(PlantVariety.HARD_WHEAT).difficulty());
    }

    /** Neither a player without rubies nor one without coins may get stuck. */
    @Test
    public void everyWindowOffersAStarter() {
        for (SeasonWindow window : SeasonWindow.values()) {
            assertTrue(window.name(), SeedAvailability.offered(window, SeedAvailability.AVERAGE_WINDOW_DAYS).stream()
                       .anyMatch(variety -> SeedTier.of(variety) == SeedTier.STARTER));
        }
    }

    @Test
    public void everySeedHasATradablePrice() {
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (SeedTier.of(variety) == SeedTier.LOOT) continue;
            assertNotNull(variety + " has no price", price);
            assertTrue(variety + " costs too many rubies", price.rubies() <= FarmPrices.MAX_STACK);
            assertTrue(variety + " has no valid price in Emerald Coins", price.emeraldCoins() >= 1 && price.emeraldCoins() <= FarmPrices.MAX_STACK);
            assertTrue(variety + " has no bundle", price.bundle() >= 1);
            assertTrue(variety + " is worthless", price.cropValue() > 0);
        }
    }

    /** Every loot crop sells at its price by hand, in Emerald Coins. */
    @Test
    public void lootCropsSellAtTheirHandSetPrice() {
        for (PlantVariety variety : PlantVariety.values()) {
            final boolean loot = SeedTier.of(variety) == SeedTier.LOOT;
            assertEquals(variety.name(), loot, PriceTable.LOOT_COINS.containsKey(variety));
            if (!loot) continue;
            final double value = ShippingValue.all().get(variety.getHarvestItem());
            assertEquals(variety.name(), PriceTable.LOOT_COINS.get(variety), ShippingValue.coins(value), 0.0001);
        }
    }

    @Test
    public void lootIsNeverOffered() {
        for (SeasonWindow window : SeasonWindow.values()) {
            for (PlantVariety variety : SeedAvailability.offered(window, SeedAvailability.AVERAGE_WINDOW_DAYS)) {
                assertFalse(variety + " is loot", SeedTier.of(variety) == SeedTier.LOOT);
            }
        }
    }

    @Test
    public void annualsLeaveTheShopWithoutTimeToHarvest() {
        int checked = 0;
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            final GrowingSeason season = SeedAvailability.growingSeason(variety);
            if (price == null || !price.sold() || season == null || SeedAvailability.keepsGrowth(variety)) continue;
            for (SeasonWindow window : SeasonWindow.values()) {
                if (!plantable(season, window) || plantable(season, window.next())) continue;
                // The last window anywhere, almost over.
                assertFalse(variety + " in " + window, SeedAvailability.offered(window, 0.1).contains(variety));
                checked += 1;
            }
        }
        assertTrue(checked > 10);
    }

    private static boolean plantable(final GrowingSeason season, final SeasonWindow window) {
        for (Climate climate : Climate.values()) {
            if (season.allows(climate, window)) return true;
        }
        return false;
    }
}
