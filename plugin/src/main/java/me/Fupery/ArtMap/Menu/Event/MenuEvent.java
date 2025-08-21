package me.Fupery.ArtMap.Menu.Event;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;

public abstract class MenuEvent {

    private final Player player;
    private final Inventory inventory;

    protected MenuEvent(Player player, Inventory inventory) {
        this.player = player;
        this.inventory = inventory;
    }

    public Player getPlayer() {
        return player;
    }

    public Inventory getInventory() {
        return inventory;
    }

    // --- Menu Close Event ---
    public static class MenuCloseEvent extends MenuEvent {
        private final MenuCloseReason reason;

        public MenuCloseEvent(Player player, Inventory inventory, MenuCloseReason reason) {
            super(player, inventory);
            this.reason = reason;
        }

        public MenuCloseEvent(Player player, MenuCloseReason reason) {
            super(player, null);
            this.reason = reason;
        }

        public MenuCloseReason getReason() {
            return reason;
        }
    }

    // --- Menu Interact Event ---
    public static class MenuInteractEvent extends MenuEvent {
        private final int slot;
        private final ClickType click;

        public MenuInteractEvent(Player player, Inventory clickedInventory, int slot, ClickType click) {
            super(player, clickedInventory);
            this.slot = slot;
            this.click = click;
        }

        public int getSlot() {
            return slot;
        }

        public ClickType getClick() {
            return click;
        }

        // This fixes your error
        public Inventory getClickedInventory() {
            return getInventory();
        }
    }
}

