package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.cavetale.mytems.Mytems;
import java.util.Map;
import org.junit.Assert;
import org.junit.Test;

public final class ShippingValueTest {
    @Test
    public void everySoldHarvestHasOneValue() {
        final Map<Mytems, Double> values = ShippingValue.build(FarmPrices.all());
        for (Map.Entry<PlantVariety, FarmPrice> entry : FarmPrices.all().entrySet()) {
            final Double value = values.get(entry.getKey().getHarvestItem());
            if (entry.getValue().sold()) {
                Assert.assertNotNull(entry.getKey().name(), value);
                Assert.assertTrue(entry.getKey().name(), value > 0.0);
            }
        }
    }

    /** Selling a seed the shop sells must not pay more than it costs. */
    @Test
    public void seedsDoNotSellAtAProfit() {
        final Map<Mytems, Double> values = ShippingValue.build(FarmPrices.all());
        for (Map.Entry<PlantVariety, FarmPrice> entry : FarmPrices.all().entrySet()) {
            final Double value = values.get(entry.getKey().getPlantingItem());
            if (value == null || !entry.getValue().sold()) continue;
            Assert.assertTrue(entry.getKey().name(), ShippingValue.coins(value) < entry.getValue().coinsPerSeed());
        }
    }

    @Test
    public void paymentKeepsTheValue() {
        for (double value : new double[] {0.3, 1.0, 5.99, 6.0, 39.9, 123.45, 1000.0}) {
            final ShippingValue.Payment payment = ShippingValue.pay(value);
            final double paid = payment.emeraldCoins() * ShippingValue.CROP_VALUE_PER_COIN + payment.credit();
            Assert.assertEquals(value, paid, 1e-6);
            Assert.assertTrue(payment.credit() >= 0.0 && payment.credit() < ShippingValue.CROP_VALUE_PER_COIN);
        }
        Assert.assertEquals(0, ShippingValue.pay(5.99).emeraldCoins());
        Assert.assertEquals(1, ShippingValue.pay(6.0).emeraldCoins());
    }

    @Test
    public void pendingCoinsAreRoundedDown() {
        Assert.assertEquals("0", ShippingValue.formatCoins(0.0));
        Assert.assertEquals("0.41", ShippingValue.formatCoins(2.5));
        Assert.assertEquals("0.99", ShippingValue.formatCoins(5.99));
        Assert.assertEquals("1", ShippingValue.formatCoins(6.0));
        Assert.assertEquals("1.25", ShippingValue.formatCoins(7.5));
        Assert.assertEquals("100", ShippingValue.formatCoins(600.0));
    }
}
