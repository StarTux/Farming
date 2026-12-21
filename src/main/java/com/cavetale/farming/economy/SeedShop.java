package com.cavetale.farming.economy;

import com.cavetale.farming.Farming;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.util.Gui;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
 * The seed shop sells the seeds of the current season. A chest menu
 * lists the tiers on offer, and each tier opens a trade menu.
 */
public final class SeedShop {
    private static final List<SeedTier> TIERS = List.of(SeedTier.STARTER, SeedTier.STEP, SeedTier.GOAL, SeedTier.TREE);
    private static final int[] TIER_SLOTS = {10, 12, 14, 16};

    private SeedShop() { }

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
            list.sort(Comparator.comparingInt((PlantVariety it) -> FarmPrices.of(it).seedValue())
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
            .title(text("Seed Shop · " + window.season().getDisplayName(), DARK_GREEN));
        int index = 0;
        for (SeedTier tier : TIERS) {
            final List<PlantVariety> varieties = offered.get(tier);
            if (varieties == null || varieties.isEmpty()) continue;
            final ItemStack icon = varieties.get(0).getPlantingItem().createIcon(List.of(
                    text(tier.displayName, GREEN),
                    text(tier.description, GRAY),
                    text(varieties.size() + (varieties.size() == 1 ? " seed" : " seeds") + " this season", GRAY),
                    textOfChildren(Mytems.MOUSE_LEFT, text(" Browse", GRAY))));
            gui.setItem(TIER_SLOTS[index++], icon, event -> {
                    if (!event.isLeftClick()) return;
                    openTier(player, tier, varieties);
                });
        }
        if (index == 0) {
            gui.setItem(13, Mytems.INFO_BUTTON.createIcon(List.of(text("Nothing to plant this season.", GRAY))));
        }
        gui.open(player);
        return true;
    }

    private static void openTier(final Player player, final SeedTier tier, final List<PlantVariety> varieties) {
        final Merchant merchant = Bukkit.createMerchant(text(tier.displayName, DARK_GREEN));
        merchant.setRecipes(recipes(varieties));
        // Clicking outside with an empty cursor goes back to the tier menu.
        final Gui gui = new Gui();
        gui.setEditable(true);
        gui.onClickOutside(event -> {
                if (!event.getCursor().isEmpty()) return;
                if (open(player)) player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 1f, 1f);
            });
        gui.map(player, player.openMerchant(merchant, true).getTopInventory());
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 1f, 1f);
    }

    /** One unlimited trade per seed: rubies, plus Emerald Coins if any. */
    public static List<MerchantRecipe> recipes(final List<PlantVariety> varieties) {
        final List<MerchantRecipe> recipes = new ArrayList<>();
        for (PlantVariety variety : varieties) {
            final FarmPrice price = FarmPrices.of(variety);
            final MerchantRecipe recipe = new MerchantRecipe(variety.getPlantingItem().createItemStack(), 0, Integer.MAX_VALUE, false);
            final List<ItemStack> ingredients = new ArrayList<>();
            ingredients.add(Mytems.RUBY.createItemStack(price.rubies()));
            if (price.emeraldCoins() > 0) ingredients.add(Mytems.EMERALD_COIN.createItemStack(price.emeraldCoins()));
            recipe.setIngredients(ingredients);
            recipes.add(recipe);
        }
        return recipes;
    }
}
