package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import com.cavetale.farming.season.GrowingSeason;
import org.bukkit.Material;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record MushroomRules(GrowingSeason growingSeason, int maxLight, int wateringDays, int maturityDays,
                            CropProductionRules production, CropLifetime lifetime, HarvestYield yield) implements SeasonalCropRules {
    public MushroomRules {
        if (maxLight < 0 || maxLight > 15 || wateringDays < 1 || maturityDays < 1
            || production == null || production.wateringDays() < 1) {
            throw new IllegalArgumentException("Invalid mushroom growth rules");
        }
        SeasonalCropRules.validateProduction(growingSeason, production);
    }

    @Override
    public int growthDays() {
        return maturityDays + production.days();
    }

    @Override
    public int regrowthDays() {
        return production.days();
    }

    @Override
    public boolean accepts(final Material soil) {
        return soil == Material.PODZOL || soil == Material.MYCELIUM || soil == Material.MOSS_BLOCK;
    }

    @Override
    public boolean allowsLight(final int sky, final int block) {
        return Math.max(sky, block) <= maxLight;
    }

    @Override
    public String lightProblem() {
        return "Too much light.";
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant on " + key("podzol") + ", " + key("mycelium") + " or " + key("moss") + "."
                       + " Keep sky and block light at " + key(maxLight) + " or below.");
        lore.paragraph("Water every " + key(growthTime(wateringDays)) + " while growing and every "
                       + key(growthTime(production.wateringDays())) + " during production.");
        lore.paragraph(RIGHT_CLICK + " the soil to harvest " + key(yield.describe())
                       + " after " + key(growthTime(growthDays())) + ". Regrows in "
                       + key(growthTime(regrowthDays())) + ". Up to " + key(maxHarvests())
                       + (perennial() ? " harvests per growing season." : " harvests per planting."));
        lore.plantingWindows(growingSeason);
        if (!production.season().equals(growingSeason)) lore.season("harvest season", production.season());
    }
}
