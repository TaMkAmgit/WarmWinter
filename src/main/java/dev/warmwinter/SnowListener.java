package dev.warmwinter;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFormEvent;

/** Decides where snow and ice must not form. */
final class SnowListener implements Listener {

    private final Campfires campfires;
    private final Set<String> winterBiomes;
    private final boolean freezeWater;

    SnowListener(Campfires campfires, Set<String> winterBiomes, boolean freezeWater) {
        this.campfires = campfires;
        this.winterBiomes = winterBiomes;
        this.freezeWater = freezeWater;
    }

    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        Material formed = event.getNewState().getType();
        if (formed != Material.SNOW && formed != Material.ICE) {
            return;
        }
        Block block = event.getBlock();
        boolean keepWater = formed == Material.ICE && !freezeWater
                && winterBiomes.contains(block.getBiome().getKey().toString());
        if (keepWater || campfires.isWarm(block)) {
            event.setCancelled(true);
        }
    }
}
