package com.cavetale.farming.economy;

/**
 * The generated price of one variety.
 *
 * @param rubies Seed price in rubies.
 * @param emeraldCoins Seed price in Emerald Coins.
 * @param cropValue Value of one harvested item in rubies.
 * @param firstHarvestDays Real days from planting at the start of the
 *     season to the first harvest.
 */
public record FarmPrice(SeedTier tier, CareDifficulty difficulty, int rubies, int emeraldCoins,
                        double cropValue, double firstHarvestDays) {
    /** The seed shop sells this seed. */
    public boolean sold() {
        return tier != SeedTier.LOOT;
    }

    /** Seed price in rubies, counting Emerald Coins at their ruby value. */
    public int seedValue() {
        return rubies + emeraldCoins * FarmPrices.EMERALD_COIN_RUBIES;
    }
}
