package com.cavetale.farming.segment;

import com.cavetale.farming.PlantLore;
import com.cavetale.farming.PlantModel;
import com.cavetale.farming.PlantRules;
import com.cavetale.farming.season.GrowingSeason;
import static com.cavetale.farming.Climate.*;
import static com.cavetale.farming.PlantLore.LEFT_CLICK;
import static com.cavetale.farming.PlantLore.growthTime;
import static com.cavetale.farming.PlantLore.key;
import static com.cavetale.farming.PlantModel.*;
import static com.cavetale.farming.season.SeasonWindow.*;

public record SeaweedRules(GrowingSeason growingSeason, int height, int firstDays, int segmentDays, int maxSegments,
                           PlantModel sprout, PlantModel base, PlantModel middle, PlantModel tip) implements PlantRules {
    public static final SeaweedRules NORI = new SeaweedRules(
        new GrowingSeason(HIGH_FALL, EARLY_SPRING, TEMPERATE), 4, 50, 12, 12,
        NORI_BOTTOM_0, NORI_BOTTOM_1, NORI_MIDDLE, NORI_TOP);
    public static final SeaweedRules WAKAME = new SeaweedRules(
        new GrowingSeason(LATE_FALL, HIGH_SPRING, COOL), 7, 20, 20, 6,
        WAKAME_BOTTOM_0, WAKAME_BOTTOM_1, WAKAME_MIDDLE, WAKAME_TOP);

    PlantModel model(final int level, final int size) {
        if (level == 1) return size == 1 ? sprout : base;
        return level == size ? tip : middle;
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Plant underwater on " + key("sand") + ", " + key("red sand") + ", " + key("gravel")
                       + " or " + key("clay") + ". Needs " + key("daylight") + " and " + key("source water") + ".");
        lore.paragraph("Grows up to " + key(height + " blocks") + " tall. The first segment takes "
                       + key(growthTime(firstDays)) + " and each following segment takes " + key(growthTime(segmentDays)) + ".");
        lore.paragraph(LEFT_CLICK + " to harvest a segment and everything above it. Up to " + key(maxSegments)
                       + " segments per growing season. Only the base survives the off-season.");
        lore.plantingWindows(growingSeason);
    }
}
