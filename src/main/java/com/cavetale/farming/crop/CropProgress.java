package com.cavetale.farming.crop;

import com.cavetale.farming.Climate;
import com.cavetale.farming.season.SeasonWindow;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.FarmingKeys.*;

/** A live view of a crop's tag. The caller persists changes. */
public record CropProgress(CropRules rules, PersistentDataContainer tag) {
    public int age() {
        return AGE.getInt(tag, 0);
    }

    public int fruitAge() {
        return FRUIT_AGE.getInt(tag, 0);
    }

    public int harvests() {
        return HARVESTS.getInt(tag, 0);
    }

    public boolean mature() {
        return age() >= rules.maturityDays();
    }

    public boolean ripe() {
        return mature() && fruitAge() >= rules.regrowthDays();
    }

    public boolean inProductionSeason(final Climate climate, final SeasonWindow window) {
        return !(rules instanceof SeasonalCropRules field) || field.production() == null
            || field.production().season().allows(climate, window);
    }

    public CropPhase phase(final Climate climate, final SeasonWindow window) {
        if (rules instanceof SeasonalCropRules seasonal && !seasonal.canGrow(climate, window)) return CropPhase.DORMANT;
        if (!mature()) return CropPhase.GROWING;
        if (harvests() >= rules.maxHarvests()) return CropPhase.EXHAUSTED;
        if (!inProductionSeason(climate, window)) return CropPhase.MATURE;
        return ripe() ? CropPhase.RIPE : CropPhase.FRUITING;
    }

    public int wateringDays(final CropPhase phase) {
        if (!(rules instanceof SeasonalCropRules field)) {
            return phase == CropPhase.GROWING || phase == CropPhase.FRUITING ? rules.wateringDays() : 0;
        }
        return switch (phase) {
        case GROWING -> field.wateringDays();
        case FRUITING -> field.production() == null ? field.wateringDays() : field.production().wateringDays();
        default -> 0;
        };
    }

    public void advance() {
        if (!mature()) {
            AGE.setInt(tag, age() + 1);
        } else if (!ripe()) {
            FRUIT_AGE.setInt(tag, fruitAge() + 1);
        }
    }

    /** Start over at a total age, which counts growth first and then fruit. */
    public void setTotalAge(final int days) {
        final int age = Math.min(days, rules.maturityDays());
        clearFruit();
        HARVESTS.remove(tag);
        AGE.setInt(tag, age);
        if (days > age) FRUIT_AGE.setInt(tag, days - age);
    }

    public boolean survivesHarvest() {
        return rules.doesRegrow() && (harvests() + 1 < rules.maxHarvests()
                                      || rules instanceof SeasonalCropRules seasonal && seasonal.perennial());
    }

    public void harvest() {
        HARVESTS.setInt(tag, harvests() + 1);
        clearFruit();
    }

    /** Pollination counts for one harvest. */
    public void clearFruit() {
        FRUIT_AGE.remove(tag);
        GROWTH_START.remove(tag);
        POLLINATED.remove(tag);
    }

    public void enterDormancy() {
        clearFruit();
        HARVESTS.remove(tag);
        if (rules instanceof SeasonalCropRules seasonal && !seasonal.perennial()) AGE.remove(tag);
    }
}
