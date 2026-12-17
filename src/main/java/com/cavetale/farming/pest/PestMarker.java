package com.cavetale.farming.pest;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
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
public final class PestMarker {
    private static final List<PestModel> MARKERS = List.of(PestModel.BUG, PestModel.BURROW);

    private PestMarker() { }

    public static PestModel of(final Pest pest) {
        if (pest == null) return null;
        return switch (pest) {
        case BUGS -> PestModel.BUG;
        case RABBITS -> PestModel.BURROW;
        default -> null;
        };
    }

    private static Location location(final Block root, final PestModel model) {
        return model == PestModel.BUG
            ? root.getLocation().add(0.65, 1.35, 0.35)
            : root.getLocation().add(0.78, 1.0, 0.78);
    }

    /** Show the wanted marker, or none, and remove all others. The root must be a placement with loaded entities. */
    public static void show(final Block root, final PestModel wanted) {
        for (final PestModel model : MARKERS) {
            final Location location = location(root, model);
            final List<ItemDisplay> found = blockRegistry().getPlacements().getRenderers()
                .findItemDisplays(root, location, display -> model.isModelOf(display.getItemStack()))
                .stream()
                .filter(display -> model.isModelOf(display.getItemStack()))
                .toList();
            final int keep = model == wanted ? 1 : 0;
            for (int i = keep; i < found.size(); i += 1) {
                found.get(i).remove();
            }
            if (keep == 1 && found.isEmpty()) spawn(root, model, location);
        }
    }

    private static void spawn(final Block root, final PestModel model, final Location location) {
        root.getWorld().spawn(location, ItemDisplay.class, display -> {
                final ItemStack item = new ItemStack(Material.SHORT_GRASS);
                item.setData(DataComponentTypes.ITEM_MODEL, model.getNamespacedKey());
                display.setItemStack(item);
                final Vector3f scale = model == PestModel.BUG
                    ? new Vector3f(0.3f, 0.3f, 0.3f)
                    : new Vector3f(0.4f, 0.1f, 0.4f);
                display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), scale, new Quaternionf()));
                if (model == PestModel.BUG) display.setBillboard(Display.Billboard.CENTER);
                blockRegistry().getPlacements().getRenderers().bind(display, root);
            });
    }
}
