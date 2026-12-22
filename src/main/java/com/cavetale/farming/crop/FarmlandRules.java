package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import com.cavetale.farming.season.GrowingSeason;
import java.util.StringJoiner;
import org.bukkit.Material;
import static com.cavetale.farming.PlantLore.LEFT_CLICK;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record FarmlandRules(GrowingSeason growingSeason, int wateringDays,
                            int maturityDays, CropProductionRules production, CropLifetime lifetime, HarvestYield yield) implements SeasonalCropRules {
    public FarmlandRules {
        if (wateringDays < 1 || maturityDays < 1) {
            throw new IllegalArgumentException("Invalid farmland growth rules");
        }
        SeasonalCropRules.validateProduction(growingSeason, production);
    }

    public FarmlandRules(final GrowingSeason season, final int wateringDays, final int growthDays, final HarvestYield yield) {
        this(season, wateringDays, growthDays, null, CropLifetime.ANNUAL, yield);
    }

    /** Same season and watering throughout. The first harvest includes the first production cycle. */
    public static FarmlandRules repeating(final GrowingSeason season, final int wateringDays, final int firstHarvestDays,
                                          final int productionDays, final int maxHarvests, final CropLifetime lifetime,
                                          final HarvestYield yield) {
        return new FarmlandRules(season, wateringDays, firstHarvestDays - productionDays,
                                 new CropProductionRules(season, productionDays, wateringDays, maxHarvests), lifetime, yield);
    }

    @Override
    public int growthDays() {
        return maturityDays + regrowthDays();
    }

    @Override
    public int regrowthDays() {
        return production == null ? 0 : production.days();
    }

    @Override
    public boolean accepts(final Material soil) {
        return soil == Material.FARMLAND;
    }

    @Override
    public boolean allowsLight(final int sky, final int block) {
        return sky >= CropTick.MINIMUM_SKY_LIGHT;
    }

    @Override
    public void addLore(final PlantLore lore) {
        // Planting and watering share one paragraph.
        String watering = "Plant on " + key("farmland") + " in " + key("daylight") + ". Water every " + key(growthTime(wateringDays)) + ".";
        if (doesRegrow() && production.wateringDays() != wateringDays) {
            watering += production.wateringDays() == 0
                ? " No watering needed after maturity."
                : " During production, water every " + key(growthTime(production.wateringDays())) + ".";
        }
        lore.paragraph(watering);
        // Harvest facts share one paragraph.
        final StringJoiner harvest = new StringJoiner(" ");
        if (!doesRegrow()) {
            harvest.add(LEFT_CLICK + " the farmland to harvest " + key(yield.describe())
                        + " after " + key(growthTime(growthDays())) + ".");
        } else if (maxHarvests() == 1) {
            harvest.add(RIGHT_CLICK + " the farmland to harvest " + key(yield.describe())
                        + " after " + key(growthTime(growthDays())) + ", once per growing season.");
        } else {
            harvest.add(RIGHT_CLICK + " the farmland to harvest " + key(yield.describe())
                        + " after " + key(growthTime(growthDays())) + ". Regrows in " + key(growthTime(regrowthDays())) + ".");
            if (maxHarvests() != CropProductionRules.UNLIMITED) {
                harvest.add("Up to " + key(maxHarvests()) + (perennial() ? " harvests per growing season." : " harvests per plant."));
            }
        }
        if (lifetime.limitedPerennial()) {
            final int count = lifetime.maxDormancies();
            harvest.add("Survives " + key(count + (count == 1 ? " off-season" : " off-seasons")) + ".");
        } else if (perennial()) {
            harvest.add("Keeps its growth in the off-season.");
        }
        lore.paragraph(harvest.toString());
        lore.plantingWindows(growingSeason);
        if (doesRegrow() && !production.season().equals(growingSeason)) lore.season("harvest season", production.season());
    }
}
