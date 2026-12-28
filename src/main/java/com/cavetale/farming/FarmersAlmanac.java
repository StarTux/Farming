package com.cavetale.farming;

import com.cavetale.farming.crop.CropPests;
import com.cavetale.farming.crop.Pollination;
import com.cavetale.mytems.Mytem;
import com.cavetale.mytems.Mytems;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import static com.cavetale.core.font.Unicode.tiny;
import static com.cavetale.mytems.util.Items.tooltip;
import static net.kyori.adventure.text.Component.newline;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * A book about pests and other important mechanics: causes,
 * prevention and cures. Farming owns the content, so the book opens
 * with the current text whenever it is read.
 */
@Getter
@RequiredArgsConstructor
public final class FarmersAlmanac implements Mytem {
    /** Each page holds about 14 lines of 19 characters. */
    static final List<Chapter> CHAPTERS = List.of(
        new Chapter("Field Layout", List.of(
                        "Plant beds two wide, with a path between them.",
                        "Crop diseases only spread to plants which touch, even at a corner.",
                        "Grow another crop in the next bed.")),
        new Chapter("Watering", List.of(
                        "Most crops drink. Water them with a watering can before the soil dries. Rain counts too.",
                        "A dry plant stops growing.")),
        new Chapter("Nether and End", List.of(
                        "Nether crops eat Magma Cream, End crops Popped Chorus Fruit. Right-click a plant to feed it.",
                        "Cave crops drink water. Water the block a glow berry vine hangs from.")),
        new Chapter("Seasons", List.of(
                        "In its favorite climate, a plant's season starts a few days earlier and ends a few days later.",
                        "Out of season, annuals die and perennials rest.")),
        new Chapter("Bugs", List.of(
                        "Cause: many of one crop within " + CropPests.FIELD_RADIUS + " blocks.",
                        "Prevent: mix crops, plant flowers or the right companions nearby.",
                        "Cure: Pesticide. Bugs eat the next harvest.")),
        new Chapter("Mildew", List.of(
                        "Cause: rain, shade, weeds, or plants on all 8 sides.",
                        "Prevent: sun, weeding, one side left open.",
                        "Cure: Fungicide, or a few dry, sunny days. It stalls growth.")),
        new Chapter("Withering", List.of(
                        "Cause: soul sand, soul soil or wither roses nearby.",
                        "Cure: cut it back with shears before it kills the plant.")),
        new Chapter("Rabbits", List.of(
                        "Cause: the edges of a field.",
                        "Prevent: a tame dog or cat, or onions, garlic or leeks nearby.",
                        "Cure: fill the burrow with a shovel.")),
        new Chapter("Crows", List.of(
                        "Cause: a harvest left ripe for a day. Big fields draw more.",
                        "Prevent: pick promptly. A scarecrow, an armor stand with a helmet and a chestplate, keeps them away.")),
        new Chapter("Root Rot", List.of(
                        "Cause: water within " + CropPests.WATER_RADIUS + " blocks of berries, grapes, tea or coffee.",
                        "Cure: Root Tonic, or cut it back to a sprout with shears. Pulling it spoils the soil.")),
        new Chapter("Pollination", List.of(
                        "Berries, pitaya, coffee, grapes and tea flower while they fruit.",
                        "Bees within " + Pollination.BEE_RADIUS + " blocks or a Pollinator Brush pollinate them. Without, they yield less.")),
        new Chapter("Blight", List.of(
                        "Cause: rain on fruit trees. Pale, scorched leaves bear no fruit and spread it, even to other trees.",
                        "Cure: Blight Treatment, or cut every pale leaf.")),
        new Chapter("Bark Beetles", List.of(
                        "Cause: summer, big trees. They spread to trees of the same kind.",
                        "Prevent: mix and space trees.",
                        "Cure: Bark Spray, or cut the stripped wood and all it carries."))
    );

    record Chapter(String title, List<String> paragraphs) { }

    private final Mytems key;
    private final Component displayName = text("Farmer's Almanac", GREEN);
    private ItemStack prototype;

    @Override
    public void enable() {
        prototype = new ItemStack(key.material);
        tooltip(
            prototype,
            displayName,
            text(tiny("pests, causes and cures"), GRAY),
            textOfChildren(
                Mytems.MOUSE_RIGHT,
                text(tiny(" read"), GRAY)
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
        event.setCancelled(true);
        player.openBook(book());
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 1f, 1f);
    }

    static Book book() {
        final List<Component> pages = new ArrayList<>();
        final List<Component> contents = new ArrayList<>();
        contents.add(text("Farmer's Almanac", DARK_GREEN, TextDecoration.BOLD));
        for (int i = 0; i < CHAPTERS.size(); i += 1) {
            contents.add(newline());
            contents.add(text(CHAPTERS.get(i).title(), DARK_BLUE).clickEvent(ClickEvent.changePage(i + 2)));
        }
        pages.add(textOfChildren(contents.toArray(Component[]::new)));
        for (Chapter chapter : CHAPTERS) {
            final List<Component> page = new ArrayList<>();
            page.add(text(chapter.title(), DARK_GREEN, TextDecoration.BOLD));
            for (String paragraph : chapter.paragraphs()) {
                page.add(newline());
                page.add(newline());
                page.add(text(paragraph, BLACK));
            }
            pages.add(textOfChildren(page.toArray(Component[]::new)));
        }
        return Book.book(text("Farmer's Almanac"), text("Cavetale"), pages);
    }
}
