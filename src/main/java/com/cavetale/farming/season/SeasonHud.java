package com.cavetale.farming.season;

import com.cavetale.core.event.hud.PlayerHudEvent;
import com.cavetale.core.event.hud.PlayerHudPriority;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import static com.cavetale.core.font.Unicode.tiny;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.TextColor.color;

/**
 * The season and its remaining time in the player list header,
 * just above the server time.
 */
@RequiredArgsConstructor
public final class SeasonHud implements Listener {
    private static final Map<Season, TextColor> COLORS = Map.of(
        Season.SPRING, color(0x8ee05a),
        Season.SUMMER, color(0xffd447),
        Season.FALL, color(0xf08a3c),
        Season.WINTER, color(0xa8dcff)
    );
    private final SeasonCycle cycle;

    @EventHandler
    private void onPlayerHud(final PlayerHudEvent event) {
        final Instant now = Instant.now();
        final SeasonCycle.Window window = cycle.current(now);
        if (window == null) return;
        final SeasonWindow season = window.season();
        event.header(PlayerHudPriority.LOW, List.of(textOfChildren(
                    text(tiny("season "), GRAY),
                    text(season.getDisplayName(), colorOf(season.getSeason())),
                    text(" for " + remaining(Duration.between(now, window.endsAt())), GRAY))));
    }

    public static TextColor colorOf(final Season season) {
        return COLORS.get(season);
    }

    /** Whole days, or hours once one day or less is left. Round up so it never reads zero. */
    static String remaining(final Duration duration) {
        final long hours = Math.max(1L, (duration.toMinutes() + 59L) / 60L);
        if (hours <= 24L) return hours == 1L ? "1 hour" : hours + " hours";
        final long days = (hours + 23L) / 24L;
        return days + " days";
    }
}
