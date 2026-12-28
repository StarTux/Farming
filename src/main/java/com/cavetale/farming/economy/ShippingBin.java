package com.cavetale.farming.economy;

import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.core.event.block.PlayerBreakBlockEvent;
import com.cavetale.core.event.block.PlayerChangeBlockEvent;
import com.cavetale.core.playercache.PlayerCache;
import com.cavetale.farming.season.SeasonCalendar;
import com.cavetale.inventory.mail.ItemMail;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.BlockBehavior;
import com.cavetale.mytems.block.BlockRegistry;
import com.cavetale.mytems.block.BlockType;
import com.cavetale.mytems.block.PlacedBlock;
import com.cavetale.mytems.util.Gui;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import static com.cavetale.core.font.Unicode.tiny;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * A crate for selling crops. Players fill it, and at midnight of the
 * farming time zone it pays for every crop inside, in the bin
 * itself. Payment which does not fit goes to the owner by mail.
 *
 * The contents are saved in the block tag, so hoppers and other
 * plugins cannot reach them. A bin which was unloaded or open at
 * midnight pays when it next ticks closed.
 */
public final class ShippingBin implements BlockBehavior.Ticking, BlockBehavior.Rendered {
    public static final String ID = "farming_shipping_bin";
    public static final int SIZE = 54;
    private static final NamespacedKey ITEMS = key("shipping_items");
    /** The last farming day, as epoch day, the bin was paid on. */
    private static final NamespacedKey PAID_DAY = key("shipping_paid_day");
    private static final NamespacedKey CREDIT = key("shipping_credit");
    private static final NamespacedKey OWNER = key("shipping_owner");
    private static final Duration MAX_COOLDOWN = Duration.ofMinutes(1);
    private static final int BREAK_TICKS = 30;
    private final Plugin plugin;
    @Getter private final BlockType blockType;

    /** The open menu, shared by everyone looking into the bin. */
    private static final class Session {
        Gui gui;
    }

    public ShippingBin(final Plugin plugin, final BlockRegistry registry) {
        this.plugin = plugin;
        this.blockType = registry.register(plugin, ID, this, BlockType.EditPolicy.PROTECT);
    }

    private static NamespacedKey key(final String name) {
        return NamespacedKey.fromString("mytems:" + name);
    }

    static long today(final Instant now) {
        return LocalDate.ofInstant(now, SeasonCalendar.ZONE).toEpochDay();
    }

    static Instant nextMidnight(final Instant now) {
        return LocalDate.ofEpochDay(today(now) + 1).atStartOfDay(SeasonCalendar.ZONE).toInstant();
    }

