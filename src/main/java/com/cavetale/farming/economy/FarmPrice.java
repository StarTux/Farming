package com.cavetale.farming.economy;

/**
 * The generated price of one variety.
 *
 * @param rubies Price of one seed in rubies, or zero if rubies do not
 *     buy it. This is an alternative to the price in Emerald Coins.
 * @param emeraldCoins Price of a bundle of seeds in Emerald Coins.
 * @param bundle Seeds in the bundle. A cheap seed is worth less than a
 *     few coins, so several sell together for a fair whole price.
 * @param cropValue Value of one harvested item in rubies.
 * @param firstHarvestDays Real days from planting at the start of the
 *     season to the first harvest.
 */
public record FarmPrice(SeedTier tier, CareDifficulty difficulty, int rubies, int emeraldCoins, int bundle,
                        double cropValue, double firstHarvestDays) {
    /** The seed shop sells this seed. */
    public boolean sold() {
        return tier != SeedTier.LOOT;
    }

    /** Price of a single seed in Emerald Coins. */
    public double coinsPerSeed() {
        return emeraldCoins / (double) bundle;
    }
}
