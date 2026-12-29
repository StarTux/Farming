package com.cavetale.farming;

import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.inspection.PlantOverview;
import com.cavetale.farming.stats.EndReason;
import com.cavetale.mytems.block.BlockBehavior;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Instant;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import static com.cavetale.farming.stats.FarmStats.stats;

/** One registered behavior per plant variety. */
public interface PlantBehavior extends BlockBehavior.Ticking {
    default BlockFace plantingFace() {
        return BlockFace.UP;
    }

    default boolean needsSeason() {
        return false;
    }

    /** Return a reason on failure or null after planting successfully. */
    String plant(Player player, Block support, Instant now);

    /** A brief summary for players, with whatever is wrong. */
    PlantOverview overview(PlacedBlock part, Instant now);

    /** Everything an admin needs to diagnose the plant. */
    PlantDebug debug(PlacedBlock part, Instant now);

    /** Parts and older plants have no ID, and a known reason was already recorded, so this only catches the rest. */
    @Override
    default void onRemoved(PlacedBlock placement) {
        stats().ended(placement.getTag(), EndReason.UNKNOWN);
    }

    void cheatGrowth(PlacedBlock placement, Instant now);

    /** Growth days covered by one drink at the root right now, or zero if the plant does not drink. */
    default int wateringDays(PlacedBlock root, Instant now) {
        return 0;
    }

    /** Work out whether something is wrong and show it. Call with the root placement. */
    default void refreshCondition(PlacedBlock root, Instant now) { }

    /** Show a condition on the plant until the next refresh. Return false if it cannot show any. */
    default boolean showCondition(PlacedBlock root, PlantCondition condition) {
        return showCondition(root, condition, PlantVariant.NORMAL);
    }

    /** Show a condition and texture variant until the next refresh. Plants without variants ignore them. */
    default boolean showCondition(PlacedBlock root, PlantCondition condition, PlantVariant variant) {
        return false;
    }
}
