package me.Fupery.ArtMap.Menu.API;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;

/**
 * Wrapper around Bukkit inventories, supporting both InventoryTypes
 * and custom chest sizes (multiples of 9 between 9 and 54).
 */
public class MenuType {

    private final InventoryType type;
    private final int size; // used only if type == CHEST

    /**
     * Create a MenuType using a Bukkit InventoryType.
     */
    public MenuType(InventoryType type) {
        this.type = type;
        this.size = type.getDefaultSize();
    }

    /**
     * Create a custom chest size menu.
     * Size must be a multiple of 9 between 9 and 54.
     */
    public MenuType(int size) {
        if (size < 9 || size > 54 || size % 9 != 0) {
            throw new IllegalArgumentException("Chest size must be 9–54 and a multiple of 9. Got: " + size);
        }
        this.type = InventoryType.CHEST;
        this.size = size;
    }

    public Inventory createInventory(Player player, String title) {
        if (type == InventoryType.CHEST) {
            return Bukkit.createInventory(player, size, title);
        }
        return Bukkit.createInventory(player, type, title);
    }

    public InventoryType getType() {
        return type;
    }

    public int getSize() {
        return size;
    }
}
