package com.cavetale.farming.crop;

public enum CropPhase {
    GROWING,
    MATURE,
    FRUITING,
    RIPE,
    EXHAUSTED,
    DORMANT;

    public boolean active() {
        return this == GROWING || this == FRUITING;
    }
}
