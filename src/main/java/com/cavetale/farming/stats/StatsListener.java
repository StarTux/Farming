package com.cavetale.farming.stats;

import com.cavetale.core.event.block.PlayerChangeBlockEvent;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.PlantBehavior;
import com.cavetale.farming.economy.SeedShop;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.PlacedBlock;
import io.papermc.paper.event.player.PlayerPurchaseEvent;
import lombok.RequiredArgsConstructor;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

@RequiredArgsConstructor
final class StatsListener implements Listener {
    private final FarmStats stats;

    @EventHandler(priority = EventPriority.LOWEST)
    private void onInteractStart(final PlayerInteractEvent event) {
        stats.setInteracting(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void onInteractEnd(final PlayerInteractEvent event) {
        stats.setInteracting(null);
    }

    /** Watering cans announce wet farmland before it changes. */
    @EventHandler(priority = EventPriority.MONITOR)
    private void onPlayerChangeBlock(final PlayerChangeBlockEvent event) {
        if (!(event.getNewBlockData() instanceof Farmland after) || !(event.getBlock().getBlockData() instanceof Farmland before)) return;
        if (after.getMoisture() <= before.getMoisture()) return;
        final PlacedBlock root = PlacedBlock.at(event.getBlock());
        if (root == null || !(root.type().behavior() instanceof PlantBehavior) || !root.block().equals(root.root())) return;
        if (!FarmingKeys.LOCKED.getBoolean(root.getTag())) stats.watered(event.getPlayer(), root);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void onPlayerPurchase(final PlayerPurchaseEvent event) {
        if (!SeedShop.isShop(event.getMerchant())) return;
        final ItemStack item = event.getTrade().getResult();
        final Mytems mytems = Mytems.forItem(item);
        if (mytems == null) return;
        int rubies = 0;
        int coins = 0;
        for (final ItemStack ingredient : event.getTrade().getIngredients()) {
            final Mytems currency = Mytems.forItem(ingredient);
            if (currency == Mytems.RUBY) rubies += ingredient.getAmount();
            if (currency == Mytems.EMERALD_COIN) coins += ingredient.getAmount();
        }
        stats.bought(event.getPlayer(), mytems.getId(), item.getAmount(), rubies, coins);
    }
}
