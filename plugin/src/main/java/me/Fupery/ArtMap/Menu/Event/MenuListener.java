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
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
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
            handler.fireClickEvent(
                    player,
                    interactEvent.getSlot(),
                    interactEvent.getClick(),
                    interactEvent.getInventory()
            );
        } else if (event instanceof MenuEvent.MenuCloseEvent closeEvent) {
            handler.closeMenu(player, closeEvent.getReason());
        }
    }

    @EventHandler
    public void onMenuInteract(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!handler.isTrackingPlayer(player)) return;

        Inventory top = player.getOpenInventory().getTopInventory();
        Inventory clicked = event.getClickedInventory();

        // Cancel DOUBLE_CLICK / COLLECT_TO_CURSOR everywhere while menu is open to prevent GUI item theft/dupes
        if (event.getClick() == ClickType.DOUBLE_CLICK
                || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }

        // Cancel all top-inventory interactions (menu itself)
        if (clicked != null && clicked.equals(top)) {
            event.setCancelled(true);

            int slot = event.getSlot();
            if (handler.isButtonSlot(player, slot)) {
                handler.refreshButtonSlot(player, slot); // Reset button
            }

            fireMenuEvent(new MenuEvent.MenuInteractEvent(player, clicked, slot, event.getClick()));
            return;
        }

        // Cancel shift-click / move-to-other-inventory from bottom inventory into menu
        if (clicked != null && !clicked.equals(top)) {
            ClickType type = event.getClick();
            if (type == ClickType.SHIFT_LEFT
                    || type == ClickType.SHIFT_RIGHT
                    || event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onItemDrag(InventoryDragEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!handler.isTrackingPlayer(player)) return;

        Inventory top = player.getOpenInventory().getTopInventory();
        if (event.getInventory().equals(top)) {
            event.setResult(Event.Result.DENY);
            event.setCancelled(true);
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

            // Remove preview items cleanly without mutating ItemStack.setType(...)
            event.getDrops().removeIf(item -> item != null && ArtistArtworksMenu.isPreviewItem(item));
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (handler.isTrackingPlayer(player)) {
            event.setCancelled(true); // Prevent swapping while menu is open
        }
    }
}




