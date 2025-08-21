package me.Fupery.ArtMap.Menu.Event;

import me.Fupery.ArtMap.Menu.Handler.MenuHandler;
import me.Fupery.ArtMap.Menu.HelpMenu.ArtistArtworksMenu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public class MenuListener implements Listener {

    private final MenuHandler handler;

    public MenuListener(MenuHandler handler, JavaPlugin plugin) {
        this.handler = handler;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void fireMenuEvent(MenuEvent event) {
        Player player = event.getPlayer();
        if (event instanceof MenuEvent.MenuInteractEvent interactEvent) {
            // ✅ Pass clicked inventory so we only handle menu clicks
            handler.fireClickEvent(player,
                    interactEvent.getSlot(),
                    interactEvent.getClick(),
                    interactEvent.getClickedInventory());
        } else if (event instanceof MenuEvent.MenuCloseEvent closeEvent) {
            handler.closeMenu(player, closeEvent.getReason());
        }
    }

    @EventHandler
    public void onMenuInteract(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!handler.isTrackingPlayer(player)) return;

        Inventory top = player.getOpenInventory().getTopInventory();

        // If click is inside the menu (top inventory), always cancel
        if (event.getClickedInventory() == top) {
            event.setCancelled(true);
            fireMenuEvent(new MenuEvent.MenuInteractEvent(player, event.getClickedInventory(), event.getSlot(), event.getClick()));
            return;
        }

        // Prevent shift-clicks from moving items into the menu
        if (event.isShiftClick()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onItemDrag(InventoryDragEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!handler.isTrackingPlayer(player)) return;

        Inventory top = player.getOpenInventory().getTopInventory();

        // If ANY of the dragged slots are in the menu, cancel
        for (int slot : event.getRawSlots()) {
            if (slot < top.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onMenuClose(InventoryCloseEvent event) {
        Player player = (Player) event.getPlayer();
        if (handler.isTrackingPlayer(player)) {
            fireMenuEvent(new MenuEvent.MenuCloseEvent(player, event.getInventory(), MenuCloseReason.CLIENT));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (handler.isTrackingPlayer(player)) {
            fireMenuEvent(new MenuEvent.MenuCloseEvent(player, MenuCloseReason.QUIT));
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (handler.isTrackingPlayer(player)) {
            fireMenuEvent(new MenuEvent.MenuCloseEvent(player, MenuCloseReason.DEATH));
            for (ItemStack item : event.getDrops()) {
                if (ArtistArtworksMenu.isPreviewItem(item)) {
                    item.setType(Material.AIR);
                }
            }
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (handler.isTrackingPlayer(player)) {
            // Prevent swapping while menu is open
            event.setCancelled(true);
        }
    }
}

