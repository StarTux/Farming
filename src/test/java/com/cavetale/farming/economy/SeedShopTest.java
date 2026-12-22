package com.cavetale.farming.economy;

import org.junit.Test;
import static org.junit.Assert.assertTrue;

public final class SeedShopTest {
    @Test
    public void toolTradesFitTwoIngredients() {
        for (SeedShop.ToolPrice tool : SeedShop.TOOLS) {
            int count = 0;
            if (tool.tradeIn() != null) count += 1;
            if (tool.rubies() > 0) count += 1;
            if (tool.emeraldCoins() > 0) count += 1;
            assertTrue(tool.item().name(), count >= 1 && count <= 2);
            assertTrue(tool.item().name(), tool.rubies() <= FarmPrices.MAX_STACK && tool.emeraldCoins() <= FarmPrices.MAX_STACK);
        }
    }
}
