package com.cavetale.farming.economy;

import com.cavetale.core.font.GuiOverlay;
import com.cavetale.farming.Farming;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.util.Gui;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * The seed shop sells the seeds of the current season and farming
 * tools. A chest menu lists the seed tiers on offer and the tools,
 * and each opens a trade menu. Starters have two buttons, one for each
 * currency.
 */
public final class SeedShop {
    private static final List<SeedTier> TIERS = List.of(SeedTier.STARTER, SeedTier.STEP, SeedTier.GOAL, SeedTier.TREE);
    private static final int[] SECTION_SLOTS = {10, 11, 12, 13, 14};
    private static final int TOOLS_SLOT = 16;
    /**
     * Everyday care costs rubies. Upgrades cost Emerald Coins. The
     * everyday sprays take either, so a farmer without rubies can still
     * treat pests.
     */
    public static final List<ToolPrice> TOOLS = List.of(
        new ToolPrice(Mytems.GREEN_THUMB, null, 4, 0),
        new ToolPrice(Mytems.SHIPPING_BIN, null, 5, 0),
        new ToolPrice(Mytems.WATERING_CAN, null, 8, 0),
        new ToolPrice(Mytems.GOLDEN_WATERING_CAN, Mytems.WATERING_CAN, 0, 20),
        new ToolPrice(Mytems.PESTICIDE, null, 3, 0),
        new ToolPrice(Mytems.PESTICIDE, null, 0, 1),
        new ToolPrice(Mytems.FUNGICIDE, null, 3, 0),
        new ToolPrice(Mytems.FUNGICIDE, null, 0, 1),
        new ToolPrice(Mytems.ROOT_TONIC, null, 0, 4),
        new ToolPrice(Mytems.POLLINATOR_BRUSH, null, 0, 3),
        new ToolPrice(Mytems.BLIGHT_TREATMENT, null, 0, 6),
        new ToolPrice(Mytems.BARK_SPRAY, null, 0, 6),
        new ToolPrice(Mytems.FARMERS_ALMANAC, null, 1, 0));

    /**
     * A tool for sale. An upgrade takes the lesser tool in trade. A
     * trade has room for two ingredients.
     */
    public record ToolPrice(Mytems item, Mytems tradeIn, int rubies, int emeraldCoins) { }

    /** Open trade menus. They disappear with their last viewer. */
    private static final Set<Merchant> SHOPS = Collections.newSetFromMap(new WeakHashMap<>());

    private SeedShop() { }

    /** Tell trades of this shop from those of other merchants. */
    public static boolean isShop(final Merchant merchant) {
        return SHOPS.contains(merchant);
    }

    /** Seeds on offer now, by tier and cheapest first. Null while the season is unknown. */
    public static Map<SeedTier, List<PlantVariety>> offered(final Instant now) {
        final SeasonCycle.Window window = Farming.seasons().current(now);
        if (window == null) return null;
        final double daysLeft = Duration.between(now, window.endsAt()).toMinutes() / (24.0 * 60.0);
        final Map<SeedTier, List<PlantVariety>> result = new EnumMap<>(SeedTier.class);
        for (PlantVariety variety : SeedAvailability.offered(window.season(), daysLeft)) {
            result.computeIfAbsent(SeedTier.of(variety), tier -> new ArrayList<>()).add(variety);
        }
        for (List<PlantVariety> list : result.values()) {
            list.sort(Comparator.comparingDouble((PlantVariety it) -> FarmPrices.of(it).coinsPerSeed())
                      .thenComparing(PlantVariety::getDisplayName));
        }
        return result;
    }

