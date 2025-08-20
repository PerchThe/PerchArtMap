package me.Fupery.ArtMap.Menu.HelpMenu;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.Menu.API.ChildMenu;
import me.Fupery.ArtMap.Menu.API.ListMenu;
import me.Fupery.ArtMap.Menu.API.SoundCompat;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.Menu.Handler.CacheableMenu;
import me.Fupery.ArtMap.Recipe.ArtItem;
import me.Fupery.ArtMap.Utils.ItemUtils;

public class ArtistArtworksMenu extends ListMenu implements ChildMenu {

    private final UUID artist;
    private final String artistName;
    private final ArtistMenu parent;
    private final boolean adminViewing;

    // Decorative pane slots matching ArtistMenu
    private static final int[] WSGP_SLOTS = {5,50,48,3,0,8,45,53};
    private static final int[] GSGP_SLOTS = {9,10,16,17,36,37,43,44,1,2,6,7,46,47,51,52};

    public ArtistArtworksMenu(ArtistMenu parent, UUID artist, String artistName, boolean adminViewing, int page) {
        super(formatTitle(artistName), page);
        this.parent = parent;
        this.artist = artist;
        this.artistName = artistName;
        this.adminViewing = adminViewing;
    }

    private static String formatTitle(String artistName) {
        String titleTemplate = ChatColor.DARK_BLUE + Lang.MenuTitle.MENU_ARTWORKS.get();
        String title = String.format(titleTemplate, artistName);
        if (title.length() <= 32) return title;
        return (artistName.length() <= 30) ? ChatColor.DARK_BLUE + artistName : ChatColor.DARK_BLUE + artistName.substring(0, 29);
    }

    public static boolean isPreviewItem(ItemStack item) {
        return item != null && item.getType() == Material.FILLED_MAP && item.hasItemMeta()
                && item.getItemMeta().hasLore() && item.getItemMeta().getLore().get(0).equals(ArtItem.PREVIEW_KEY);
    }

    @Override
    public CacheableMenu getParent(Player viewer) {
        return parent;
    }

    @Override
    public void onMenuCloseEvent(Player viewer, MenuCloseReason reason) {
        if (reason == MenuCloseReason.SPECIAL) return;
        ItemStack offHand = viewer.getInventory().getItemInOffHand();
        if (isPreviewItem(offHand)) viewer.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
    }

    @Override
    protected Future<List<Button>> getListItems() {
        FutureTask<List<Button>> task = new FutureTask<>(() -> {
            List<MapArt> artworks;
            try {
                artworks = ArtMap.instance().getArtDatabase().listMapArt(this.artist);
            } catch (SQLException e) {
                ArtMap.instance().getLogger().log(Level.SEVERE, "Database error!", e);
                return new ArrayList<>();
            }

            List<Button> buttons = new LinkedList<>();
            for (MapArt artwork : artworks) {
                if (artwork.getArtistName() == null) {
                    artwork = artwork.setAristName(this.artistName);
                }
                buttons.add(new PreviewButton(this, artwork, adminViewing));
            }
            return buttons;
        });

        ArtMap.instance().getScheduler().SYNC.run(task);
        return task;
    }

