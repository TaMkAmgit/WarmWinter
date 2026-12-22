package dev.warmwinter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Coal gets into a campfire by right-clicking or throwing it in. */
final class CampfireListener implements Listener {

    private static final int THROW_CHECK_TICKS = 4;
    private static final int THROW_CHECKS = 25;

    private final JavaPlugin plugin;
    private final Campfires campfires;

    CampfireListener(JavaPlugin plugin, Campfires campfires) {
        this.plugin = plugin;
        this.campfires = campfires;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || event.useInteractedBlock() == Event.Result.DENY
                || !Campfires.isLitCampfire(block)) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null) {
            campfires.showBorder(block);
            player.sendActionBar(status(player, block));
            return;
        }
        // While sneaking, a coal block can still be placed next to the campfire.
        if (!campfires.isFuel(item.getType()) || player.isSneaking() && item.getType().isBlock()) {
            return;
        }
        event.setCancelled(true);
        int amount = player.isSneaking() ? item.getAmount() : 1;
        int used = campfires.addFuel(block, item.getType(), amount);
        if (used > 0 && player.getGameMode() != GameMode.CREATIVE) {
            item.subtract(used);
        }
        player.sendActionBar(used > 0 ? status(player, block) : full(player));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onThrow(PlayerDropItemEvent event) {
        Item item = event.getItemDrop();
        if (!campfires.isFuel(item.getItemStack().getType())) {
            return;
        }
        Player player = event.getPlayer();
        int[] checksLeft = {THROW_CHECKS};
        item.getScheduler().runAtFixedRate(plugin, task -> {
            Block block = item.getLocation().getBlock();
            if (Campfires.isLitCampfire(block)) {
                task.cancel();
                burn(player, item, block);
            } else if (--checksLeft[0] <= 0) {
                task.cancel();
            }
        }, null, THROW_CHECK_TICKS, THROW_CHECK_TICKS);
    }

    private void burn(Player player, Item item, Block campfire) {
        ItemStack stack = item.getItemStack();
        int used = campfires.addFuel(campfire, stack.getType(), stack.getAmount());
        if (used >= stack.getAmount()) {
            item.remove();
        } else if (used > 0) {
            stack.subtract(used);
            item.setItemStack(stack);
        }
        player.sendActionBar(used > 0 ? status(player, campfire) : full(player));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onPlace(BlockPlaceEvent event) {
        campfires.forget(event.getBlock());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        campfires.loadChunk(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        campfires.unloadChunk(event.getChunk());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onWorldUnload(WorldUnloadEvent event) {
        campfires.unloadWorld(event.getWorld());
    }

    private Component status(Player player, Block campfire) {
        if (campfires.fuel(campfire) <= 0) {
            return Component.text(isRussian(player) ? "Подкинь угля, и снег вокруг растает"
                    : "Add coal to melt the snow around", NamedTextColor.AQUA);
        }
        long radius = Math.round(campfires.radius(campfire));
        int minutes = campfires.minutesLeft(campfire);
        return Component.text(isRussian(player)
                ? "🔥 Греет на " + radius + " бл., угля на " + minutes + " мин"
                : "🔥 Warms " + radius + " blocks, coal for " + minutes + " min", NamedTextColor.GOLD);
    }

    private static Component full(Player player) {
        return Component.text(isRussian(player) ? "Больше угля не влезет" : "No room for more coal", NamedTextColor.RED);
    }

    private static boolean isRussian(Player player) {
        return player.locale().getLanguage().equals("ru");
    }
}
