package me.Fupery.ArtMap.Listeners;

import java.util.Arrays;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;

import org.bukkit.event.EventHandler;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.map.MapView;
import org.bukkit.scheduler.BukkitRunnable;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.IO.CompressedMap;
import me.Fupery.ArtMap.IO.Database.Database;
import me.Fupery.ArtMap.IO.Database.Map;

public class MapInitializeListener extends BukkitRunnable implements RegisteredListener {

    private record PendingMap(int mapId, MapView mapView) {}

    private static final Queue<PendingMap> mapQueue = new ConcurrentLinkedQueue<>();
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
        MapView view = event.getMap();
        if (view == null) {
            return;
        }
        int mapId = view.getId();
        if (queuedIds.add(mapId)) { // thread-safe deduplication
            mapQueue.add(new PendingMap(mapId, view));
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
        PendingMap pending;
        while ((pending = mapQueue.poll()) != null) {
            int mapId = pending.mapId();
            MapView view = pending.mapView();
            queuedIds.remove(mapId);
            try {
                stop = 0;
                ArtMap plugin = ArtMap.instance();
                if (plugin == null || !plugin.isEnabled()) {
                    return;
                }
                boolean knownArt = plugin.getArtDatabase().containsArtwork(mapId);
                if (!knownArt && plugin.getArtDatabase() instanceof Database db) {
                    knownArt = db.containsMap(mapId);
                }
                if (!knownArt) {
                    continue; // Do not abort queue when a vanilla map initializes!
                }
                stop = 1;
                if (plugin.getArtDatabase() instanceof Database db) {
                    Integer expectedHash = db.getMapHash(mapId);
                    if (expectedHash == null) {
                        continue;
                    }
                    // Check and restore on the MAIN thread so NMS MapItemSavedData / DimensionDataStorage
                    // are NEVER accessed concurrently from an async scheduler thread!
                    stop = 2;
                    plugin.getScheduler().SYNC.run(() -> {
                        if (ArtMap.instance() == null || !ArtMap.instance().isEnabled()) {
                            return;
                        }
                        if (view.getRenderers().stream().anyMatch(r -> r instanceof me.Fupery.ArtMap.Painting.CanvasRenderer)) {
                            return; // Actively being painted on an easel; ArtSession already restored it!
                        }
                        byte[] currentData = ArtMap.instance().getReflection().getMap(view);
                        int currentHash = Arrays.hashCode(currentData);
                        if (currentHash == expectedHash) {
                            return; // Already intact on disk & in memory!
                        }
                        ArtMap.instance().getLogger().warning("Map ID:" + mapId + " is corrupted! Repairing from ArtMap database.");
                        ArtMap.instance().getScheduler().ASYNC.run(() -> {
                            try {
                                Optional<CompressedMap> cMap = db.getArtworkCompressedMap(mapId);
                                if (cMap.isEmpty()) {
                                    ArtMap.instance().getLogger().warning("Failed to repair Map ID:" + mapId + " — compressed map not available.");
                                    return;
                                }
                                byte[] decompressed = cMap.get().decompressMap();
                                // Re-check on main thread that no ArtSession attached a CanvasRenderer in the meantime
                                ArtMap.instance().getScheduler().SYNC.run(() -> {
                                    if (ArtMap.instance() == null || !ArtMap.instance().isEnabled()) {
                                        return;
                                    }
                                    if (view.getRenderers().stream().anyMatch(r -> r instanceof me.Fupery.ArtMap.Painting.CanvasRenderer)) {
                                        return;
                                    }
                                    try {
                                        new Map(view).setMap(decompressed, true);
                                    } catch (Throwable t) {
                                        ArtMap.instance().getLogger().log(Level.SEVERE, "Error applying repaired Map ID:" + mapId, t);
                                    }
                                });
                            } catch (Throwable t) {
                                ArtMap.instance().getLogger().log(Level.SEVERE, "Error repairing Map ID:" + mapId, t);
                            }
                        });
                    });
                } else {
                    stop = 2;
                    Map map = new Map(view);
                    plugin.getArtDatabase().restoreMap(map, true, false);
                }
            } catch (Exception e) {
                ArtMap.instance().getLogger().log(Level.SEVERE, "Error with map restore! Stop=" + stop, e);
            }
        }
    }
}
