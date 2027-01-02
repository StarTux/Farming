package com.cavetale.farming;

import com.cavetale.farming.season.GrowingSeason;
import com.cavetale.mytems.Mytems;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import static com.cavetale.core.font.Unicode.tiny;
import static com.cavetale.mytems.util.Text.ITEM_LORE_WIDTH;
import static net.kyori.adventure.text.Component.empty;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

/**
 * Shared formatting for seed tooltips. Rules and fruiting requirements
 * add paragraphs of instructions and labeled traits, such as seasons
 * and the favorite climate. Paragraphs are separated by empty lines
 * and the traits by a divider.
 *
 * Paragraphs may highlight words with {@link #key(Object)} or
 * {@link #warning(String)} and show mouse buttons with {@link #RIGHT_CLICK} and {@link #LEFT_CLICK}.
 */
public final class PlantLore {
    /** Matches the frame of the farming tooltip style. */
    public static final TextColor DIVIDER_COLOR = TextColor.color(0x4A7C26);
    public static final String RIGHT_CLICK = "\u0004";
    public static final String LEFT_CLICK = "\u0005";
    private static final char KEY_START = '\u0002';
    private static final char KEY_END = '\u0003';
    private static final char WARNING_START = '\u0006';
    private static final TextColor TEXT_COLOR = GRAY;
    private static final TextColor KEY_COLOR = WHITE;
    private static final TextColor WARNING_COLOR = RED;
    /** A mouse icon is about as wide as two letters. */
    private static final int ICON_LENGTH = 2;
    /**
     * A space advances 4 pixels. The widest wrapped seed lines
     * measure about 172 pixels, so 43 spaces span them without
     * widening the tooltip.
     */
    private static final Component DIVIDER = text(" ".repeat(43), DIVIDER_COLOR)
        .decorate(TextDecoration.STRIKETHROUGH);
    private final Component header;
    private final List<List<Component>> paragraphs = new ArrayList<>();
    private final List<Component> traits = new ArrayList<>();

    public PlantLore(final Component header) {
        this.header = header;
    }

    /** Highlight a key word or value in a paragraph. */
    public static String key(final Object value) {
        return KEY_START + String.valueOf(value) + KEY_END;
    }

    /** Color a warning in a paragraph. */
    public static String warning(final String value) {
        return WARNING_START + value + KEY_END;
    }

    /** One paragraph of instructions, separated from the others by an empty line. */
    public void paragraph(final String text) {
        paragraphs.add(wrap(text));
    }

    /** The growing season and its favorite climate. */
    public void plantingWindows(final GrowingSeason growingSeason) {
        season("growing season", growingSeason);
        inlineTrait("favorite climate", text(growingSeason.favoriteClimate().getDisplayName()));
    }

    /** A labeled season, such as when a plant bears fruit. */
    public void season(final String label, final GrowingSeason season) {
        trait(label, season.describe());
    }

    private void trait(final String label, final String value) {
        trait(label, text(value));
    }

    void trait(final String label, final Component value) {
        traits.add(text(tiny(label), DARK_GRAY));
        traits.add(value.colorIfAbsent(WHITE));
    }

    /** A trait short enough to share the line with its label. */
    void inlineTrait(final String label, final Component value) {
        traits.add(textOfChildren(text(tiny(label) + " ", DARK_GRAY), value.colorIfAbsent(WHITE)));
    }

    public static String growthTime(final int days) {
        return days + (days == 1 ? " day" : " days");
    }

    List<Component> lines() {
        final List<Component> lines = new ArrayList<>();
        lines.add(header);
        for (List<Component> paragraph : paragraphs) {
            if (lines.size() > 1) lines.add(empty());
            lines.addAll(paragraph);
        }
        if (!traits.isEmpty()) {
            lines.add(DIVIDER);
            lines.addAll(traits);
        }
        return lines;
    }

    /** Wrap like Text.wrapLore, counting only visible characters. */
    static List<Component> wrap(final String text) {
        final List<Component> lines = new ArrayList<>();
        TextComponent.Builder line = text().color(TEXT_COLOR);
        int length = 0;
        TextColor highlight = null;
        for (String word : text.split(" ")) {
            final int wordLength = visibleLength(word);
            if (length > 0 && length + 1 + wordLength > ITEM_LORE_WIDTH) {
                lines.add(line.build());
                line = text().color(TEXT_COLOR);
                length = 0;
            }
            if (length > 0) {
                line.append(text(" "));
                length += 1;
            }
            final StringBuilder run = new StringBuilder();
            for (char c : word.toCharArray()) {
                if (!isMarkup(c) && !isIcon(c)) {
                    run.append(c);
                    continue;
                }
                appendRun(line, run, highlight);
                if (c == KEY_START) {
                    highlight = KEY_COLOR;
                } else if (c == WARNING_START) {
                    highlight = WARNING_COLOR;
                } else if (c == KEY_END) {
                    highlight = null;
                } else {
                    line.append(c == RIGHT_CLICK.charAt(0) ? Mytems.MOUSE_RIGHT : Mytems.MOUSE_LEFT);
                }
            }
            appendRun(line, run, highlight);
            length += wordLength;
        }
        lines.add(line.build());
        return lines;
    }

    private static void appendRun(final TextComponent.Builder line, final StringBuilder run, final TextColor highlight) {
        if (run.isEmpty()) return;
        line.append(highlight != null ? text(run.toString(), highlight) : text(run.toString()));
        run.setLength(0);
    }

    private static boolean isMarkup(final char c) {
        return c == KEY_START || c == KEY_END || c == WARNING_START;
    }

    private static boolean isIcon(final char c) {
        return c == RIGHT_CLICK.charAt(0) || c == LEFT_CLICK.charAt(0);
    }

    private static int visibleLength(final String word) {
        int result = 0;
        for (char c : word.toCharArray()) {
            if (isIcon(c)) {
                result += ICON_LENGTH;
            } else if (!isMarkup(c)) {
                result += 1;
            }
        }
        return result;
    }
}
