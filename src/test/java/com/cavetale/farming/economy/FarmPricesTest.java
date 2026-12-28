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
    /** Rules, tiers and the formula must match the shipped prices. */
    @Test
    public void resourceIsCurrent() {
        final Map<PlantVariety, FarmPrice> expected = new PriceTable().prices();
        assertEquals("Prices are stale. Run mvn -o test -Dtest=PriceReport -Dfarming.prices=true",
                     FarmPrices.serialize(expected), FarmPrices.serialize(FarmPrices.all()));
    }

    @Test
    public void plantingsEarnCoinsAfterSeedAndTreatments() {
        final PriceTable table = new PriceTable();
        for (PlantVariety variety : PlantVariety.values()) {
            if (SeedTier.of(variety) == SeedTier.LOOT) continue;
            final PriceTable.Entry entry = table.entry(variety);
            final FarmPrice price = entry.price();
            final double profit = ShippingValue.coins(entry.result().items() * price.cropValue()) - price.emeraldCoins();
            final double cost = PriceTable.careCost(variety, entry.result()) / FarmPrices.EMERALD_COIN_RUBIES;
            assertTrue(variety + " earns " + profit + " coins", profit > 0.0);
            assertTrue(variety + " spends " + cost + " of " + profit + " on treatments", cost < profit * 0.5);
        }
    }

    @Test
    public void everySeedHasATradablePrice() {
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (SeedTier.of(variety) == SeedTier.LOOT) continue;
            assertNotNull(variety + " has no price", price);
            assertTrue(variety + " costs too many rubies", price.rubies() >= 1 && price.rubies() <= FarmPrices.MAX_STACK);
            assertTrue(variety + " costs too many Emerald Coins", price.emeraldCoins() <= FarmPrices.MAX_STACK);
            assertTrue(variety + " is worthless", price.cropValue() > 0);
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
