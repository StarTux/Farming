package com.cavetale.farming.segment;

import com.cavetale.farming.PlantLore;
import com.cavetale.farming.PlantRules;
import static com.cavetale.farming.PlantLore.LEFT_CLICK;
import static com.cavetale.farming.PlantLore.RIGHT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;

public record GlowBerryRules(int length, int maxLight, int glow, int chancePerSegment, int wateringDays) implements PlantRules {
    public static final GlowBerryRules BRIGHT = new GlowBerryRules(6, 4, 12, 5, 4);

    int fruitChance(final int size) {
        return (size - 1) * chancePerSegment;
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant under a " + key("solid block") + ". Keep the whole vine at light level "
                       + key(maxLight) + " or below. Longer vines fruit more often. Water the block it hangs from every "
                       + key(growthTime(wateringDays)) + ".");
        lore.paragraph(RIGHT_CLICK + " a glowing berry to pick it and let the vine grow again. "
                       + LEFT_CLICK + " to prune.");
    }
}
