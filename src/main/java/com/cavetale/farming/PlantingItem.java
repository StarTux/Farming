package com.cavetale.farming;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.farming.crop.Pollination;
import com.cavetale.farming.economy.FarmPrice;
import com.cavetale.farming.economy.FarmPrices;
import com.cavetale.farming.economy.ShippingValue;
import com.cavetale.farming.pest.Weed;
import com.cavetale.mytems.Mytem;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.MytemsPlugin;
import com.cavetale.mytems.block.PlacedBlock;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import static com.cavetale.core.util.CamelCase.toCamelCase;
import static com.cavetale.farming.Farming.farming;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;
import static com.cavetale.mytems.util.Items.tooltip;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

@Getter
public final class PlantingItem implements Mytem {
    private final Mytems key;
    private final PlantVariety variety;
    private ItemStack prototype;
    private Component displayName;

    public PlantingItem(final Mytems key) {
        this.key = key;
        this.variety = Objects.requireNonNull(PlantVariety.ofPlantingItem(key), key.getId());
    }

    @Override
    public void enable() {
        displayName = text(toCamelCase(" ", key), GREEN);
        prototype = new ItemStack(key.material);
        tooltip(prototype, lore(variety));
        prototype.setData(DataComponentTypes.TOOLTIP_STYLE, MytemsPlugin.namespacedKey("farming"));
        key.markItemStack(prototype);
    }

    /** The seed lore, which must fit on screen. */
    static List<Component> lore(final PlantVariety variety) {
        final Mytems seed = variety.getPlantingItem();
        final PlantLore lore = new PlantLore(textOfChildren(seed, text(toCamelCase(" ", seed), GREEN)));
        variety.getRules().addLore(lore);
        variety.getFruiting().addLore(lore);
        // Care notes share one paragraph to keep the tooltip on screen.
        final List<String> care = new ArrayList<>();
        final FarmPrice price = FarmPrices.of(variety);
        final String demand = price != null ? describeCare(price) : null;
        if (demand != null) care.add(demand);
        final double pollination = Pollination.share(variety);
        if (pollination > 0.0) {
            care.add(PlantLore.key("Bees") + " or a " + PlantLore.key("Pollinator Brush") + " pollinate its flowers."
                     + " Without, it yields " + PlantLore.key(Math.round(pollination * 100) + "% less") + ".");
        }
        if (!variety.getPests().isEmpty()) {
            care.add("Watch out for " + variety.getPests().stream()
                     .map(pest -> PlantLore.key(pest.getDisplayName().toLowerCase(Locale.ROOT)))
                     .collect(Collectors.joining(", ")) + ".");
        }
        if (!care.isEmpty()) lore.paragraph(String.join(" ", care));
        final Component sale = ShippingValue.describe(variety);
        if (sale != null) lore.inlineTrait("sells for", sale);
        return lore.lines();
    }

    /** What care a seed demands, or null if it is easy. */
    private static String describeCare(final FarmPrice price) {
        if (!price.sold()) {
            // Rare finds are rated by hand for special needs, not for daily care.
            return switch (price.difficulty()) {
            case EASY, MODERATE -> null;
            case DEMANDING -> PlantLore.key("Demanding") + ": needs regular care.";
            case VERY_DEMANDING -> PlantLore.key("Very demanding") + ": needs constant care.";
            };
        }
        return switch (price.difficulty()) {
        case EASY -> null;
        case MODERATE -> "Needs care " + PlantLore.key("most days") + ".";
        case DEMANDING -> "Needs care " + PlantLore.key("almost every day") + ", or it won't bear.";
        case VERY_DEMANDING -> PlantLore.warning("Needs hours of care every day. Not for casual farmers!");
        };
    }

    @Override
    public ItemStack createItemStack() {
        return prototype.clone();
    }

    @Override
    public void onPlayerRightClick(final PlayerInteractEvent event, final Player player, final ItemStack item) {
        if (event.useItemInHand() == Event.Result.DENY || event.useInteractedBlock() == Event.Result.DENY) return;
        event.setUseItemInHand(Event.Result.DENY);
        final Block clicked = event.getClickedBlock();
        final PlantBehavior plant = farming().getPlant(variety);
        if (clicked == null || event.getBlockFace() != plant.plantingFace()) return;
        final PlacedBlock existing = PlacedBlock.at(clicked);
        if (existing != null && existing.type().behavior() instanceof Weed && plant.plantingFace() == BlockFace.UP) {
            denyPlanting(player, "Pull the weed first.");
            return;
        }
        if (blockRegistry().getPlacements().isMarked(clicked) || !PlayerBlockAbilityQuery.Action.BUILD.query(player, clicked)) return;
        final Instant now = Instant.now();
        final String error = plant.plant(player, clicked, now);
        if (error != null) {
            denyPlanting(player, error);
            return;
        }
        stats().planted(player, PlacedBlock.at(clicked), variety, now);
        finishPlanting(event, player, item, clicked);
    }

    private void finishPlanting(final PlayerInteractEvent event, final Player player, final ItemStack item, final Block clicked) {
        event.setUseInteractedBlock(Event.Result.DENY);
        if (player.getGameMode() != GameMode.CREATIVE) item.subtract(1);
        clicked.getWorld().playSound(clicked.getLocation().add(0.5, 1.5, 0.5), Sound.ITEM_CROP_PLANT, SoundCategory.MASTER, 1f, 1f);
    }

    private void denyPlanting(final Player player, final String reason) {
        player.sendMessage(textOfChildren(
                               key,
                               text(variety.getDisplayName() + "  ", GOLD),
                               text(reason, RED)));
        player.playSound(player, Sound.BLOCK_VAULT_CLOSE_SHUTTER, SoundCategory.MASTER, 1f, 0.5f);
    }
}
