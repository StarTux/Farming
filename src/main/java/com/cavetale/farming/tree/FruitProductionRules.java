package com.cavetale.farming.tree;

import com.cavetale.farming.season.GrowingSeason;

public record FruitProductionRules(GrowingSeason ripening, int sunlitLeavesPerAdditionalFruit, int maxFruit) {
    public FruitProductionRules(final GrowingSeason ripening, final int sunlitLeavesPerAdditionalFruit) {
        this(ripening, sunlitLeavesPerAdditionalFruit, Integer.MAX_VALUE);
    }

    public FruitProductionRules {
        if (maxFruit < 1) throw new IllegalArgumentException("Invalid maximum fruit count");
        if (sunlitLeavesPerAdditionalFruit < 1) throw new IllegalArgumentException("Invalid sunlit leaves per fruit");
    }

    public int capacity(final int sunlitLeaves) {
        return Math.min(maxFruit, 1 + sunlitLeaves / sunlitLeavesPerAdditionalFruit);
    }
}
