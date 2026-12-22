package dev.warmwinter;

import io.papermc.paper.datapack.Datapack;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.bootstrap.PluginProviderContext;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Biomes load before regular plugins do, so the winter datapack has to be registered here. */
public final class WarmWinterBootstrap implements PluginBootstrap {

    private Set<String> winterBiomes = Set.of();

    @Override
    public void bootstrap(BootstrapContext context) {
        Path pack;
        try {
            Path dataDir = context.getDataDirectory();
            YamlConfiguration config = loadConfig(dataDir);
            if (!config.getBoolean("snow.enabled", true)) {
                return;
            }
            pack = dataDir.resolve("generated-datapack");
            winterBiomes = WinterDatapack.generate(pack,
                    config.getBoolean("snow.in-dry-biomes", false),
                    config.getBoolean("snow.snowy-new-chunks", false));
        } catch (Exception e) {
            context.getLogger().error("Could not prepare winter biomes, rain will not turn into snow", e);
            return;
        }

        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY, event -> {
            try {
                event.registrar().discoverPack(pack, "winter", configurer -> configurer
                        .title(Component.text("WarmWinter"))
                        .autoEnableOnServerStart(true)
                        .position(false, Datapack.Position.TOP));
            } catch (IOException e) {
                context.getLogger().error("Could not register the winter biome datapack", e);
            }
        });
    }

    @Override
    public JavaPlugin createPlugin(PluginProviderContext context) {
        return new WarmWinterPlugin(winterBiomes);
    }

    private static YamlConfiguration loadConfig(Path dataDir) throws Exception {
        Files.createDirectories(dataDir);
        Path file = dataDir.resolve("config.yml");
        if (Files.notExists(file)) {
            try (InputStream in = WarmWinterBootstrap.class.getResourceAsStream("/config.yml")) {
                Files.copy(in, file);
            }
        }
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(Files.readString(file));
        return config;
    }
}
