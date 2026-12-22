package dev.warmwinter;

import java.util.Set;
import org.bukkit.plugin.java.JavaPlugin;

public final class WarmWinterPlugin extends JavaPlugin {

    private final Set<String> winterBiomes;

    WarmWinterPlugin(Set<String> winterBiomes) {
        this.winterBiomes = winterBiomes;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Campfires campfires = new Campfires(this);
        campfires.start();
        getServer().getPluginManager().registerEvents(new CampfireListener(this, campfires), this);
        getServer().getPluginManager().registerEvents(new SnowListener(campfires, winterBiomes,
                getConfig().getBoolean("snow.freeze-water", false)), this);
        getLogger().info("Winter biomes: " + winterBiomes.size());
    }
}
