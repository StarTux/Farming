package com.cavetale.farming;

import com.cavetale.farming.inspection.PlantOverview;
import com.cavetale.farming.pest.Weed;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.season.SeasonHud;
import com.cavetale.mytems.Mytem;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Instant;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import static com.cavetale.core.font.Unicode.tiny;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;
import static com.cavetale.mytems.util.Items.tooltip;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.GREEN;

@Getter
@RequiredArgsConstructor
public final class GreenThumb implements Mytem {
    private final Mytems key;
    private final Component displayName = text("Green Thumb", GREEN);
    private ItemStack prototype;

    @Override
    public void enable() {
        prototype = new ItemStack(key.material);
        tooltip(
            prototype,
            displayName,
            textOfChildren(
                Mytems.MOUSE_RIGHT,
                text(tiny(" inspect plant or ground"), GRAY)
            )
        );
        key.markItemStack(prototype);
    }

    @Override
    public ItemStack createItemStack() {
        return prototype.clone();
    }

    @Override
    public void onPlayerRightClick(final PlayerInteractEvent event, final Player player, final ItemStack item) {
        final Block block = event.getClickedBlock();
        final PlacedBlock part = block == null ? null : blockRegistry().getPlacements().findAt(block);
        if (part == null && block != null && showClimate(player, block)) return;
        showInspection(player, part, event);
    }

    /**
     * Show the climate and season of bare ground in the action bar,
     * so players can choose seeds before planting. Overworld only.
     */
    private static boolean showClimate(final Player player, final Block block) {
        if (block.getWorld().getEnvironment() != World.Environment.NORMAL) return false;
        final Climate climate = Climate.of(block);
        final SeasonCycle.Window window = Farming.seasons().current(Instant.now());
        player.sendActionBar(window == null
                             ? text(climate.getDisplayName(), GREEN)
                             : textOfChildren(
                                 text(climate.getDisplayName(), GREEN),
                                 text(" · ", GRAY),
                                 text(window.season().getDisplayName(), SeasonHud.colorOf(window.season().getSeason()))));
        player.playSound(player.getLocation(), Sound.ITEM_BONE_MEAL_USE, SoundCategory.MASTER, 0.4f, 1.6f);
        return true;
    }

    public static void showInspection(final Player player, final PlacedBlock part, final Cancellable event) {
        if (part != null && part.type().behavior() instanceof Weed) {
            event.setCancelled(true);
            player.playSound(player.getLocation(), Sound.ITEM_BONE_MEAL_USE, SoundCategory.MASTER, 0.7f, 1.2f);
            player.sendMessage(textOfChildren(text("Weed", GREEN), text(" · Pull it by hand", GRAY)));
            return;
        }
        if (part == null || !(part.type().behavior() instanceof PlantBehavior plant)) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.6f, 0.7f);
            return;
        }
        event.setCancelled(true);
        player.playSound(player.getLocation(), Sound.ITEM_BONE_MEAL_USE, SoundCategory.MASTER, 0.7f, 1.2f);
        final PlantOverview overview = plant.overview(part, Instant.now());
        final Block root = part.root();
        final boolean locked = root != null && GrowthLock.isLocked(root);
        player.sendMessage("");
        for (final Component line : locked ? overview.lockedLines() : overview.lines()) {
            player.sendMessage(line);
        }
        final Component planter = root != null ? PlanterNote.of(PlacedBlock.at(root).getTag(), Instant.now()) : null;
        if (planter != null) player.sendMessage(planter);
        player.sendMessage("");
    }
}
