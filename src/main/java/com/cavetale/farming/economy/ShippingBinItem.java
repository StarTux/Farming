package com.cavetale.farming.economy;

import com.cavetale.farming.Farming;
import com.cavetale.mytems.Mytem;
import com.cavetale.mytems.Mytems;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import static com.cavetale.core.font.Unicode.tiny;
import static com.cavetale.mytems.util.Items.tooltip;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * The shipping bin as an item. Right-click a block to place it.
 */
@Getter
@RequiredArgsConstructor
public final class ShippingBinItem implements Mytem {
    private final Mytems key;
    private final Component displayName = text("Shipping Bin", GREEN);
    private ItemStack prototype;

    @Override
    public void enable() {
        prototype = new ItemStack(key.material);
        tooltip(
            prototype,
            displayName,
            text(tiny("fill it with crops"), GRAY),
            text(tiny("pays at midnight server time"), GRAY),
            textOfChildren(
                Mytems.MOUSE_RIGHT,
                text(tiny(" place"), GRAY)
            )
        );
        key.markItemStack(prototype);
    }

    @Override
    public ItemStack createItemStack() {
        return prototype.clone();
    }

    @Override
    public void onBlockPlace(final BlockPlaceEvent event, final Player player, final ItemStack item) {
        event.setCancelled(true);
    }

    @Override
    public void onPlayerRightClick(final PlayerInteractEvent event, final Player player, final ItemStack item) {
        if (event.useItemInHand() == Event.Result.DENY || !event.hasBlock()) return;
        event.setCancelled(true);
        final Block block = event.getClickedBlock().getRelative(event.getBlockFace());
        Bukkit.getScheduler().runTask(Farming.farming().getPlugin(), () -> {
                if (!item.equals(player.getInventory().getItem(event.getHand()))) return;
                if (!Farming.farming().getShippingBin().place(player, block, item)) return;
                if (player.getGameMode() != GameMode.CREATIVE) item.subtract(1);
            });
    }
}
