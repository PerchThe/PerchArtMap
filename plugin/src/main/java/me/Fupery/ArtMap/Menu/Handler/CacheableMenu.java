package me.Fupery.ArtMap.Menu.Handler;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryType; // <-- needed
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.Menu.API.MenuTemplate;
import me.Fupery.ArtMap.Menu.API.MenuType;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.api.Config.Lang;

public abstract class CacheableMenu implements MenuTemplate {

    protected String heading;
    protected MenuType type;
    private Button[] buttons;
    private boolean open = false;

    protected CacheableMenu(String heading, InventoryType type) {
        this.heading = Lang.MenuTitle.MENU_HEADER.get() + heading;
        this.heading = (this.heading.length() > 32) ? this.heading.substring(0, 32) : this.heading;
        this.type = new MenuType(type);
    }

    protected CacheableMenu(String heading, MenuType type) {
        this.heading = Lang.MenuTitle.MENU_HEADER.get() + heading;
        this.heading = (this.heading.length() > 32) ? this.heading.substring(0, 32) : this.heading;
        this.type = type;
    }

    private void setButtonsSync(Inventory inventory, Button[] buttonsToSet) {
        this.buttons = buttonsToSet;
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack toSet;
            if (buttons != null && slot < buttons.length && buttons[slot] != null) {
                // Button is used directly, matching your original codebase
                toSet = buttons[slot];
            } else {
                toSet = new ItemStack(Material.AIR);
            }
            inventory.setItem(slot, toSet);
        }
    }

    Inventory open(Player player) {
        Inventory inventory = this.type.createInventory(player, heading);

        // Load buttons async, apply sync
        ArtMap.instance().getScheduler().ASYNC.run(() -> {
            Button[] loadedButtons;
            try {
                loadedButtons = getButtons().get();
            } catch (InterruptedException | ExecutionException e) {
                ArtMap.instance().getLogger().warning("Failure loading menu buttons. Please submit a GitLab issue!");
                loadedButtons = new Button[0];
            }

            Button[] finalLoadedButtons = loadedButtons;
            ArtMap.instance().getScheduler().SYNC.run(() -> {
                setButtonsSync(inventory, finalLoadedButtons);
                player.openInventory(inventory);
                onMenuOpenEvent(player);
                this.open = true;
            });
        });

        return inventory;
    }

    protected void refresh(Player player) {
        Inventory inventory = player.getOpenInventory().getTopInventory();
        if (inventory == null) return;

        ArtMap.instance().getScheduler().ASYNC.run(() -> {
            Button[] loadedButtons;
            try {
                loadedButtons = getButtons().get();
            } catch (InterruptedException | ExecutionException e) {
                ArtMap.instance().getLogger().warning("Failure refreshing menu buttons. Please submit a GitLab issue!");
                loadedButtons = new Button[0];
            }

            Button[] finalLoadedButtons = loadedButtons;
            ArtMap.instance().getScheduler().SYNC.run(() -> {
                setButtonsSync(inventory, finalLoadedButtons);
                player.updateInventory();
                onMenuRefreshEvent(player);
            });
        });
    }

    // NEW: 4-argument click signature, but only act on top-inventory clicks
    void click(Player player, int slot, ClickType clickType, Inventory clickedInventory) {
        Inventory topInventory = player.getOpenInventory().getTopInventory();
        if (clickedInventory == null || topInventory == null || !clickedInventory.equals(topInventory)) {
            return; // allow player-inventory interactions
        }

        if (buttons != null && slot >= 0 && slot < buttons.length && buttons[slot] != null) {
            buttons[slot].onClick(player, clickType);
        }
        onMenuClickEvent(player, slot, clickType);
    }

    void close(Player player, MenuCloseReason reason) {
        if (reason.shouldCloseInventory()) player.closeInventory();
        onMenuCloseEvent(player, reason);
        this.open = false;
    }

    boolean isOpen() {
        return open;
    }

    /* ======== Interface methods from MenuTemplate must remain PUBLIC ======== */

    @Override
    public abstract Future<Button[]> getButtons();

    @Override
    public void onMenuOpenEvent(Player player) { }

    @Override
    public void onMenuRefreshEvent(Player player) { }

    @Override
    public void onMenuClickEvent(Player player, int slot, ClickType clickType) { }

    @Override
    public void onMenuCloseEvent(Player player, MenuCloseReason reason) { }
}
