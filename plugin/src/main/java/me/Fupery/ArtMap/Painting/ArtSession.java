package me.Fupery.ArtMap.Painting;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Colour.ArtDye;
import me.Fupery.ArtMap.api.Colour.DyeType;
import me.Fupery.ArtMap.api.Colour.Palette;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.Easel.Easel;
import me.Fupery.ArtMap.Event.PlayerMountEaselEvent;
import me.Fupery.ArtMap.IO.Database.Map;
import me.Fupery.ArtMap.Painting.Brushes.Dropper;
import me.Fupery.ArtMap.Painting.Brushes.Dye;
import me.Fupery.ArtMap.Painting.Brushes.Fill;
import me.Fupery.ArtMap.Painting.Brushes.Flip;
import me.Fupery.ArtMap.Recipe.ArtItem;
import me.Fupery.ArtMap.Recipe.ArtMaterial;
import me.Fupery.ArtMap.Utils.ItemUtils;
import me.Fupery.ArtMap.api.Painting.IArtSession;

public class ArtSession implements IArtSession {
    private final CanvasRenderer canvas;
    private final Brush DYE;
    private final Brush FILL;
    private final Brush FLIP;
    private final Brush DROPPER;
    private final Easel easel;
    private final Map map;
    private Brush currentBrush;
    private long lastStroke;
    private ItemStack[] inventory;
    private static final HashMap<UUID, ItemStack[]> artkitHotbars = new HashMap<>();

    private volatile boolean active = false;
    private final java.util.concurrent.atomic.AtomicBoolean dirty = new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicLong saveSeq = new java.util.concurrent.atomic.AtomicLong(0L);
    private int artkitPage = 0;

    ArtSession(Player player, Easel easel, Map map, int yawOffset, int width) {
        this.easel = easel;
        canvas = new CanvasRenderer(map, yawOffset, ArtMap.instance().getPixelTable(width));
        currentBrush = null;
        lastStroke = System.currentTimeMillis();
        DYE = new Dye(canvas, player);
        DROPPER = new Dropper(canvas, player);
        FILL = new Fill(canvas, player, (Dropper) DROPPER);
        FLIP = new Flip(canvas, player);
        this.map = map;
    }

    public boolean start(Player player) throws SQLException, IOException {
        if (map == null || map.getMap() == null) {
            player.sendMessage("Error loading canvas! Map data is missing.");
            return false;
        }
        PlayerMountEaselEvent event = new PlayerMountEaselEvent(player, easel);
        Bukkit.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return false;
        }

        boolean seated = easel.seatUser(player);
        if (!seated) {
            return false;
        }

