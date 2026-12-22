package com.cavetale.farming.tree;

import com.cavetale.farming.Climate;
import com.cavetale.farming.PlantLore;
import com.cavetale.farming.PlantRules;
import com.cavetale.farming.season.SeasonWindow;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record FruitTreeRules(FruitTreeProfile profile, TreeGrowthRules tree, FruitProductionRules fruit) implements PlantRules {

    public boolean canRipen(final Climate climate, final SeasonWindow season) {
        return tree.leafySeason(season) && fruit.ripening().allows(climate, season);
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant on " + key("farmland") + " in " + key("daylight") + "."
                       + " Leave room for the crown above and roots below.");
        lore.paragraph("Water every " + key(growthTime(FruitTree.WATERING_DAYS)) + " until the trunk appears.");
        if (profile.fruitOnWood()) {
            lore.paragraph(RIGHT_CLICK + " or break a " + key("cocoa pod") + " to harvest it.");
        } else if (profile.shape() == FruitTreeProfile.Shape.ARBOR) {
            lore.paragraph(RIGHT_CLICK + " a " + key("hanging vine") + " with visible fruit to harvest it.");
        } else {
            lore.paragraph(RIGHT_CLICK + " a " + key("leaf") + " with visible fruit to harvest it.");
        }
        lore.plantingWindows(tree.growingSeason());
        lore.season("fruit season", fruit.ripening());
    }
}
