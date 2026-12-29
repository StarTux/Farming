package com.cavetale.farming;

import org.bukkit.plugin.java.JavaPlugin;

public final class FarmingPlugin extends JavaPlugin {
    private final Farming farming = new Farming(this);

    @Override
    public void onEnable() {
        farming.enable();
    }

    @Override
    public void onDisable() {
        farming.disable();
    }
}