        try {
            var image = ArtMap.instance().getArtDatabase().getArtworkCompressedMap(map.getMapId())
                    .orElseThrow(() -> new IOException("Missing draft " + map.getMapId())).verifiedImage();
            if (image.width() != canvas.getAxisLength()) throw new IOException("Draft size changed");
            byte[] pixels = image.pixels128();
            if (!Arrays.equals(map.readData(), pixels)) map.setMap(pixels, false);
            canvas.loadMap(pixels);
            dirty.set(false);
            ArtMap.instance().getScheduler().SYNC.runLater(() -> {
                if (player.getVehicle() != null)
                    Lang.ActionBar.PAINTING.send(player);
            }, 30);
            player.getPersistentDataContainer().set(ArtistHandler.EDITOR_ACTIVE_KEY, PersistentDataType.STRING, ArtistHandler.EDITOR_TAG);
            player.setMetadata("evergreen_editor_active", new FixedMetadataValue(ArtMap.instance(), ArtistHandler.EDITOR_TAG));
            if (ArtMap.instance().getConfiguration().FORCE_ART_KIT && player.hasPermission("artmap.artkit")) {
                addKit(player);
            }
            map.setRenderer(canvas);
        } catch (Exception e) {
            removeKit(player);
            clearEditorLock(player);
            easel.removeUser();
            event.setCancelled(true);
            if (e instanceof SQLException sqlEx) {
                throw sqlEx;
            }
            if (e instanceof IOException ioEx) {
                throw ioEx;
            }
            player.sendMessage("Error restoring painting! Check server logs for more details!");
            ArtMap.instance().getLogger().log(Level.SEVERE, "Error restoring painting on easel.", e);
            return false;
        }
        return true;
    }

    void paint(ItemStack brush, Brush.BrushAction action) {
        dirty.set(true);
        if (currentBrush == null || !currentBrush.checkMaterial(brush)) {
            if (currentBrush != null)
                currentBrush.clean();
            currentBrush = getBrushType(brush);
        }
        if (currentBrush == null || canvas.isOffCanvas())
            return;

        long currentTime = System.currentTimeMillis();
        long strokeTime = currentTime - lastStroke;

        // FIX: Force LEFT_CLICK to always execute instantly, bypassing the cooldown starvation.
        if (action == Brush.BrushAction.LEFT_CLICK || strokeTime > currentBrush.getCooldown()) {
            currentBrush.paint(action, brush, strokeTime);
            // ONLY reset the timer if a stroke actually succeeded
            lastStroke = currentTime;
        }
    }

    private Brush getBrushType(ItemStack item) {
        for (Brush brush : new Brush[] { DYE, FILL, FLIP, DROPPER }) {
            if (brush.checkMaterial(item)) {
                return brush;
            }
        }
        return null;
    }

    public void updatePosition(float yaw, float pitch) {
        canvas.setYaw(yaw);
        canvas.setPitch(pitch);
    }

    private void addKit(Player player) {
        PlayerInventory pInv = player.getInventory();
        this.inventory = pInv.getContents();
        pInv.setStorageContents(this.getArtKit(0));
        if (artkitHotbars.containsKey(player.getUniqueId())) {
            ItemStack[] hotbar = artkitHotbars.get(player.getUniqueId());
            for (int i = 0; i < 9; i++) {
                player.getInventory().setItem(i, hotbar[i]);
            }
            player.getInventory().setItemInOffHand(hotbar[9]);
        } else {
            player.getInventory().setItemInOffHand(null);
        }
    }

    public void nextKitPage(Player player) {
        if (this.artkitPage < this.numPages() - 1) {
            this.artkitPage++;
            this.updateKitPage(player);
        }
    }

    public void prevKitPage(Player player) {
        if (this.artkitPage > 0) {
            this.artkitPage--;
            this.updateKitPage(player);
        }
    }

    private void updateKitPage(Player player) {
        ItemStack[] kit = this.getArtKit(this.artkitPage);
        ItemStack[] current = player.getInventory().getStorageContents();
        System.arraycopy(current, 0, kit, 0, 9);
        player.getInventory().setStorageContents(kit);
    }

    public boolean removeKit(Player player) {
        if (inventory == null || player == null) {
            return false;
        }
        ItemStack[] hotbar = new ItemStack[10];
        for (int i = 0; i < 9; i++) {
            hotbar[i] = player.getInventory().getItem(i);
        }
        hotbar[9] = player.getInventory().getItemInOffHand();
        artkitHotbars.put(player.getUniqueId(), hotbar);
        player.getOpenInventory().setCursor(null);

        player.getInventory().setContents(inventory);
        inventory = null;
        return true;
    }

    public static void clearHotbar(Player player) {
        artkitHotbars.remove(player.getUniqueId());
    }

    public boolean isInArtKit() {
        return this.inventory != null;
    }

    public Easel getEasel() {
        return easel;
    }

    private static void clearEditorLock(Player player) {
        if (player == null) return;
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (ArtistHandler.EDITOR_TAG.equals(pdc.get(ArtistHandler.EDITOR_ACTIVE_KEY, PersistentDataType.STRING))) {
            pdc.remove(ArtistHandler.EDITOR_ACTIVE_KEY);
        }
        player.removeMetadata("evergreen_editor_active", ArtMap.instance());
    }

    public void end(Player player) throws SQLException, IOException {
        try {
            // ALWAYS restore the player's real inventory first, regardless of Essentials or teleport status
            removeKit(player);

            if (player != null && player.isOnline() && !player.isDead()) {
                Location savedLastLoc = null;
                User essUser = null;
                if (Bukkit.getPluginManager().isPluginEnabled("Essentials")) {
                    try {
                        Essentials ess = Essentials.getPlugin(Essentials.class);
                        if (ess != null) {
                            essUser = ess.getUser(player.getUniqueId());
                            if (essUser != null) {
                                savedLastLoc = essUser.getLastLocation();
                            }
                        }
                    } catch (Throwable ignored) {
                        essUser = null;
                    }
                }
                try {
                    player.teleport(player.getLocation().add(0, 0.25, 0));
                    if (essUser != null && savedLastLoc != null) {
                        essUser.setLastLocation(savedLastLoc);
                    }
                } catch (Throwable t) {
                    ArtMap.instance().getLogger().log(Level.WARNING, "Failed to teleport player off easel cleanly.", t);
                }
            }

            easel.removeUser();
            canvas.stop();
            persistMap(true);
        } catch (Exception e) {
            if (player != null && player.isOnline()) {
                player.sendMessage("Error saving painting on easel. Check logs for more details.");
            }
            ArtMap.instance().getLogger().log(Level.SEVERE, "Error saving painting on easel.", e);
        } finally {
            removeKit(player);
            clearEditorLock(player);
            active = false;
        }
    }

    public synchronized void persistMap(boolean resetRenderer) throws SQLException, IOException, NoSuchFieldException,
            IllegalAccessException {
        saveSeq.incrementAndGet();
        byte[] mapData = canvas.getMap();
        // Flush even a pending autosave on exit. Never publish before the draft is safe.
        if (dirty.get() || pendingSave) {
            ArtMap.instance().getArtDatabase().saveInProgressArt(map, mapData, canvas.getAxisLength());
            dirty.set(false);
            pendingSave = false;
        }
        map.setMap(mapData, resetRenderer);
    }

    private boolean pendingSave;

    public synchronized void saveSnapshot(byte[] data, long seq) throws SQLException, IOException {
        if (!active || saveSeq.get() != seq) return;
        try {
            ArtMap.instance().getArtDatabase().saveInProgressArt(map, data, canvas.getAxisLength());
            pendingSave = false;
        } catch (SQLException | IOException ex) {
            dirty.set(true);
            throw ex;
        }
    }

    /**
     * Main-thread autosave snapshot: updates worldMap.colors + dirty flag on the main thread
     * (zero stale-overwrite race!) and returns pixel bytes for async SQLite persistence, or null if clean.
     */
    public synchronized byte[] snapshotForAutoSave() throws NoSuchFieldException, IllegalAccessException {
        if (!active || !dirty.get()) {
            return null;
        }
        saveSeq.incrementAndGet();
        byte[] mapData = canvas.getMap();
        map.setMap(mapData, false);
        pendingSave = true;
        dirty.set(false);
        return mapData;
    }

    public long getSaveSeq() {
        return saveSeq.get();
    }

    public Map getMap() {
        return this.map;
    }

    public boolean isActive() {
        return active;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    public void setDirty(boolean dirty) {
        this.dirty.set(dirty);
    }

    void sendMap(Player player) {
        if (dirty.get()) map.update(player);
    }

    public void clearMap() throws NoSuchFieldException, IllegalAccessException, SQLException, IOException {
        canvas.clear();
        dirty.set(true);
        this.persistMap(false);
    }

    public boolean lastPaintActionWithin(int time, TimeUnit unit) {
        return System.currentTimeMillis() < unit.toMillis(time) + lastStroke;
    }

    private static WeakReference<List<ItemStack[]>> kitReference = new WeakReference<>(new LinkedList<>());

    private int numPages() {
        int numDyes = ArtMap.instance().getDyePalette().getDyes(DyeType.DYE).length;
        return (int) Math.ceil(numDyes / 18d);
    }

    private ItemStack[] getArtKit(int page) {
        if (kitReference.get() != null && !kitReference.get().isEmpty()) {
            return kitReference.get().get(page).clone();
        }
        synchronized (kitReference) {
            if (kitReference.get() != null && !kitReference.get().isEmpty()) {
                return kitReference.get().get(page).clone();
            }
            kitReference = new WeakReference<>(new LinkedList<>());
            Palette palette = ArtMap.instance().getDyePalette();
            int numDyes = palette.getDyes(DyeType.DYE).length;
            int pages = (int) Math.ceil(numDyes / 18d);
            for (int pg = 0; pg < pages; pg++) {
                ItemStack[] itemStack = new ItemStack[36];
                Arrays.fill(itemStack, new ItemStack(Material.AIR));

                for (int j = 0; j < 18; j++) {
                    if (((pg * 18) + j) >= numDyes) {
                        break;
                    }
                    ArtDye dye = palette.getDyes(DyeType.DYE)[(pg * 18) + j];
                    itemStack[j + 9] = ItemUtils.addKey(dye.toItem(), ArtItem.KIT_KEY);
                }

                if (pg != 0) {
                    ItemStack back = new ItemStack(Material.MAGENTA_GLAZED_TERRACOTTA);
                    ItemMeta meta = back.getItemMeta();
                    meta.setDisplayName(Lang.ARTKIT_PREV.get());
                    meta.setLore(Arrays.asList("Artkit:Back"));
                    back.setItemMeta(meta);
                    itemStack[27] = back;
                }
                if (pg < pages - 1) {
                    ItemStack next = new ItemStack(Material.MAGENTA_GLAZED_TERRACOTTA);
                    ItemMeta meta = next.getItemMeta();
                    meta.setDisplayName(Lang.ARTKIT_NEXT.get());
                    meta.setLore(Arrays.asList("Artkit:Next"));
                    next.setItemMeta(meta);
                    itemStack[35] = next;
                }

                itemStack[29] = ArtMaterial.FEATHER.getItem();
                itemStack[30] = ArtMaterial.COAL.getItem();
                itemStack[31] = ArtMaterial.COMPASS.getItem();
                itemStack[32] = ArtMaterial.PAINTBUCKET.getItem();
                itemStack[33] = ArtMaterial.SPONGE.getItem();
                if (!ArtMap.instance().getConfiguration().DISABLE_PAINTBRUSH) {
                    itemStack[34] = ArtMaterial.PAINT_BRUSH.getItem();
                }
                kitReference.get().add(itemStack);
            }
        }

        return kitReference.get().get(page).clone();
    }
}