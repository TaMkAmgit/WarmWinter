package dev.warmwinter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;

/**
 * Builds a datapack from the server's own vanilla biomes, changing only their climate.
 * World data is not touched: without the plugin the biomes are back to normal.
 */
final class WinterDatapack {

    private static final String BIOMES = "data/minecraft/worldgen/biome";
    /** Below this temperature it snows instead of raining. */
    private static final float SNOW_THRESHOLD = 0.15f;
    private static final JsonElement FREEZE_TOP_LAYER = new JsonPrimitive("minecraft:freeze_top_layer");
    private static final Set<String> DRY_BIOMES = Set.of("desert", "savanna", "savanna_plateau",
            "windswept_savanna", "badlands", "wooded_badlands", "eroded_badlands");

    private WinterDatapack() {
    }

    /** @return keys of the biomes that were turned into winter ones */
    static Set<String> generate(Path pack, boolean dryBiomes, boolean snowyNewChunks) throws Exception {
        Path target = pack.resolve(BIOMES);
        Files.createDirectories(target);
        try (DirectoryStream<Path> old = Files.newDirectoryStream(target, "*.json")) {
            for (Path file : old) {
                Files.delete(file);
            }
        }
        writeMeta(pack);

        ClassLoader server = Bukkit.class.getClassLoader();
        URL anyBiome = server.getResource(BIOMES + "/plains.json");
        if (anyBiome == null) {
            throw new IOException("Vanilla biomes not found in the server jar");
        }
        String url = anyBiome.toString();
        URI jar = URI.create(url.substring(0, url.indexOf("!/")));

        Set<String> changed = new HashSet<>();
        try (FileSystem fs = FileSystems.newFileSystem(jar, Map.of(), null);
             DirectoryStream<Path> biomes = Files.newDirectoryStream(fs.getPath(BIOMES), "*.json")) {
            for (Path file : biomes) {
                String name = file.getFileName().toString().replace(".json", "");
                JsonObject biome = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                boolean rainy = biome.get("has_precipitation").getAsBoolean();
                if (!rainy && !(dryBiomes && DRY_BIOMES.contains(name))) {
                    continue;
                }
                if (biome.get("temperature").getAsFloat() < SNOW_THRESHOLD) {
                    continue;
                }
                biome.addProperty("has_precipitation", true);
                biome.addProperty("temperature", 0.0f);
                if (!snowyNewChunks) {
                    for (JsonElement step : biome.getAsJsonArray("features")) {
                        if (step instanceof JsonArray features) {
                            while (features.remove(FREEZE_TOP_LAYER)) {
                                // remove every occurrence
                            }
                        }
                    }
                }
                Files.writeString(target.resolve(name + ".json"), biome.toString());
                changed.add("minecraft:" + name);
            }
        }
        return changed;
    }

    private static void writeMeta(Path pack) throws IOException {
        JsonObject version;
        try (InputStream in = Bukkit.class.getClassLoader().getResourceAsStream("version.json")) {
            if (in == null) {
                throw new IOException("version.json not found in the server jar");
            }
            version = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("pack_version");
        }
        JsonArray format = new JsonArray();
        format.add(version.get("data_major"));
        format.add(version.get("data_minor"));
        JsonObject info = new JsonObject();
        info.addProperty("description", "WarmWinter");
        info.add("min_format", format);
        info.add("max_format", format);
        JsonObject meta = new JsonObject();
        meta.add("pack", info);
        Files.writeString(pack.resolve("pack.mcmeta"), meta.toString());
    }
}
