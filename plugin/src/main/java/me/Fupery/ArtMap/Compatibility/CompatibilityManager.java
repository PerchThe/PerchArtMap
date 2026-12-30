package me.Fupery.ArtMap.Compatibility;

import java.util.ArrayList;
import java.util.List;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.Compatibility.impl.ArtPalette;
import me.Fupery.ArtMap.Compatibility.impl.EssentialsCompat;
import me.Fupery.ArtMap.Compatibility.impl.GriefPreventionCompat;
import me.Fupery.ArtMap.Compatibility.impl.HeadRetrieval;
import me.Fupery.ArtMap.Compatibility.impl.WorldGuardCompat;
import me.Fupery.ArtMap.api.Colour.Palette;
import me.Fupery.ArtMap.api.Compatability.IHeadsRetriever;
import me.Fupery.ArtMap.api.Compatability.RegionHandler;
import me.Fupery.ArtMap.api.Easel.ClickType;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public final class CompatibilityManager implements RegionHandler {
    private final List<RegionHandler> regionHandlers = new ArrayList<>();
    private final Palette palette = new ArtPalette();
    private final IHeadsRetriever headsRetriever = new HeadRetrieval();

    public CompatibilityManager(ArtMap plugin) {
        var plugins = plugin.getServer().getPluginManager();
        if (plugins.isPluginEnabled("WorldGuard")) {
            regionHandlers.add(new WorldGuardCompat());
            plugin.getLogger().info("WorldGuard hook enabled");
        }
        if (plugins.isPluginEnabled("GriefPrevention")) {
            regionHandlers.add(new GriefPreventionCompat());
            plugin.getLogger().info("GriefPrevention hook enabled");
        }
        if (plugins.isPluginEnabled("Essentials")) {
            new EssentialsCompat(plugin);
            plugin.getLogger().info("EssentialsX hook enabled");
        }
    }

    @Override
    public boolean checkBuildAllowed(Player player, Location location) {
        if( player.isOp()) return true;
        for (RegionHandler regionHandler : regionHandlers) {
            if (!regionHandler.checkBuildAllowed(player, location)) return false;
        }
        return true;
    }

    @Override
    public boolean checkInteractAllowed(Player player, Entity entity, ClickType click) {
        if( player.isOp()) return true;
        if (checkBuildAllowed(player, entity.getLocation())) return true;
        for (RegionHandler regionHandler : regionHandlers) {
            if (!regionHandler.checkInteractAllowed(player, entity, click)) return false;
        }
        return true;
    }

    @Override
    public boolean isLoaded() {
        return true;
    }

    public Palette getPalette() {
        return palette;
    }

    public IHeadsRetriever getHeadsRetriever() {
        return headsRetriever;
    }
}
