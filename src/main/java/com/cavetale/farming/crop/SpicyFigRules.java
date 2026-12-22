package com.cavetale.farming.crop;

import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantLore;
import java.time.Instant;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record SpicyFigRules(int growthDays, int regrowthDays, int wateringDays, HarvestYield yield) implements CropRules {
    @Override
    public Supply supply() {
        return Supply.MAGMA_CREAM;
    }

    @Override
    public boolean accepts(final Material soil) {
        return soil == Material.CRIMSON_NYLIUM || soil == Material.WARPED_NYLIUM;
    }

    private String habitatProblem(final Block soil) {
        return soil.getWorld().getEnvironment() == World.Environment.NETHER ? null : "This crop grows in the Nether.";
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
        lore.paragraph("Plant on " + key("crimson") + " or " + key("warped nylium") + " in the " + key("Nether") + ". "
                       + supply().lore(wateringDays));
        lore.paragraph("Matures in " + key(growthTime(growthDays)) + ". " + RIGHT_CLICK + " the nylium to pick "
                       + key("one fig") + ". Regrows in " + key(growthTime(regrowthDays)) + ".");
    }
}
