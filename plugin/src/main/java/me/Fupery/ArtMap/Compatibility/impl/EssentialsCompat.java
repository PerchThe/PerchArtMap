package me.Fupery.ArtMap.Compatibility.impl;

import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;

import me.Fupery.ArtMap.api.IArtMap;
import me.Fupery.ArtMap.api.Compatability.EventListener;
import net.ess3.api.events.AfkStatusChangeEvent;

public class EssentialsCompat implements EventListener {
    private boolean loaded = false;
    private final IArtMap artmap;

    public EssentialsCompat(IArtMap artmap) {
        this.artmap = artmap;
        this.loaded = true;
        //register listeners
        artmap.getServer().getPluginManager().registerEvents(this, artmap);
    }

    @EventHandler
    public void onAFKEvent(AfkStatusChangeEvent event) {
        try {
            if (!event.getValue()) return;
            Player player = event.getAffected().getBase();
            if (artmap.getArtistHandler().containsPlayer(player)
                    && (player.hasPermission("artmap.prevent.afk") || player.hasPermission("artmap.ignore.afk"))) {
                event.setCancelled(true);
            }
        } catch (Exception e) {
            artmap.getLogger().log(Level.SEVERE, "Error handling EssentialsX AFK status!", e);
        }
    }

    @Override
    public void unregister() {
        org.bukkit.event.HandlerList.unregisterAll(this);
    }

    @Override
    public boolean isLoaded() {
        return loaded;
    }
}
