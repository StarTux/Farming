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
            Assert.assertTrue(entry.getKey().name(), value < entry.getValue().seedValue());
        }
    }

    @Test
    public void paymentKeepsTheValue() {
        for (double value : new double[] {0.3, 1.0, 3.99, 39.9, 40.0, 123.45, 1000.0}) {
            final ShippingValue.Payment payment = ShippingValue.pay(value);
            final double paid = payment.rubies() + payment.emeraldCoins() * FarmPrices.EMERALD_COIN_RUBIES + payment.credit();
            Assert.assertEquals(value, paid, 1e-6);
            Assert.assertTrue(payment.credit() >= 0.0 && payment.credit() < 1.0);
        }
        Assert.assertEquals(0, ShippingValue.pay(39.9).emeraldCoins());
        Assert.assertEquals(1, ShippingValue.pay(40.0).emeraldCoins());
        Assert.assertEquals(36, ShippingValue.pay(40.0).rubies());
    }
}
