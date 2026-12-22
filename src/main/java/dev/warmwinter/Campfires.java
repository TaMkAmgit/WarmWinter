package dev.warmwinter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.Snow;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Campfires that have been fed with coal.
 *
 * <p>The campfire block only stores the game time at which its coal burns out. Both the
 * remaining coal and the radius follow from it, so nothing has to be saved every tick.
 */
final class Campfires {

    private static final int PERIOD_TICKS = 10;
    private static final int BORDER_PULSES = 5;
    private static final int BORDER_PULSE_TICKS = 10;

    private record Pos(int x, int y, int z) {
        static Pos of(Block block) {
            return new Pos(block.getX(), block.getY(), block.getZ());
        }
    }

    private final JavaPlugin plugin;
    private final NamespacedKey burnsOutKey;
    /** World -> campfire -> game time at which the coal burns out. Loaded chunks only. */
    private final Map<UUID, Map<Pos, Long>> burning = new HashMap<>();

    private final Map<Material, Integer> fuels = new EnumMap<>(Material.class);
    private final double baseRadius;
    private final int maxFuel;
    private final double ticksPerCoal;
    private final boolean meltIce;

    Campfires(JavaPlugin plugin) {
        this.plugin = plugin;
        this.burnsOutKey = new NamespacedKey(plugin, "burns_out_at");
        var config = plugin.getConfig();
        this.baseRadius = Math.clamp(config.getDouble("campfire.base-radius", 4), 0, 32);
        this.maxFuel = Math.clamp(config.getInt("campfire.max-fuel", 20), 1, 64);
        this.ticksPerCoal = Math.max(0.05, config.getDouble("campfire.minutes-per-coal", 2)) * 60 * 20;
        this.meltIce = config.getBoolean("campfire.melt-ice", false);

        ConfigurationSection section = config.getConfigurationSection("campfire.fuel");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                Material material = Material.matchMaterial(name);
                int value = section.getInt(name);
                if (material == null || value < 1) {
                    plugin.getLogger().warning("Unknown fuel in config.yml: " + name);
                } else {
                    fuels.put(material, value);
                }
            }
        }
    }

    void start() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                loadChunk(chunk);
            }
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, PERIOD_TICKS, PERIOD_TICKS);
    }

    // ---- coal ----

    boolean isFuel(Material material) {
        return fuels.containsKey(material);
    }

    static boolean isLitCampfire(Block block) {
        return Tag.CAMPFIRES.isTagged(block.getType())
                && block.getBlockData() instanceof Lightable campfire && campfire.isLit();
    }

    /** How much coal is left in the campfire. */
    double fuel(Block campfire) {
        Long burnsOutAt = sources(campfire.getWorld()).get(Pos.of(campfire));
        return burnsOutAt == null ? 0 : fuel(campfire.getWorld(), burnsOutAt);
    }

    double radius(Block campfire) {
        double fuel = fuel(campfire);
        return fuel <= 0 ? 0 : baseRadius + fuel;
    }

    int minutesLeft(Block campfire) {
        return (int) Math.ceil(fuel(campfire) * ticksPerCoal / 1200);
    }

    /**
     * Feeds the campfire with as many items as fit.
     *
     * @return how many items were used up
     */
    int addFuel(Block campfire, Material material, int amount) {
        int value = fuels.getOrDefault(material, 0);
        if (value == 0 || !(campfire.getState() instanceof Campfire state)) {
            return 0;
        }
        double current = fuel(campfire);
        int used = (int) Math.min(amount, Math.floor((maxFuel - current) / value));
        if (used <= 0) {
            return 0;
        }
        long burnsOutAt = campfire.getWorld().getGameTime() + Math.round((current + used * value) * ticksPerCoal);
        state.getPersistentDataContainer().set(burnsOutKey, PersistentDataType.LONG, burnsOutAt);
        state.update();
        sources(campfire.getWorld()).put(Pos.of(campfire), burnsOutAt);
        flareUp(campfire);
        return used;
    }

    void forget(Block block) {
        sources(block.getWorld()).remove(Pos.of(block));
    }

    void loadChunk(Chunk chunk) {
        Collection<BlockState> found = chunk.getTileEntities(b -> Tag.CAMPFIRES.isTagged(b.getType()), false);
        for (BlockState state : found) {
            if (state instanceof Campfire campfire) {
                Long burnsOutAt = campfire.getPersistentDataContainer().get(burnsOutKey, PersistentDataType.LONG);
                if (burnsOutAt != null && fuel(chunk.getWorld(), burnsOutAt) > 0) {
                    sources(chunk.getWorld()).put(Pos.of(campfire.getBlock()), burnsOutAt);
                }
            }
        }
    }

    void unloadChunk(Chunk chunk) {
        sources(chunk.getWorld()).keySet()
                .removeIf(pos -> pos.x >> 4 == chunk.getX() && pos.z >> 4 == chunk.getZ());
    }

    void unloadWorld(World world) {
        burning.remove(world.getUID());
    }

    private Map<Pos, Long> sources(World world) {
        return burning.computeIfAbsent(world.getUID(), id -> new HashMap<>());
    }

    private double fuel(World world, long burnsOutAt) {
        // The upper bound matters when max-fuel was lowered in the config.
        return Math.clamp((burnsOutAt - world.getGameTime()) / ticksPerCoal, 0, maxFuel);
    }

    // ---- heat ----

    /** Whether the block is inside the zone of a lit campfire with coal. */
    boolean isWarm(Block block) {
        World world = block.getWorld();
        for (Map.Entry<Pos, Long> entry : sources(world).entrySet()) {
            Pos pos = entry.getKey();
            double dx = pos.x - block.getX();
            double dy = pos.y - block.getY();
            double dz = pos.z - block.getZ();
            double fuel = fuel(world, entry.getValue());
            double radius = baseRadius + fuel;
            if (fuel > 0 && dx * dx + dy * dy + dz * dz <= radius * radius
                    && isLitCampfire(world.getBlockAt(pos.x, pos.y, pos.z))) {
                return true;
            }
        }
        return false;
    }

    private void tick() {
        for (World world : plugin.getServer().getWorlds()) {
            // Decide what is hot first and change blocks afterwards: other plugins see
            // BlockFadeEvent and could change the campfire list while we iterate over it.
            List<Pos> hot = new ArrayList<>();
            Iterator<Map.Entry<Pos, Long>> iterator = sources(world).entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Pos, Long> entry = iterator.next();
                Pos pos = entry.getKey();
                Block block = world.getBlockAt(pos.x, pos.y, pos.z);
                if (!Tag.CAMPFIRES.isTagged(block.getType())) {
                    iterator.remove();
                } else if (fuel(world, entry.getValue()) <= 0) {
                    iterator.remove();
                    world.playSound(center(block), Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5f, 0.8f);
                } else if (isLitCampfire(block)) {
                    hot.add(pos);
                }
            }
            for (Pos pos : hot) {
                Block block = world.getBlockAt(pos.x, pos.y, pos.z);
                world.spawnParticle(flame(block), center(block), 2, 0.2, 0.15, 0.2, 0.01);
                meltAround(block, radius(block));
            }
        }
    }

    /** Melts snow in random columns. Those near the fire come up more often, so the thaw spreads outwards. */
    private void meltAround(Block campfire, double radius) {
        World world = campfire.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int columns = (int) Math.ceil(radius * 3);
        for (int i = 0; i < columns; i++) {
            double distance = random.nextDouble() * radius;
            double angle = random.nextDouble() * Math.PI * 2;
            int dx = (int) Math.round(Math.cos(angle) * distance);
            int dz = (int) Math.round(Math.sin(angle) * distance);
            double heightSquared = radius * radius - dx * dx - dz * dz;
            int x = campfire.getX() + dx;
            int z = campfire.getZ() + dz;
            if (heightSquared < 0 || !world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            int height = (int) Math.sqrt(heightSquared);
            int bottom = Math.max(world.getMinHeight(), campfire.getY() - height);
            int top = Math.min(world.getMaxHeight() - 1, campfire.getY() + height);
            for (int y = top; y >= bottom; y--) {
                Material type = world.getType(x, y, z);
                if (type == Material.SNOW || meltIce && type == Material.ICE) {
                    melt(world.getBlockAt(x, y, z));
                }
            }
        }
    }

    private void melt(Block block) {
        BlockState melted = block.getState();
        if (block.getBlockData() instanceof Snow snow && snow.getLayers() > snow.getMinimumLayers()) {
            snow.setLayers(snow.getLayers() - 1);
            melted.setBlockData(snow);
        } else if (block.getType() == Material.ICE && block.getWorld().getEnvironment() != World.Environment.NETHER) {
            melted.setType(Material.WATER);
        } else {
            melted.setType(Material.AIR);
        }
        // Same event as vanilla melting, so region protection plugins can cancel it.
        if (!new BlockFadeEvent(block, melted).callEvent()) {
            return;
        }
        melted.update(true, true);
        Location center = block.getLocation().add(0.5, 0.2, 0.5);
        block.getWorld().spawnParticle(Particle.WHITE_SMOKE, center, 2, 0.25, 0.05, 0.25, 0.01);
        if (ThreadLocalRandom.current().nextInt(12) == 0) {
            block.getWorld().playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.08f, 1.8f);
        }
    }

    // ---- effects ----

    private void flareUp(Block campfire) {
        World world = campfire.getWorld();
        Location center = center(campfire);
        world.playSound(center, Sound.ITEM_FIRECHARGE_USE, SoundCategory.BLOCKS, 0.5f, 1.2f);
        world.playSound(center, Sound.BLOCK_CAMPFIRE_CRACKLE, SoundCategory.BLOCKS, 1.5f, 1f);
        world.spawnParticle(Particle.LAVA, center, 8, 0.2, 0.1, 0.2, 0);
        world.spawnParticle(flame(campfire), center, 20, 0.2, 0.3, 0.2, 0.04);
        showBorder(campfire);
    }

    /** Shows the edge of the warm zone for a couple of seconds. */
    void showBorder(Block campfire) {
        double radius = radius(campfire);
        if (radius <= 0) {
            return;
        }
        int[] pulsesLeft = {BORDER_PULSES};
        plugin.getServer().getScheduler().runTaskTimer(plugin, task -> {
            drawBorder(campfire, radius);
            if (--pulsesLeft[0] <= 0) {
                task.cancel();
            }
        }, 0, BORDER_PULSE_TICKS);
    }

    /** Ring of flames on the ground along the edge of the warm zone. */
    private void drawBorder(Block campfire, double radius) {
        World world = campfire.getWorld();
        int points = (int) (radius * 5);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = campfire.getX() + 0.5 + Math.cos(angle) * radius;
            double z = campfire.getZ() + 0.5 + Math.sin(angle) * radius;
            int blockX = (int) Math.floor(x);
            int blockZ = (int) Math.floor(z);
            if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) {
                continue;
            }
            double ground = world.getHighestBlockYAt(blockX, blockZ, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1.3;
            // Under a roof or in a cave the surface is far away, so draw the ring at campfire height.
            double y = Math.abs(ground - campfire.getY()) <= radius ? ground : campfire.getY() + 0.5;
            world.spawnParticle(flame(campfire), x, y, z, 1, 0, 0, 0, 0);
        }
    }

    private static Particle flame(Block campfire) {
        return campfire.getType() == Material.SOUL_CAMPFIRE ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
    }

    private static Location center(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }
}
