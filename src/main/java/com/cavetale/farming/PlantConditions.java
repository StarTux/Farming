package com.cavetale.farming;

import com.cavetale.core.event.block.PlayerChangeBlockEvent;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/**
 * Plants check their condition when they tick. Tools such as the
 * watering can change the soil of a planted root in between, so
 * show the result right away.
 */
@RequiredArgsConstructor
final class PlantConditions implements Listener {
    private final Plugin plugin;

    @EventHandler(priority = EventPriority.MONITOR)
    private void onPlayerChangeBlock(final PlayerChangeBlockEvent event) {
        final Block block = event.getBlock();
        if (!isPlantRoot(PlacedBlock.at(block))) return;
        // The event comes before the change.
        Bukkit.getScheduler().runTask(plugin, () -> {
                final PlacedBlock root = PlacedBlock.at(block);
                if (isPlantRoot(root)) ((PlantBehavior) root.type().behavior()).refreshCondition(root, Instant.now());
            });
    }

    private static boolean isPlantRoot(final PlacedBlock placement) {
        return placement != null && placement.type().behavior() instanceof PlantBehavior
            && placement.block().equals(placement.root());
    }
}
