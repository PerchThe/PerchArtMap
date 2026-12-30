package me.Fupery.ArtMap.Compatibility.impl;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import me.Fupery.ArtMap.api.Compatability.RegionHandler;
import me.Fupery.ArtMap.api.Easel.ClickType;

public class WorldGuardCompat implements RegionHandler {
    private WorldGuardPlugin worldGuardPlugin;
    boolean loaded = false;

    public WorldGuardCompat() {
        this.worldGuardPlugin = WorldGuardPlugin.inst();
        this.loaded = true;
    }

    @Override
    public boolean checkBuildAllowed(Player player, Location location) {
        WorldGuardPlugin wg = worldGuardPlugin;
        RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(location));
        return query.testState(BukkitAdapter.adapt(location), WorldGuardPlugin.inst().wrapPlayer(player), Flags.BUILD) && (player.hasPermission("artmap.region.member") ||
                ((set.size() > 0 && set.isOwnerOfAll(wg.wrapPlayer(player)))
                        || set.testState(wg.wrapPlayer(player), Flags.BUILD)));
    }

    @Override
    public boolean checkInteractAllowed(Player player, Entity entity, ClickType click) {
        WorldGuardPlugin wg = worldGuardPlugin;
        RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(entity.getLocation()));
        return (set.size() > 0 && set.isMemberOfAll(wg.wrapPlayer(player)))
                || set.testState(wg.wrapPlayer(player), Flags.INTERACT);
    }

    @Override
    public boolean isLoaded() {
        return this.loaded;
    }
}

