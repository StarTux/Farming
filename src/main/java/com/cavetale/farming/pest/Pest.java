package com.cavetale.farming.pest;

import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import static com.cavetale.core.util.CamelCase.toCamelCase;

/**
 * Anything that troubles a crop, in the broad sense of integrated
 * pest management: insects, disease and animals. Weeds grow on the
 * soil and are handled by {@link Weed}.
 */
@Getter
@RequiredArgsConstructor
public enum Pest {
    /** Teaches crop mixing. Eats the next harvest. */
    BUGS(true, "Covered in bugs", "Pesticide gets rid of them"),
    /** Teaches air and light. Stalls growth. */
    FUNGUS(true, "Mildew is stalling growth", "Fungicide or a few dry, sunny days cure it"),
    /** Teaches catching problems early. Sets the plant back until it dies. */
    WITHERING(true, "Withering", "Cut it back with shears"),
    /** Teaches keeping pets around. Nibbles the plant back. */
    RABBITS(true, "A rabbit has made a burrow here", "Fill it in with a shovel"),
    /** Teaches prompt picking. Takes ripe harvests once, leaving a note. */
    CROWS(false, "Crows took the last harvest", "A scarecrow keeps them away"),
    /** Teaches drainage. Stalls growth and spreads through the soil. */
    ROOT_ROT(true, "Root rot is spreading in the soil", "Root Tonic saves it, or cut it back with shears"),
    /** Trees only. Scorches leaves, which then bear no fruit. */
    BLIGHT(true, "Blight is scorching the leaves", "Blight Treatment cures the tree, or cut every pale leaf"),
    /** Trees only. Kills the wood, and the branches beyond it bear no fruit. */
    BARK_BEETLES(true, "Bark beetles are in the wood", "Bark Spray cures the tree, or cut the stripped wood"),
    ;

    /** Conditions stay on a plant until cured. Others happen once. */
    private final boolean condition;
    private final String problem;
    private final String hint;

    public String getDisplayName() {
        // Players know it by its symptom. The key is saved on plants.
        return this == FUNGUS ? "Mildew" : toCamelCase(" ", this);
    }

    public String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Pest ofKey(final String key) {
        if (key == null) return null;
        for (final Pest pest : values()) {
            if (pest.getKey().equals(key)) return pest;
        }
        return null;
    }
}