    /** Place a bin in front of the player. Return true on success. */
    public boolean place(final Player player, final Block block, final ItemStack item) {
        if (!block.isEmpty() || blockRegistry().getPlacements().isMarked(block)) return false;
        if (!block.getChunk().isEntitiesLoaded()) return false;
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, block)) return false;
        if (!new PlayerChangeBlockEvent(player, block, Material.BARRIER.createBlockData(), item).callEvent()) return false;
        block.setType(Material.BARRIER, false);
        blockRegistry().getPlacements().place(block, blockType);
        blockRegistry().getPlacements().editTag(block, tag -> {
                tag.set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
                tag.set(PAID_DAY, PersistentDataType.LONG, today(Instant.now()));
                return true;
            });
        refresh(PlacedBlock.at(block));
        block.getWorld().playSound(center(block), Sound.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1f, 0.8f);
        return true;
    }

    @Override
    public Duration tick(final PlacedBlock placement, final Instant now) {
        final PersistentDataContainer tag = placement.getTag();
        final long today = today(now);
        if (!tag.has(PAID_DAY, PersistentDataType.LONG)) {
            tag.set(PAID_DAY, PersistentDataType.LONG, today);
            placement.save();
        } else if (tag.get(PAID_DAY, PersistentDataType.LONG) < today && placement.getCustomData(Session.class) == null) {
            pay(placement, today);
        }
        final Duration untilMidnight = Duration.between(now, nextMidnight(now));
        return untilMidnight.compareTo(MAX_COOLDOWN) < 0 ? untilMidnight : MAX_COOLDOWN;
    }

    /** Pay for every crop in the bin now. Return null if nothing sold. */
    public ShippingValue.Payment pay(final PlacedBlock placement, final long today) {
        final PersistentDataContainer tag = placement.getTag();
        final ItemStack[] items = load(tag);
        double value = tag.getOrDefault(CREDIT, PersistentDataType.DOUBLE, 0.0);
        boolean sold = false;
        for (int i = 0; i < items.length; i += 1) {
            final double itemValue = ShippingValue.of(items[i]);
            if (itemValue <= 0.0) continue;
            value += itemValue;
            items[i] = null;
            sold = true;
        }
        tag.set(PAID_DAY, PersistentDataType.LONG, today);
        if (!sold) {
            placement.save();
            return null;
        }
        final ShippingValue.Payment payment = ShippingValue.pay(value);
        tag.set(CREDIT, PersistentDataType.DOUBLE, payment.credit());
        final Inventory inventory = Bukkit.createInventory(null, SIZE);
        inventory.setContents(items);
        final List<ItemStack> overflow = new ArrayList<>(inventory.addItem(stacks(Mytems.EMERALD_COIN, payment.emeraldCoins()).toArray(ItemStack[]::new)).values());
        save(placement, inventory.getContents());
        final Block block = placement.block();
        if (!overflow.isEmpty()) sendOverflow(block, owner(tag), overflow);
        block.getWorld().playSound(center(block), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.BLOCKS, 1f, 1.2f);
        final Player owner = owner(tag) != null ? Bukkit.getPlayer(owner(tag)) : null;
        if (owner != null) {
            owner.sendMessage(textOfChildren(text("Your shipping bin sold your crops for ", GREEN), describe(payment)));
        }
        refresh(placement);
        return payment;
    }

    private static List<ItemStack> stacks(final Mytems mytems, final int amount) {
        final List<ItemStack> list = new ArrayList<>();
        int left = amount;
        while (left > 0) {
            final ItemStack item = mytems.createItemStack();
            final int stack = Math.min(left, item.getMaxStackSize());
            item.setAmount(stack);
            list.add(item);
            left -= stack;
        }
        return list;
    }

    private void sendOverflow(final Block block, final UUID owner, final List<ItemStack> items) {
        if (owner != null && Bukkit.getPluginManager().isPluginEnabled("Inventory")
            && ItemMail.send(owner, items, text("Your shipping bin was too full for the payment"))) {
            return;
        }
        for (ItemStack item : items) {
            block.getWorld().dropItem(block.getLocation().add(0.5, 1.0, 0.5), item);
        }
    }

    private static UUID owner(final PersistentDataContainer tag) {
        final String value = tag.get(OWNER, PersistentDataType.STRING);
        if (value == null) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException iae) {
            return null;
        }
    }

    /** The crop value the bin would pay for now, or zero if nothing sells. */
    public static double preview(final ItemStack[] items, final PersistentDataContainer tag) {
        double value = 0.0;
        for (ItemStack item : items) value += ShippingValue.of(item);
        if (value <= 0.0) return 0.0;
        return value + tag.getOrDefault(CREDIT, PersistentDataType.DOUBLE, 0.0);
    }

    /**
     * A payment in whole coins. What is left over for the next payment
     * is mentioned, so that a small shipment does not look lost.
     */
    public static Component describe(final ShippingValue.Payment payment) {
        final Component coins = textOfChildren(Mytems.EMERALD_COIN, text(payment.emeraldCoins(), WHITE));
        final String saved = formatCoins(payment.credit());
        return "0".equals(saved)
            ? coins
            : textOfChildren(coins, text(" (" + saved + " saved for next time)", GRAY));
    }

    /** A pending crop value, with the fraction of a coin it has reached. */
    private static Component describe(final double value) {
        return textOfChildren(Mytems.EMERALD_COIN, text(formatCoins(value), WHITE));
    }

    /** Emerald Coins with up to two decimals, rounded down to never promise too much. */
    static String formatCoins(final double value) {
        return BigDecimal.valueOf(ShippingValue.coins(value) + 1e-9)
            .setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }

    static ItemStack[] load(final PersistentDataContainer tag) {
        final ItemStack[] result = new ItemStack[SIZE];
        final byte[] bytes = tag.get(ITEMS, PersistentDataType.BYTE_ARRAY);
        if (bytes == null) return result;
        final ItemStack[] saved = ItemStack.deserializeItemsFromBytes(bytes);
        for (int i = 0; i < saved.length && i < SIZE; i += 1) {
            if (saved[i] != null && !saved[i].isEmpty()) result[i] = saved[i];
        }
        return result;
    }

    private static void save(final PlacedBlock placement, final ItemStack[] items) {
        final PersistentDataContainer tag = placement.getTag();
        if (Arrays.stream(items).allMatch(it -> it == null || it.isEmpty())) {
            tag.remove(ITEMS);
        } else {
            final ItemStack[] copy = new ItemStack[items.length];
            for (int i = 0; i < items.length; i += 1) {
                copy[i] = items[i] != null ? items[i] : ItemStack.empty();
            }
            tag.set(ITEMS, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(copy));
        }
        placement.save();
    }

    private static Location center(final Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }

    private static Location labelLocation(final Block block) {
        return block.getLocation().add(0.5, 1.3, 0.5);
    }

    private static List<ItemDisplay> findModels(final Block block) {
        return blockRegistry().getPlacements().getRenderers().findNearby(block, center(block), ItemDisplay.class, ignored -> false);
    }

    private static List<TextDisplay> findLabels(final Block block) {
        return blockRegistry().getPlacements().getRenderers().findNearby(block, labelLocation(block), TextDisplay.class, ignored -> false);
    }

    @Override
    public void onRenderersLoad(final PlacedBlock placement) {
        refresh(placement);
    }

    /** Show the crate, and the value of its crops above. */
    private static void refresh(final PlacedBlock placement) {
        final Block block = placement.block();
        if (!block.getChunk().isEntitiesLoaded()) return;
        final List<ItemDisplay> models = findModels(block);
        for (int i = 1; i < models.size(); i += 1) models.get(i).remove();
        if (models.isEmpty()) {
            block.getWorld().spawn(center(block), ItemDisplay.class, display -> {
                    display.setItemStack(Mytems.SHIPPING_BIN.createItemStack());
                    blockRegistry().getPlacements().getRenderers().bind(display, block);
                });
        }
        final double value = preview(load(placement.getTag()), placement.getTag());
        final List<TextDisplay> labels = findLabels(block);
        for (int i = value <= 0.0 ? 0 : 1; i < labels.size(); i += 1) labels.get(i).remove();
        if (value <= 0.0) return;
        final Component text = textOfChildren(describe(value), Component.newline(), text(tiny("pays at midnight"), GRAY));
        if (!labels.isEmpty()) {
            labels.get(0).text(text);
            return;
        }
        block.getWorld().spawn(labelLocation(block), TextDisplay.class, label -> {
                label.text(text);
                label.setBillboard(Display.Billboard.CENTER);
                label.setShadowed(true);
                label.setDefaultBackground(false);
                label.setBackgroundColor(Color.fromARGB(0x40000000));
                blockRegistry().getPlacements().getRenderers().bind(label, block);
            });
    }

    @Override
    public void onPlayerInteract(final PlayerInteractEvent event, final PlacedBlock placement) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        if (event.useInteractedBlock() == Event.Result.DENY) return;
        final Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) return;
        // Sneak to place a block against the bin, as with chests.
        if (player.isSneaking() && event.getItem() != null && !event.getItem().isEmpty()) return;
        event.setCancelled(true);
        if (!PlayerBlockAbilityQuery.Action.OPEN.query(player, placement.block())) return;
        open(player, placement);
    }

    private void open(final Player player, final PlacedBlock placement) {
        final Session session = placement.getCustomData(Session.class, Session::new);
        if (session.gui == null) {
            final double value = preview(load(placement.getTag()), placement.getTag());
            session.gui = new Gui(plugin)
                .size(SIZE)
                .title(value <= 0.0
                       ? title(placement.getTag())
                       : textOfChildren(title(placement.getTag()), text("  "), describe(value)));
            session.gui.setEditable(true);
            session.gui.getInventory().setContents(load(placement.getTag()));
            final Gui gui = session.gui;
            gui.onClose(event -> onClose(placement, gui));
            // Save every change, since an unloading chunk can no longer save.
            gui.onClick(event -> saveSoon(placement, gui));
            gui.onDrag(event -> saveSoon(placement, gui));
        }
        session.gui.open(player);
        player.playSound(placement.block().getLocation(), Sound.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 1f, 1f);
    }

    /**
     * Name the owner, who receives the payment which overflows, so
     * nobody fills a bin which pays someone else by mistake.
     */
    private static Component title(final PersistentDataContainer tag) {
        final UUID owner = owner(tag);
        final String name = owner != null ? PlayerCache.nameForUuid(owner) : null;
        return text(name != null ? name + "'s Shipping Bin" : "Shipping Bin");
    }

    /** Save the menu after the click has moved the items. */
    private void saveSoon(final PlacedBlock placement, final Gui gui) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
                if (PlacedBlock.at(placement.block()) != placement) return;
                final Session session = placement.getCustomData(Session.class);
                if (session == null || session.gui != gui) return;
                save(placement, gui.getInventory().getContents());
            });
    }

    private void onClose(final PlacedBlock placement, final Gui gui) {
        if (PlacedBlock.at(placement.block()) != placement) return;
        final Session session = placement.getCustomData(Session.class);
        if (session == null || session.gui != gui) return;
        save(placement, gui.getInventory().getContents());
        placement.block().getWorld().playSound(center(placement.block()), Sound.BLOCK_BARREL_CLOSE, SoundCategory.BLOCKS, 1f, 1f);
        if (!plugin.isEnabled()) return;
        // The closing player is still a viewer during the event.
        Bukkit.getScheduler().runTask(plugin, () -> {
                if (PlacedBlock.at(placement.block()) != placement) return;
                if (placement.getCustomData(Session.class) != session || session.gui != gui) return;
                if (!gui.getInventory().getViewers().isEmpty()) return;
                placement.setCustomData(Session.class, null);
                // Pay a bin which was open at midnight.
                final long today = today(Instant.now());
                if (placement.getTag().getOrDefault(PAID_DAY, PersistentDataType.LONG, today) < today) {
                    pay(placement, today);
                } else {
                    refresh(placement);
                }
            });
    }

    /** Close the menu for everyone and save it. */
    private static void closeSession(final PlacedBlock placement) {
        final Session session = placement.getCustomData(Session.class);
        if (session == null || session.gui == null) return;
        final Inventory inventory = session.gui.getInventory();
        for (HumanEntity viewer : List.copyOf(inventory.getViewers())) viewer.closeInventory();
        placement.setCustomData(Session.class, null);
        if (PlacedBlock.at(placement.block()) == placement) save(placement, inventory.getContents());
    }

    @Override
    public void onUnload(final PlacedBlock placement) {
        closeSession(placement);
    }

    @Override
    public void onRemoved(final PlacedBlock placement) {
        closeSession(placement);
    }

    @Override
    public void onCustomBlockDamage(final Player player, final PlacedBlock placement, final ItemStack item, final int ticks) {
        if (ticks < BREAK_TICKS || player.getGameMode() == GameMode.SPECTATOR) return;
        breakBin(player, placement);
    }

    /** Creative mode. */
    @Override
    public void onBlockBreak(final BlockBreakEvent event, final PlacedBlock placement) {
        event.setCancelled(true);
        breakBin(event.getPlayer(), placement);
    }

    /** Break the bin and drop it with its contents, like a chest. */
    private void breakBin(final Player player, final PlacedBlock placement) {
        final Block block = placement.block();
        if (PlacedBlock.at(block) != placement) return;
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, block)) return;
        closeSession(placement);
        final ItemStack[] items = load(placement.getTag());
        new PlayerBreakBlockEvent(player, block).callEvent();
        findModels(block).forEach(Display::remove);
        findLabels(block).forEach(Display::remove);
        blockRegistry().getPlacements().remove(block, blockType);
        block.setType(Material.AIR, false);
        final Location location = center(block);
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty()) block.getWorld().dropItemNaturally(location, item);
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(location, Mytems.SHIPPING_BIN.createItemStack());
        }
        block.getWorld().playSound(location, Sound.BLOCK_WOOD_BREAK, SoundCategory.BLOCKS, 1f, 0.8f);
        block.getWorld().spawnParticle(Particle.BLOCK, location, 24, 0.3, 0.3, 0.3, 0.0, Material.SPRUCE_PLANKS.createBlockData());
    }

    /** For admins: pay this bin now. */
    public ShippingValue.Payment payNow(final PlacedBlock placement) {
        closeSession(placement);
        return pay(placement, today(Instant.now()));
    }

    public static boolean isBin(final PlacedBlock placement) {
        return placement != null && placement.type().behavior() instanceof ShippingBin;
    }
}
