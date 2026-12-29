package com.cavetale.farming;

import com.cavetale.farming.crop.CropBlock;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.economy.ShippingBin;
import com.cavetale.farming.economy.ShippingBinItem;
import com.cavetale.farming.pest.Weed;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.season.SeasonHud;
import com.cavetale.farming.season.SeasonSync;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.segment.GlowBerryRules;
import com.cavetale.farming.segment.GlowBerryVine;
import com.cavetale.farming.segment.PlantSegments;
import com.cavetale.farming.segment.Seaweed;
import com.cavetale.farming.segment.SeaweedRules;
import com.cavetale.farming.tree.FruitTree;
import com.cavetale.farming.tree.FruitTreeRules;
import com.cavetale.mytems.Mytems;
import com.cavetale.mytems.block.BlockRegistry;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.mytems.MytemsPlugin.registerMytem;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

@RequiredArgsConstructor
public final class Farming {
    private static Farming instance;
    @Getter private final JavaPlugin plugin;
    private final Map<PlantVariety, PlantBehavior> plants = new EnumMap<>(PlantVariety.class);
    private SeasonSync seasonSync;
    @Getter private Weed weed;
    @Getter private ShippingBin shippingBin;

    public void enable() {
        instance = this;
        seasonSync = new SeasonSync(plugin);
        seasonSync.enable();
        if (seasonSync.isSynchronized()) Bukkit.getPluginManager().registerEvents(new SeasonHud(seasonSync.getCycle()), plugin);
        registerItems();
        registerBlocks(blockRegistry());
        new FarmingCommand(plugin).enable();
        Bukkit.getPluginManager().registerEvents(new PlantSegments(), plugin);
        Bukkit.getPluginManager().registerEvents(new PlantConditions(plugin), plugin);
        for (final PlantVariety variety : plants.keySet()) {
            if (variety.getFruiting() instanceof Listener listener) {
                Bukkit.getPluginManager().registerEvents(listener, plugin);
            }
        }
        stats().enable(plugin);
    }

    void disable() {
        stats().disable();
    }

    private void registerItems() {
        registerMytem(plugin, new GreenThumb(Mytems.GREEN_THUMB));
        registerMytem(plugin, new FarmersAlmanac(Mytems.FARMERS_ALMANAC));
        registerMytem(plugin, new ShippingBinItem(Mytems.SHIPPING_BIN));
        for (final PlantVariety variety : PlantVariety.values()) {
            registerMytem(plugin, new PlantingItem(variety.getPlantingItem()));
        }
    }

    void registerBlocks(final BlockRegistry registry) {
        weed = new Weed(plugin, registry);
        shippingBin = new ShippingBin(plugin, registry);
        for (PlantVariety variety : PlantVariety.values()) {
            final PlantBehavior behavior = switch (variety.getRules()) {
            case CropRules rules -> new CropBlock(plugin, registry, variety, rules);
            case SeaweedRules rules -> new Seaweed(plugin, registry, variety, rules);
            case GlowBerryRules rules -> new GlowBerryVine(plugin, registry, variety, rules);
            case FruitTreeRules rules -> new FruitTree(plugin, registry, variety, rules);
            default -> throw new IllegalArgumentException("Missing plant behavior for " + variety);
            };
            plants.put(variety, behavior);
        }
    }

    public static Farming farming() {
        return instance;
    }

    public static SeasonCycle seasons() {
        return instance.seasonSync.getCycle();
    }

    public static SeasonCycle.Window setSeason(final SeasonWindow window, final Instant now) {
        return instance.seasonSync.set(window, now);
    }

    public static SeasonCycle.Window fakeSeason(final SeasonWindow window, final Instant now) {
        return instance.seasonSync.fake(window, now);
    }

    public PlantBehavior getPlant(final PlantVariety variety) {
        return plants.get(variety);
    }

    public CropBlock getCrop(final PlantVariety variety) {
        return getPlant(variety) instanceof CropBlock crop ? crop : null;
    }

    public FruitTree getFruitTree(final PlantVariety variety) {
        return getPlant(variety) instanceof FruitTree tree ? tree : null;
    }
}
