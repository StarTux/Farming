package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.tree.FruitTreeRules;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import static com.cavetale.farming.PlantVariety.*;

/**
 * Progression of seeds. Starters sell for rubies or Emerald Coins, later
 * tiers for Emerald Coins and a few rubies. Later tiers cost more to plant, and earn
 * more per plot and day and for each coin spent.
 */
public enum SeedTier {
    STARTER(1, 5.0 / 3.0, 0, "Starter Seeds", "Quick crops to get you started."),
    STEP(2, 2.0, 1, "Specialty Seeds", "Slower crops, berries and mushrooms."),
    GOAL(4, 2.5, 5, "Rare Seeds", "Coffee, tea, grapes and other prizes."),
    /** Trees keep producing after the pricing horizon, so their seeds cost more. */
    TREE(12, 2.5, 10, "Fruit Trees", "Plant once and harvest for good."),
    /** The seed shop never sells these. Their crop prices are set by hand. */
    LOOT(4, 2.5, 0, "Rare Finds", "Never sold.");

    /** Multiplies the profit of a plot per day. */
    public final double profitFactor;
    /** A planting earns this many times its seed price in Emerald Coins. */
    public final double coinReturn;
    /** Rubies each purchase costs on top of the Emerald Coins. */
    public final int extraRubies;
    public final String displayName;
    public final String description;

    SeedTier(final double profitFactor, final double coinReturn, final int extraRubies,
             final String displayName, final String description) {
        this.profitFactor = profitFactor;
        this.coinReturn = coinReturn;
        this.extraRubies = extraRubies;
        this.displayName = displayName;
        this.description = description;
    }

    private static final Map<PlantVariety, SeedTier> TIERS = new EnumMap<>(PlantVariety.class);

    static {
        for (PlantVariety it : List.of(SILVERSKIN_GARLIC, SUGAR_BEET, DENT_CORN, BLUE_POPCORN, RUSSET_POTATO, JASMINE_RICE,
                                       HEIRLOOM_TOMATO, GLOBE_EGGPLANT, JALAPENO_PEPPER, GREEN_BELL_PEPPER, PIRI_PEPPER,
                                       CAMAROSA_STRAWBERRY, HERITAGE_RASPBERRY, BLACKBERRY, FLY_AGARIC_MUSHROOM,
                                       MOREL_MUSHROOM, RED_PITAYA, NORI, WAKAME)) {
            TIERS.put(it, STEP);
        }
        for (PlantVariety it : List.of(ARABICA_COFFEE, CAMELIA_TEA, HERBAL_TEA, CONCORD_GRAPE, WHITE_GRAPE,
                                       NORTHERN_BLUEBERRY, GOOSEBERRY, YELLOW_PITAYA, QUEEN_PINEAPPLE)) {
            TIERS.put(it, GOAL);
        }
        for (PlantVariety it : List.of(MIDNIGHT_DRAGONBLOOM, CANDY_GRAPE, SUNSET_TEA, TURBO_COFFEE, BLUESHELL_BANANA,
                                       FALSE_PICKLE, ETHEREAL_CHORUS_FRUIT, WARPAL_BERRY, SPICY_FIG, ASHEN_NETHER_WART,
                                       GLOOMROT_NETHER_WART, INFERNAL_NETHER_WART, GLOWROOT, BRIGHT_GLOW_BERRY)) {
            TIERS.put(it, LOOT);
        }
        for (PlantVariety it : PlantVariety.values()) {
            if (it.getRules() instanceof FruitTreeRules && !TIERS.containsKey(it)) TIERS.put(it, TREE);
        }
    }

    /** Anything not listed is a starter. */
    public static SeedTier of(final PlantVariety variety) {
        return TIERS.getOrDefault(variety, STARTER);
    }
}
