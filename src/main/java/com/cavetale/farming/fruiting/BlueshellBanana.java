package com.cavetale.farming.fruiting;

import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.PlantLore;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.tree.FruitTree;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataContainer;
import static com.cavetale.farming.Farming.farming;
import static com.cavetale.farming.FarmingKeys.BLUESHELL_POINTS;
import static com.cavetale.farming.PlantLore.key;
import static com.cavetale.farming.inspection.PlantDebug.field;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

public final class BlueshellBanana implements FruitingRequirement, Listener {
    public static final int RADIUS = 8;
    public static final int COST = 3;
    public static final int CAPACITY = 12;
    private static final Color BLUE = Color.fromRGB(0x329aff);

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void onEntityDeath(final EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Enemy) || event.getEntity().getKiller() == null) return;
        final FruitTree tree = farming().getFruitTree(PlantVariety.BLUESHELL_BANANA);
        final Location death = event.getEntity().getLocation();
        final List<Block> roots = blockRegistry().getPlacements().nearbyRoots(tree, death, RADIUS);
        roots.removeIf(root -> !canReceive(tree, root));
        if (roots.isEmpty()) return;
        final Block root = roots.get(ThreadLocalRandom.current().nextInt(roots.size()));
        blockRegistry().getPlacements().editTag(root, tag -> {
                BLUESHELL_POINTS.setInt(tag, points(tag) + 1);
                return true;
            });
        final Location target = root.getLocation().add(0.5, 1.5, 0.5);
        final Location start = event.getEntity().getEyeLocation();
        for (int ticks = 8; ticks <= 16; ticks += 2) {
            start.getWorld().spawnParticle(Particle.TRAIL, start, 1, 0.12, 0.12, 0.12, 0.0, new Particle.Trail(target, BLUE, ticks));
        }
        target.getWorld().playSound(target, Sound.BLOCK_SCULK_CHARGE, SoundCategory.MASTER, 0.35f, 1.3f);
    }

    private boolean canReceive(final FruitTree tree, final Block root) {
        final PersistentDataContainer tag = blockRegistry().getPlacements().getTag(root);
        return tag != null && !FarmingKeys.LOCKED.getBoolean(tag) && points(tag) < CAPACITY && tree.isMature(root, tag);
    }

    static int points(final PersistentDataContainer tag) {
        return BLUESHELL_POINTS.getInt(tag, 0);
    }

    @Override
    public boolean isSatisfied(final PersistentDataContainer tag) {
        return points(tag) >= COST;
    }

    @Override
    public void consume(final PersistentDataContainer tag) {
        BLUESHELL_POINTS.setInt(tag, points(tag) - COST);
    }

    @Override
    public String craving() {
        return "Thirsting for battle";
    }

    @Override
    public void debug(final PersistentDataContainer tag, final PlantDebug debug) {
        debug.row(field("Kill points", points(tag) + "/" + CAPACITY), field("Per bunch", COST), field("Radius", RADIUS));
    }

    @Override
    public void addLore(final PlantLore lore) {
        lore.paragraph("Kill " + key("hostile mobs") + " within " + key(RADIUS + " blocks") + " of the root."
                       + " Each kill gives one nearby mature tree a point. Stores up to " + key(CAPACITY)
                       + " points and spends " + key(COST) + " per bunch.");
    }
}
