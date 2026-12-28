package me.Fupery.ArtMap.Listeners;

import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;

import org.bukkit.event.EventHandler;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.scheduler.BukkitRunnable;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.IO.Database.Map;

public class MapInitializeListener extends BukkitRunnable implements RegisteredListener {

    private static final Queue<Integer> mapQueue = new ConcurrentLinkedQueue<>();
    private static final Set<Integer> queuedIds = ConcurrentHashMap.newKeySet();
    private static BukkitRunnable runnable = null;

    private synchronized void createRunner() {
        if (runnable == null) {
            ArtMap.instance().getLogger().info("Created Artmap map initialize queue task.");
            this.runTaskTimerAsynchronously(ArtMap.instance(), 0, 20);
            runnable = this;
        }
    }

    @EventHandler
    public void onMapInitialize(MapInitializeEvent event) {
        createRunner();
        Integer mapId = event.getMap().getId();
        if (queuedIds.add(mapId)) { // thread-safe deduplication
            mapQueue.add(mapId);
        }
    }

    @Override
    public synchronized void unregister() {
        MapInitializeEvent.getHandlerList().unregister(this);
        if (runnable != null) {
            try {
                runnable.cancel();
            } catch (IllegalStateException ignored) {}
            runnable = null;
        }
        mapQueue.clear();
        queuedIds.clear();
    }

    @Override
    public void run() {
        int stop = 0;
        Integer mapId;
        while ((mapId = mapQueue.poll()) != null) {
            queuedIds.remove(mapId);
            try {
                stop = 0;
                if (ArtMap.instance() == null || !ArtMap.instance().isEnabled()) {
                    return;
                }
                boolean knownArt = ArtMap.instance().getArtDatabase().containsArtwork(mapId);
                if (!knownArt && ArtMap.instance().getArtDatabase() instanceof me.Fupery.ArtMap.IO.Database.Database db) {
                    knownArt = db.containsMap(mapId);
                }
                if (!knownArt) {
                    continue; // Do not abort queue when a vanilla map initializes!
                }
                stop = 1;
                Map map = new Map(mapId);
                stop = 2;
                ArtMap.instance().getArtDatabase().restoreMap(map, true, false);
            } catch (Exception e) {
                ArtMap.instance().getLogger().log(Level.SEVERE, "Error with map restore! Stop=" + stop, e);
            }
        }
    }
}
