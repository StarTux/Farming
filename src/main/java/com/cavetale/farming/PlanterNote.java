package com.cavetale.farming;

import com.cavetale.core.playercache.PlayerCache;
import com.cavetale.mytems.Mytems;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.persistence.PersistentDataContainer;
import static net.kyori.adventure.text.Component.space;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.WHITE;

/** The line of Green Thumb which names the planter. It gives them no rights to the plant. */
final class PlanterNote {
    private PlanterNote() { }

    /** Return null for plants from before planters were saved. */
    static Component of(final PersistentDataContainer tag, final Instant now) {
        final UUID planter = FarmingKeys.PLANTER.getUniqueId(tag);
        if (planter == null) return null;
        final String name = PlayerCache.nameForUuid(planter);
        final String time = ago(Duration.between(FarmingKeys.PLANTED.getInstant(tag), now));
        return textOfChildren(
            space(),
            Mytems.INFO_BUTTON,
            text(" Planted by ", GRAY),
            text(name != null ? name : "an unknown farmer", WHITE),
            text(", " + time, GRAY)
        );
    }

    static String ago(final Duration duration) {
        if (duration.toDays() > 0L) return count(duration.toDays(), "day");
        if (duration.toHours() > 0L) return count(duration.toHours(), "hour");
        if (duration.toMinutes() > 0L) return count(duration.toMinutes(), "minute");
        return "just now";
    }

    private static String count(final long amount, final String unit) {
        return amount + " " + unit + (amount == 1L ? "" : "s") + " ago";
    }
}
