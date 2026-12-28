package com.cavetale.farming.inspection;

import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.economy.ShippingValue;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.mytems.Mytems;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import static net.kyori.adventure.text.Component.space;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * What Green Thumb tells a player: how the plant is doing and whatever is wrong with it.
 * Growth stages, counters and light levels belong in PlantDebug.
 */
@RequiredArgsConstructor
public final class PlantOverview {
    private final PlantVariety variety;
    private final List<Component> problems = new ArrayList<>();
    private final List<Component> notes = new ArrayList<>();
    private Component status = text("Growing well", GREEN);

    private PlantOverview status(final String value, final TextColor color) {
        status = text(value, color);
        return this;
    }

    public PlantOverview growing(final String value) {
        return status(value, GREEN);
    }

    public PlantOverview ready() {
        return status("Ready to harvest", GOLD);
    }

    /** Nothing is wrong and there is nothing to do. */
    public PlantOverview idle(final String value) {
        return status(value, GRAY);
    }

    public PlantOverview resting(final SeasonWindow until) {
        return idle(until == null ? "Resting" : "Resting until " + until.getDisplayName());
    }

    /** A special craving of this variety. Hint at it and leave the details to discovery. */
    public PlantOverview craving(final String value) {
        return status(value, LIGHT_PURPLE);
    }

    /** Add the most urgent problem first. Any problem takes the place of the status. */
    public PlantOverview problem(final String value) {
        // The rules phrase their problems as sentences.
        final String phrase = value.endsWith(".") ? value.substring(0, value.length() - 1) : value;
        problems.add(
            textOfChildren(
                space(),
                Mytems.NO,
                space(),
                text(phrase, YELLOW)
            )
        );
        return this;
    }

    public PlantOverview note(final Component value) {
        notes.add(
            textOfChildren(
                space(),
                Mytems.INFO_BUTTON,
                space(),
                value
            )
        );
        return this;
    }

    public PlantOverview note(final String value) {
        return note(text(value, GRAY));
    }

    public boolean hasProblems() {
        return !problems.isEmpty();
    }

    /** Time until the plant goes thirsty, including water waiting in the soil. */
    public PlantOverview water(final Duration remaining, final boolean reserve) {
        return water(remaining, reserve, "water");
    }

    /** Water or the item a Nether or End crop is fed. */
    public PlantOverview water(final Duration remaining, final boolean reserve, final String supply) {
        if (remaining.isZero()) return problem("Needs " + supply);
        note(
            textOfChildren(
                text(supply.equals("water") ? "Dry in " : "Hungry in ", GRAY),
                text(approximate(remaining), AQUA)
            )
        );
        if (!reserve) {
            note("Room for more " + supply);
        }
        return this;
    }

    /** Growth days would be misleading here. Players plan their next visit in real time. */
    static String approximate(final Duration duration) {
        final long minutes = Math.round(duration.toSeconds() / 300.0) * 5L;
        if (minutes < 5L) return "a few minutes";
        if (minutes < 60L) return "about " + minutes + " minutes";
        final long halves = Math.round(duration.toSeconds() / 1800.0);
        if (halves <= 2L) return "about 1 hour";
        return "about " + halves / 2L + (halves % 2L == 0L ? "" : "½") + " hours";
    }

    /** The seed is planted, so its tooltip is shown when hovering over its icon and name. */
    private Component headline(final Component value) {
        return textOfChildren(
            textOfChildren(
                variety.getPlantingItem(),
                text(variety.getDisplayName(), GREEN)
            ).hoverEvent(variety.getPlantingItem().createItemStack().asHoverEvent()),
            text(" · ", DARK_GRAY),
            value
        );
    }

    public List<Component> lines() {
        final List<Component> lines = new ArrayList<>();
        lines.add(headline(hasProblems() ? text("Struggling", RED) : status));
        lines.addAll(problems);
        lines.addAll(notes);
        final Component sale = ShippingValue.describe(variety);
        if (sale != null) {
            // Seed lore already names the yield, but it is not visible here.
            final String amount = variety.getRules() instanceof CropRules rules
                ? ", " + rules.yield().describe() + " per harvest"
                : "";
            lines.add(textOfChildren(space(), Mytems.INFO_BUTTON, text(" Sells for ", GRAY), sale.colorIfAbsent(WHITE), text(amount, GRAY)));
        }
        return lines;
    }

    /** Decorative plants need nothing. */
    public List<Component> lockedLines() {
        return List.of(
            headline(text("Growth locked", GRAY)),
            textOfChildren(
                space(),
                Mytems.INFO_BUTTON,
                text(" Breaking this plant drops nothing", GRAY)
            )
        );
    }
}
