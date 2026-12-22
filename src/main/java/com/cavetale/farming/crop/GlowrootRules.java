package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import java.time.Instant;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import static com.cavetale.farming.PlantLore.LEFT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record GlowrootRules(int growthDays, int minBlockLight, int wateringDays, HarvestYield yield) implements CropRules {
    @Override
    public boolean accepts(final Material soil) {
        return soil == Material.ROOTED_DIRT;
    }

    @Override
    public int regrowthDays() {
        return 0;
    }

    @Override
    public int emittedLight(final int stage) {
        return stage * 3;
    }

    @Override
    public String plantingProblem(final Block soil, final Instant now) {
        return soil.getWorld().getEnvironment() == World.Environment.NORMAL ? null : "Glowroot grows in the Overworld.";
    }

    @Override
    public String growthProblem(final Block soil) {
        final Block above = soil.getRelative(0, 1, 0);
        if (above.getLightFromSky() > 0) return "Too much skylight.";
        return above.getLightFromBlocks() >= minBlockLight ? null : "Needs more light from nearby blocks.";
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant on " + key("rooted dirt") + " with " + key("zero skylight") + " and block light of at least "
                       + key(minBlockLight) + ". " + supply().lore(wateringDays) + " Glowroot shines brighter as it grows.");
        lore.paragraph(LEFT_CLICK + " the soil to harvest " + key(yield.describe())
                       + " after " + key(growthTime(growthDays)) + ".");
    }
}