    /** Open the tier menu. Return false while the season is unknown. */
    public static boolean open(final Player player) {
        final Instant now = Instant.now();
        final Map<SeedTier, List<PlantVariety>> offered = offered(now);
        if (offered == null) return false;
        final SeasonCycle.Window window = Farming.seasons().current(now);
        final Gui gui = new Gui()
            .rows(3)
            .layer(GuiOverlay.BLANK, GREEN)
            .layer(GuiOverlay.TITLE_BAR, DARK_GREEN)
            .title(text("Seed Shop · " + window.season().getDisplayName(), WHITE));
        int index = 0;
        for (SeedTier tier : TIERS) {
            final List<PlantVariety> varieties = offered.get(tier);
            if (varieties == null || varieties.isEmpty()) continue;
            if (tier == SeedTier.STARTER) {
                addSection(gui, SECTION_SLOTS[index++], player, tier.displayName, tier.description,
                           "One seed for rubies", starterRecipes(varieties));
                addSection(gui, SECTION_SLOTS[index++], player, "Starter Bundles", tier.description,
                           "Four seeds for Emerald Coins", recipes(varieties));
            } else {
                addSection(gui, SECTION_SLOTS[index++], player, tier.displayName, tier.description,
                           "For Emerald Coins and rubies", recipes(varieties));
            }
        }
        if (index == 0) {
            gui.setItem(SECTION_SLOTS[0], Mytems.INFO_BUTTON.createIcon(List.of(text("Nothing to plant this season.", GRAY))));
        }
        final ItemStack toolsIcon = Mytems.WATERING_CAN.createIcon(List.of(
                text("Farming Tools", GREEN),
                text("The shipping bin, watering, plant care,", GRAY),
                text("pest control and the Farmer's Almanac.", GRAY),
                textOfChildren(Mytems.MOUSE_LEFT, text(" Browse", GRAY))));
        gui.setItem(TOOLS_SLOT, toolsIcon, event -> {
                if (!event.isLeftClick()) return;
                openTrades(player, text("Farming Tools", DARK_GREEN), toolRecipes());
            });
        gui.open(player);
        return true;
    }

    /** Add the button of one trade menu. Its icon is the cheapest seed. */
    private static void addSection(final Gui gui, final int slot, final Player player,
                                   final String name, final String description, final String price,
                                   final List<MerchantRecipe> recipes) {
        final ItemStack cheapest = recipes.get(0).getResult();
        final ItemStack icon = Mytems.forItem(cheapest).createIcon(List.of(
                text(name, GREEN),
                text(description, GRAY),
                text(price, GRAY),
                text(recipes.size() + (recipes.size() == 1 ? " seed" : " seeds") + " this season", GRAY),
                textOfChildren(Mytems.MOUSE_LEFT, text(" Browse", GRAY))));
        icon.setAmount(cheapest.getAmount());
        gui.setItem(slot, icon, event -> {
                if (!event.isLeftClick()) return;
                openTrades(player, text(name, DARK_GREEN), recipes);
            });
    }

    private static void openTrades(final Player player, final Component title, final List<MerchantRecipe> recipes) {
        final Merchant merchant = Bukkit.createMerchant(title);
        merchant.setRecipes(recipes);
        SHOPS.add(merchant);
        // Clicking outside with an empty cursor goes back to the main menu.
        final Gui gui = new Gui();
        gui.setEditable(true);
        gui.onClickOutside(event -> {
                if (!event.getCursor().isEmpty()) return;
                if (open(player)) player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 1f, 1f);
            });
        gui.map(player, player.openMerchant(merchant, true).getTopInventory());
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 1f, 1f);
    }

    /** Unlimited trades of single starter seeds for rubies. */
    public static List<MerchantRecipe> starterRecipes(final List<PlantVariety> varieties) {
        final List<MerchantRecipe> recipes = new ArrayList<>();
        for (PlantVariety variety : varieties) {
            recipes.add(recipe(variety.getPlantingItem(), 1, null, FarmPrices.of(variety).rubies(), 0));
        }
        return recipes;
    }

    /** Unlimited trades for Emerald Coins, plus the rubies of the later tiers. */
    public static List<MerchantRecipe> recipes(final List<PlantVariety> varieties) {
        final List<MerchantRecipe> recipes = new ArrayList<>();
        for (PlantVariety variety : varieties) {
            final FarmPrice price = FarmPrices.of(variety);
            recipes.add(recipe(variety.getPlantingItem(), price.bundle(), null, price.tier().extraRubies, price.emeraldCoins()));
        }
        return recipes;
    }

    public static List<MerchantRecipe> toolRecipes() {
        final List<MerchantRecipe> recipes = new ArrayList<>();
        for (ToolPrice tool : TOOLS) {
            recipes.add(recipe(tool.item(), 1, tool.tradeIn(), tool.rubies(), tool.emeraldCoins()));
        }
        return recipes;
    }

    private static MerchantRecipe recipe(final Mytems item, final int amount, final Mytems tradeIn,
                                         final int rubies, final int emeraldCoins) {
        final MerchantRecipe recipe = new MerchantRecipe(item.createItemStack(amount), 0, Integer.MAX_VALUE, false);
        final List<ItemStack> ingredients = new ArrayList<>();
        if (tradeIn != null) ingredients.add(tradeIn.createItemStack());
        if (rubies > 0) ingredients.add(Mytems.RUBY.createItemStack(rubies));
        if (emeraldCoins > 0) ingredients.add(Mytems.EMERALD_COIN.createItemStack(emeraldCoins));
        recipe.setIngredients(ingredients);
        return recipe;
    }
}
