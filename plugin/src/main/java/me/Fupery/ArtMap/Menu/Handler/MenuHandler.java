package me.Fupery.ArtMap.Menu.Handler;

import me.Fupery.ArtMap.Menu.API.ChildMenu;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.Menu.Event.MenuFactory;
import me.Fupery.ArtMap.Menu.Event.MenuListener;
import me.Fupery.ArtMap.Menu.HelpMenu.*;
import me.Fupery.ArtMap.api.Config.Lang;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MenuHandler {

    public final MenuList MENU = new MenuList();
    private final ConcurrentHashMap<UUID, CacheableMenu> openMenus = new ConcurrentHashMap<>();
    private final String menuKey;

    public MenuHandler(JavaPlugin plugin) {
        new MenuListener(this, plugin);

        // Condense color codes to a single replaceable character
        String key = showColorCodes(Lang.MenuTitle.MENU_HEADER.get().trim().toLowerCase());

        // Strip trailing color code if it exists
        if (key.endsWith("$")) {
            key = key.substring(0, key.length() - 1).trim();
        }

        menuKey = key;
    }

    private String showColorCodes(String input) {
        return input.replace('§', '$').replace('&', '$');
    }

    public boolean isTrackingPlayer(Player player) {
        InventoryView view = player.getOpenInventory();
        if (view == null) return false;
        String title = view.getTitle();
        if (title == null) return false;
        return showColorCodes(title).toLowerCase().startsWith(menuKey);
    }

    public void openMenu(Player viewer, CacheableMenu menu) {
        if (isTrackingPlayer(viewer)) {
            closeMenu(viewer, MenuCloseReason.SWITCH);
        } else {
            viewer.closeInventory(); // Close any other open inventory
        }
        openMenus.put(viewer.getUniqueId(), menu);
        menu.open(viewer);
    }

    public void fireClickEvent(Player viewer, int slot, ClickType click, Inventory clickedInventory) {
        if (!isTrackingPlayer(viewer)) return;

        CacheableMenu menu = openMenus.get(viewer.getUniqueId());
        if (menu != null) {
            // Prevent players from taking items from the menu
            if (clickedInventory.equals(viewer.getOpenInventory().getTopInventory())) {
                menu.click(viewer, slot, click, clickedInventory);
            }
        }
    }

    public void refreshMenu(Player viewer) {
        if (!isTrackingPlayer(viewer)) return;

        CacheableMenu menu = openMenus.get(viewer.getUniqueId());
        if (menu != null) {
            menu.refresh(viewer);
        }
    }

    public boolean isButtonSlot(Player player, int slot) {
        CacheableMenu menu = openMenus.get(player.getUniqueId());
        if (menu == null) return false;

        Inventory inv = player.getOpenInventory().getTopInventory();
        if (inv == null) return false;

        // Check if the menu has a button at this slot
        Button button = menu.getButton(slot); // Assuming CacheableMenu has getButton(slot)
        return button != null;
    }

    /**
     * Refreshes the given button slot in the player's open menu to its intended state.
     */
    public void refreshButtonSlot(Player player, int slot) {
        CacheableMenu menu = openMenus.get(player.getUniqueId());
        if (menu == null) return;

        Inventory inv = player.getOpenInventory().getTopInventory();
        if (inv == null) return;

        Button button = menu.getButton(slot);
        if (button != null) {
            inv.setItem(slot, button.getItem()); // Reset the slot to the intended item
        }
    }

    public void closeMenu(Player viewer, MenuCloseReason reason) {
        if (!isTrackingPlayer(viewer)) return;

        CacheableMenu menu = openMenus.get(viewer.getUniqueId());
        if (menu != null) {
            menu.close(viewer, reason);

            if (menu instanceof ChildMenu child && reason == MenuCloseReason.BACK) {
                openMenu(viewer, child.getParent(viewer));
            } else {
                openMenus.remove(viewer.getUniqueId());
            }
        }
    }

    public void closeAll() {
        for (UUID uuid : openMenus.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                closeMenu(player, MenuCloseReason.SYSTEM);
            }
        }
        openMenus.clear();
    }

    public static class MenuList {
        public final MenuFactory HELP = new StaticMenuFactory(HelpMenu::new);
        public final MenuFactory DYES = new StaticMenuFactory(DyeMenu::new);
        public final MenuFactory TOOLS = new StaticMenuFactory(ToolMenu::new);
        public final MenuFactory ARTIST = new DynamicMenuFactory(ArtistMenu::new);
        public final MenuFactory RECIPE = new ConditionalMenuFactory(new ConditionalMenuFactory.ConditionalGenerator() {
            @Override
            public CacheableMenu getConditionTrue() {
                return new RecipeMenu(true);
            }

            @Override
            public CacheableMenu getConditionFalse() {
                return new RecipeMenu(false);
            }

            @Override
            public boolean evaluateCondition(Player viewer) {
                return viewer.hasPermission("artmap.admin");
            }
        });
    }
}



