package com.cavetale.farming.stats;

/** Why a plant is gone. The names are saved in the database. */
public enum EndReason {
    /** The last harvest took the plant with it. */
    PICKED,
    DUG_UP,
    /** Dug up while it had root rot. */
    ROOT_ROT,
    WITHERED,
    /** Bugs in a crop which is harvested only once. */
    BUGS,
    OLD_AGE,
    /** The soil, support, water or space the plant needs is gone. */
    HABITAT,
    UNKNOWN;
}
