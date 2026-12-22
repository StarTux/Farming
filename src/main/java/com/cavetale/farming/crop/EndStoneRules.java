package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import java.time.Instant;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import static com.cavetale.farming.PlantLore.LEFT_CLICK;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record EndStoneRules(int growthDays, int regrowthDays, int wateringDays, HarvestYield yield) implements CropRules {
    @Override
    public Supply supply() {
        return Supply.POPPED_CHORUS_FRUIT;
    }

    @Override
    public boolean accepts(final Material soil) {
        return soil == Material.END_STONE;
    }

    private String habitatProblem(final Block soil) {
        return soil.getWorld().getEnvironment() == World.Environment.THE_END ? null : "This crop grows in the End.";
    }

    @Override
    public String plantingProblem(final Block soil, final Instant now) {
        return habitatProblem(soil);
    }

    @Override
    public String growthProblem(final Block soil) {
        return habitatProblem(soil);
    }

    @Override
    public void addLore(final PlantLore lore) {
        final String action = doesRegrow() ? RIGHT_CLICK : LEFT_CLICK;
        final String regrowth = doesRegrow() ? " Regrows in " + key(growthTime(regrowthDays)) + "." : "";
        lore.paragraph("Plant on " + key("end stone") + " in the " + key("End") + ". " + supply().lore(wateringDays));
        lore.paragraph(action + " the end stone to harvest " + key(yield.describe())
                       + " after " + key(growthTime(growthDays)) + "." + regrowth);
    }
}
