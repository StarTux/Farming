package com.cavetale.farming;

import com.cavetale.farming.pest.Pest;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import static com.cavetale.farming.pest.Pest.*;

/**
 * Groups harvested items for recipe substitution. Plants of a group
 * share their pests, and bugs spread within a group.
 */
public enum CropGroup {
    APPLE,
    AVOCADO,
    BANANA,
    BEET(BUGS, RABBITS),
    BERRY(BUGS),
    BLACKBERRY(CROWS, FUNGUS, ROOT_ROT),
    BLUEBERRY(CROWS, FUNGUS, ROOT_ROT),
    CABBAGE(BUGS, RABBITS),
    CARROT(BUGS, RABBITS),
    CHERRY,
    CHORUS(BUGS),
    COCOA,
    COCONUT,
    COFFEE(BUGS, FUNGUS, ROOT_ROT),
    CORN(CROWS, FUNGUS),
    CUCUMBER(BUGS, FUNGUS, WITHERING),
    DRAGONBLOOM,
    EGGPLANT(BUGS, FUNGUS, WITHERING),
    FIG(BUGS),
    GARLIC(FUNGUS),
    GLOWROOT(BUGS),
    GLOW_BERRY,
    GOOSEBERRY(CROWS, FUNGUS, ROOT_ROT),
    GRAPE(CROWS, FUNGUS, ROOT_ROT),
    HONEYDEW(BUGS, FUNGUS, WITHERING),
    KIWI,
    LEEK(FUNGUS),
    LEMON,
    LETTUCE(BUGS, RABBITS),
    MELON(BUGS, FUNGUS, WITHERING),
    MUSHROOM(BUGS),
    NETHER_WART(BUGS),
    NORI,
    OAT(CROWS, FUNGUS),
    OLIVE,
    ONION(FUNGUS),
    ORANGE,
    PARSNIP(BUGS, RABBITS),
    PEPPER(BUGS, FUNGUS, WITHERING),
    PINEAPPLE(BUGS, FUNGUS),
    PITAYA(CROWS, FUNGUS),
    PLUM,
    POTATO(BUGS, FUNGUS, WITHERING),
    PUMPKIN(BUGS, FUNGUS, WITHERING),
    RADISH(BUGS, RABBITS),
    RASPBERRY(CROWS, FUNGUS, ROOT_ROT),
    RICE(CROWS, FUNGUS),
    SQUASH(BUGS, FUNGUS, WITHERING),
    STRAWBERRY(CROWS, FUNGUS, RABBITS),
    TEA(BUGS, FUNGUS, ROOT_ROT),
    TOMATO(BUGS, FUNGUS, WITHERING),
    WAKAME,
    WHEAT(CROWS, FUNGUS),
    ;

    private final Set<Pest> pests;

    CropGroup(final Pest... pests) {
        final Set<Pest> set = EnumSet.noneOf(Pest.class);
        Collections.addAll(set, pests);
        this.pests = Collections.unmodifiableSet(set);
    }

    public Set<Pest> getPests() {
        return pests;
    }
}
