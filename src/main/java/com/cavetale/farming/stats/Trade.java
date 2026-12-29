package com.cavetale.farming.stats;

import java.time.Instant;
import java.util.UUID;

/**
 * A purchase from the seed shop, or one kind of crop in a payout of a
 * shipping bin.
 *
 * @param player The buyer, or the owner of the bin, null if unknown.
 * @param coins Emerald Coins paid by or to the player. The bin pays
 *     whole coins and saves the rest, so a sale can have a fraction.
 */
record Trade(Instant time, UUID player, Kind kind, String item, int amount, int rubies, double coins) {
    /** The names are saved in the database. */
    enum Kind {
        BUY,
        SELL;
    }
}
