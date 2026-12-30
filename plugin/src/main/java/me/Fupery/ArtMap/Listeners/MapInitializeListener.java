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
import me.Fupery.ArtMap.Painting.CanvasRenderer;

public class MapInitializeListener extends BukkitRunnable implements RegisteredListener {

    private record PendingMap(int mapId, MapView mapView) {}
    private record PendingRepair(int mapId, MapView mapView, int expectedHash, int observedCorruptHash) {}

    private static final Queue<PendingMap> mapQueue = new ConcurrentLinkedQueue<>();
    private static final Queue<PendingRepair> repairQueue = new ConcurrentLinkedQueue<>();
    private static final Set<Integer> queuedIds = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> repairIds = ConcurrentHashMap.newKeySet();
    private static BukkitRunnable runnable = null;

    private synchronized void createRunner() {
        ArtMap plugin = ArtMap.instance();
        if (runnable == null && plugin != null && plugin.isEnabled()) {
            plugin.getLogger().info("Created Artmap map initialize queue task.");
            this.runTaskTimerAsynchronously(plugin, 0, 20);
            runnable = this;
        }
    }

    @EventHandler
    public void onMapInitialize(MapInitializeEvent event) {
        ArtMap plugin = ArtMap.instance();
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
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
        repairQueue.clear();
        queuedIds.clear();
        repairIds.clear();
    }

    @Override
    public void run() {
        int stop = 0;

        // 1. Drain confirmed repairs sequentially on this single async worker (zero thread fan-out storm!)
        PendingRepair repair;
        while ((repair = repairQueue.poll()) != null) {
            repairIds.remove(repair.mapId());
            ArtMap plugin = ArtMap.instance();
            if (plugin == null || !plugin.isEnabled()) {
                return;
            }
            if (!(plugin.getArtDatabase() instanceof Database db)) {
                continue;
            }
            try {
                Optional<CompressedMap> cMap = db.getArtworkCompressedMap(repair.mapId());
                if (cMap.isEmpty()) {
                    plugin.getLogger().warning("Failed to repair Map ID:" + repair.mapId() + " — compressed map not available.");
                    continue;
                }
                if (cMap.get().getHash() != repair.expectedHash()) {
                    // DB was updated by a newer save/edit while repair was queued; skip stale repair!
                    continue;
                }
                byte[] decompressed = cMap.get().decompressMap();
                MapView view = repair.mapView();
                int observedHash = repair.observedCorruptHash();
                int mapId = repair.mapId();
                if (!plugin.isEnabled()) {
                    return;
                }
                plugin.getScheduler().SYNC.run(() -> {
                    ArtMap p = ArtMap.instance();
                    if (p == null || !p.isEnabled()) {
                        return;
                    }
                    if (view.getRenderers().stream().anyMatch(r -> r instanceof CanvasRenderer)) {
                        return; // Player is actively painting on this canvas
                    }
                    // Verify the map wasn't legitimately modified while repair was decompressing
                    int liveHash = Arrays.hashCode(p.getReflection().getMap(view));
                    if (liveHash != observedHash) {
                        return;
                    }
                    try {
                        new Map(view).setMap(decompressed, true);
                    } catch (Throwable t) {
                        p.getLogger().log(Level.SEVERE, "Error applying repaired Map ID:" + mapId, t);
                    }
                });
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Error repairing Map ID:" + repair.mapId(), t);
            }
        }

        // 2. Check newly initialized maps with a SINGLE SQLite lookup per map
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
                stop = 1;
                if (plugin.getArtDatabase() instanceof Database db) {
                    // Single query covers BOTH finished artworks and unsaved in-progress easel canvases!
                    Integer expectedHash = db.getMapHash(mapId);
                    if (expectedHash == null) {
                        continue; // Non-ArtMap vanilla map; do NOT abort the queue!
                    }
                    stop = 2;
                    if (!plugin.isEnabled()) {
                        return;
                    }
                    final int targetHash = expectedHash;
                    plugin.getScheduler().SYNC.run(() -> {
                        ArtMap p = ArtMap.instance();
                        if (p == null || !p.isEnabled()) {
                            return;
                        }
                        if (view.getRenderers().stream().anyMatch(r -> r instanceof CanvasRenderer)) {
                            return; // Actively being painted on an easel
                        }
                        byte[] currentData = p.getReflection().getMap(view);
                        int currentHash = Arrays.hashCode(currentData);
                        if (currentHash == targetHash) {
                            return; // Already intact on disk & in memory!
                        }
                        p.getLogger().info("Auto-repairing Map ID:" + mapId + " from ArtMap database (saving permanently to disk).");
                        if (repairIds.add(mapId)) {
                            repairQueue.add(new PendingRepair(mapId, view, targetHash, currentHash));
                        }
                    });
                } else {
                    if (!plugin.getArtDatabase().containsArtwork(mapId)) {
                        continue;
                    }
                    stop = 2;
                    Map map = new Map(view);
                    plugin.getArtDatabase().restoreMap(map, true, false);
                }
            } catch (Exception e) {
                ArtMap p = ArtMap.instance();
                if (p != null) {
                    p.getLogger().log(Level.SEVERE, "Error with map restore! Stop=" + stop, e);
                }
            }
        }
    }
}
