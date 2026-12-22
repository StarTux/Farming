package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import com.cavetale.farming.season.GrowingSeason;
import org.bukkit.Material;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record PitayaRules(GrowingSeason growingSeason, int wateringDays, int maturityDays,
                          CropProductionRules production, CropLifetime lifetime, HarvestYield yield) implements SeasonalCropRules {
    public PitayaRules {
        if (wateringDays < 0 || maturityDays < 1 || production == null) throw new IllegalArgumentException("Invalid pitaya rules");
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
        return soil == Material.SAND || soil == Material.RED_SAND;
    }

    @Override
    public boolean allowsLight(final int sky, final int block) {
        return sky >= CropTick.MINIMUM_SKY_LIGHT;
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant on " + key("sand") + " or " + key("red sand") + " in " + key("daylight")
                       + " with " + key("two blocks") + " of space.");
        lore.paragraph("Water every " + key(growthTime(wateringDays)) + " while growing and every "
                       + key(growthTime(production.wateringDays())) + " during production.");
        lore.paragraph(RIGHT_CLICK + " the sand to harvest " + key(yield.describe()) + " after "
                       + key(growthTime(growthDays())) + ". Regrows in " + key(growthTime(regrowthDays()))
                       + ". Up to " + key(maxHarvests()) + " harvests per season.");
        lore.plantingWindows(growingSeason);
        lore.season("harvest season", production.season());
    }
}
