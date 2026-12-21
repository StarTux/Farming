package com.cavetale.farming.economy;

import com.cavetale.farming.Climate;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.SeasonalCropRules;
import com.cavetale.farming.season.GrowingSeason;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.segment.SeaweedRules;
import com.cavetale.farming.tree.FruitTreeRules;
import java.util.ArrayList;
import java.util.List;

/**
 * Which seeds the shop offers in a window. A seed must be plantable in
 * some climate. A crop that starts over each season also needs enough
 * local season left for its first harvest.
 */
public final class SeedAvailability {
    /** Windows last two or three real days. */
    public static final double AVERAGE_WINDOW_DAYS = 2.5;

    private SeedAvailability() { }

    /**
     * Seeds on offer, in variety order.
     *
     * @param daysLeft Real days left in the current window.
     */
    public static List<PlantVariety> offered(final SeasonWindow window, final double daysLeft) {
        final List<PlantVariety> result = new ArrayList<>();
        for (PlantVariety variety : PlantVariety.values()) {
            final FarmPrice price = FarmPrices.of(variety);
            if (price != null && price.sold() && isOffered(variety, price, window, daysLeft)) result.add(variety);
        }
        return result;
    }

    static boolean isOffered(final PlantVariety variety, final FarmPrice price, final SeasonWindow window, final double daysLeft) {
        final GrowingSeason season = growingSeason(variety);
        if (season == null) return true;
        for (Climate climate : Climate.values()) {
            if (!season.allows(climate, window)) continue;
            if (keepsGrowth(variety) || localDays(season, climate, window, daysLeft) >= price.firstHarvestDays()) return true;
        }
        return false;
    }

    public static GrowingSeason growingSeason(final PlantVariety variety) {
        if (variety.getRules() instanceof SeasonalCropRules it) return it.growingSeason();
        if (variety.getRules() instanceof FruitTreeRules it) return it.tree().growingSeason();
        if (variety.getRules() instanceof SeaweedRules it) return it.growingSeason();
        return null;
    }

    /** Perennials, trees and seaweed keep what they grew, so a late planting is not wasted. */
    static boolean keepsGrowth(final PlantVariety variety) {
        return !(variety.getRules() instanceof SeasonalCropRules it) || it.perennial();
    }

    /** Real days of local season from now: the rest of this window and the following ones. */
    static double localDays(final GrowingSeason season, final Climate climate, final SeasonWindow start, final double daysLeft) {
        double days = daysLeft;
        for (SeasonWindow window = start.next(); window != start && season.allows(climate, window); window = window.next()) {
            days += AVERAGE_WINDOW_DAYS;
        }
        return days;
    }
}
