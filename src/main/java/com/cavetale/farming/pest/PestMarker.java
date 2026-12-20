package com.cavetale.farming.pest;

import com.cavetale.mytems.Mytems;
import com.cavetale.worldmarker.entity.EntityMarker;
import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;

/**
 * A small display at the foot of a crop which shows a pest without
 * particles: a bug on the leaves or a rabbit burrow.
 */
@RequiredArgsConstructor
public enum PestMarker {
    BUG(0.65, 1.35, 0.35, 0.3f, 0.3f, Display.Billboard.CENTER),
    BURROW(0.78, 1.0, 0.78, 0.4f, 0.1f, Display.Billboard.FIXED),
    ;

    private final double x;
    private final double y;
    private final double z;
    private final float width;
    private final float height;
    private final Display.Billboard billboard;

    public static PestMarker of(final Pest pest) {
        if (pest == null) return null;
        return switch (pest) {
        case BUGS -> BUG;
        case RABBITS -> BURROW;
        default -> null;
        };
    }

    private ItemStack createItem() {
        return switch (this) {
        case BUG -> Mytems.BUG.createIcon();
        case BURROW -> new ItemStack(Material.COARSE_DIRT);
        };
    }

    /** Show the wanted marker, or none, and remove all others. The root must be a placement with loaded entities. */
    public static void show(final Block root, final PestMarker wanted) {
        final ItemStack item = wanted != null ? wanted.createItem() : null;
        final Location center = root.getLocation().add(0.5, 1.25, 0.5);
        boolean found = false;
        for (final ItemDisplay display : blockRegistry().getPlacements().getRenderers()
                 .findNearby(root, center, ItemDisplay.class, ignored -> false)) {
            // The plant carries the id of its harvest. Markers have none.
            if (EntityMarker.hasId(display)) continue;
            if (!found && item != null && item.isSimilar(display.getItemStack())) {
                found = true;
            } else {
                display.remove();
            }
        }
        if (wanted != null && !found) wanted.spawn(root, item);
    }

    private void spawn(final Block root, final ItemStack item) {
        root.getWorld().spawn(root.getLocation().add(x, y, z), ItemDisplay.class, display -> {
                display.setItemStack(item);
                display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(width, height, width), new Quaternionf()));
                display.setBillboard(billboard);
                blockRegistry().getPlacements().getRenderers().bind(display, root);
            });
    }
}