    @Override
    public Future<Button[]> getButtons() {
        int inventorySize = 54;
        Button[] buttons = new Button[inventorySize];

        List<Button> cachedButtons;
        try {
            cachedButtons = getListItems().get();
        } catch (Exception e) {
            ArtMap.instance().getLogger().log(Level.SEVERE, "Interrupted creating menu buttons!", e);
            cachedButtons = new ArrayList<>();
        }

        boolean[] occupied = new boolean[inventorySize];

        // Reserved slots
        occupied[4] = true;
        occupied[49] = true;

        // Decorative panes
        for (int slot : WSGP_SLOTS) {
            if (slot >= 0 && slot < inventorySize) {
                buttons[slot] = new Button(Material.WHITE_STAINED_GLASS_PANE, " ") {
                    @Override
                    public void onClick(Player player, ClickType clickType) {}
                };
                occupied[slot] = true;
            }
        }
        for (int slot : GSGP_SLOTS) {
            if (slot >= 0 && slot < inventorySize) {
                buttons[slot] = new Button(Material.ORANGE_STAINED_GLASS_PANE, " ") {
                    @Override
                    public void onClick(Player player, ClickType clickType) {}
                };
                occupied[slot] = true;
            }
        }

        // Free slots for artworks
        List<Integer> freeSlots = new ArrayList<>();
        for (int i = 0; i < inventorySize; i++) {
            if (!occupied[i]) freeSlots.add(i);
        }

        int maxButtonsPerPage = freeSlots.size();
        int start = page * maxButtonsPerPage;
        int end = Math.min(start + maxButtonsPerPage, cachedButtons.size());

        int index = 0;
        for (int slot : freeSlots) {
            if (start + index >= end) break;
            buttons[slot] = cachedButtons.get(start + index);
            index++;
            occupied[slot] = true;
        }

        // Back button at slot 0
        if (page < 1) {
            if (this.parent != null) {
                String[] back = { ChatColor.GRAY + "« " + ChatColor.RED + "Previous Menu" };
                buttons[0] = new Button(Material.RED_STAINED_GLASS_PANE, back) {
                    @Override
                    public void onClick(Player player, ClickType clickType) {
                        SoundCompat.UI_BUTTON_CLICK.play(player);
                        ArtMap.instance().getMenuHandler().openMenu(player, parent);
                    }
                };
            } else {
                buttons[0] = new Button(Material.BARRIER, "Close") {
                    @Override
                    public void onClick(Player player, ClickType clickType) {}
                };
            }
        } else {
            buttons[0] = new PageButton(false);
            buttons[0].setAmount(page);
        }
        occupied[0] = true;

        // Forward button at slot 8
        int startIndexNextPage = (page + 1) * maxButtonsPerPage;
        if (startIndexNextPage < cachedButtons.size()) {
            buttons[8] = new PageButton(true);
            buttons[8].setAmount(page + 2);
        } else {
            buttons[8] = new Button(Material.WHITE_STAINED_GLASS_PANE, " ") {
                @Override
                public void onClick(Player player, ClickType clickType) {}
            };
        }
        occupied[8] = true;

        return CompletableFuture.completedFuture(buttons);
    }

    private static class PreviewButton extends Button {

        private final MapArt artwork;
        private final ArtistArtworksMenu menu;
        private final boolean adminButton;

        private PreviewButton(ArtistArtworksMenu menu, MapArt artwork, boolean adminButton) {
            super(Material.FILLED_MAP);
            this.artwork = artwork;
            this.menu = menu;
            this.adminButton = adminButton;

            MapMeta meta = (MapMeta) artwork.getMapItem().getItemMeta();
            meta.setMapView(ArtMap.getMap(artwork.getMapId()));
            meta.setLocationName(artwork.getTitle());
            List<String> lore = meta.hasLore() ? meta.getLore() : new ArrayList<>();
            lore.add(HelpMenu.CLICK);
            if (adminButton) lore.add(ChatColor.GOLD + Lang.ADMIN_RECIPE.get());
            meta.setLore(lore);
            setItemMeta(meta);
        }

        @Override
        public void onClick(Player player, ClickType clickType) {
            if (clickType == ClickType.LEFT) {
                ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.SWITCH);
                ArtMap.instance().getMenuHandler().openMenu(player, new ArtPieceMenu(menu, artwork, player));
            } else if (clickType == ClickType.RIGHT) {
                if (player.hasPermission("artmap.admin")) {
                    SoundCompat.BLOCK_CLOTH_FALL.play(player);
                    ArtMap.instance().getScheduler().SYNC.run(() -> ItemUtils.giveItem(player, artwork.getMapItem()));
                } else if (adminButton) {
                    Lang.NO_PERM.send(player);
                }
            }
        }
    }
}

