package me.Fupery.ArtMap.Menu.API;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.logging.Level;

import me.Fupery.ArtMap.Menu.Button.ArtistMenuButton;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryType;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Button.CloseButton;
import me.Fupery.ArtMap.Menu.Button.LinkedButton;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.Menu.Event.MenuFactory;
import me.Fupery.ArtMap.Menu.Handler.CacheableMenu;

public abstract class ListMenu extends CacheableMenu {

    private static final char LEFT_ARROW = '\u2B05';
    private static final char RIGHT_ARROW = '\u27A1';

    protected int page;
    protected List<Button> cachedButtons;
    protected Optional<MenuFactory> parent = Optional.empty();

    protected ListMenu(String heading, int page) {
        super(heading, new MenuType(54)); // force full 6-row chest
        this.page = page;
        this.cachedButtons = null;
    }

    // NEW: allows custom size (e.g., 45 slots)
    protected ListMenu(String heading, int size, int page) {
        super(heading, new MenuType(size));
        this.page = page;
        this.cachedButtons = null;
    }

    protected ListMenu(String heading, MenuFactory parent, int page) {
        super(heading, new MenuType(54)); // force full 6-row chest
        this.page = page;
        this.cachedButtons = null;
        this.parent = Optional.of(parent);
    }

    public String getHeading() {
        return this.heading;
    }

    @Override
    public void onMenuOpenEvent(Player viewer) {
    }

    @Override
    public void onMenuRefreshEvent(Player viewer) {
    }

    @Override
    public void onMenuClickEvent(Player viewer, int slot, ClickType click) {
    }

    @Override
    public void onMenuCloseEvent(Player viewer, MenuCloseReason reason) {
    }

    @Override
    public Future<Button[]> getButtons() {
        int maxButtons = 52;
        Button[] buttons = new Button[maxButtons + 2]; // Makes the 54

        if (page < 1) {
            if (this.parent.isPresent()) {
                String[] back = { ChatColor.GRAY.toString() + ("«") + (" ") + ChatColor.RED.toString() + ("Previous Page") };
                buttons[0] = new ArtistMenuButton(this.parent.get(), Material.RED_STAINED_GLASS_PANE, back);
            } else {
                buttons[0] = new CloseButton();
            }
        } else {
            buttons[0] = new PageButton(false);

            if (page > 0) {
                buttons[0].setAmount(page);
            }
        }
        
        if(cachedButtons == null) {
            try {
                cachedButtons = getListItems().get();
            } catch (InterruptedException | ExecutionException e) {
                ArtMap.instance().getLogger().log(Level.SEVERE,"Interrupted creating menu buttons!",e);
            }
        }

        List<Button> listItems = cachedButtons;
        
        int start = page * maxButtons;
        int pageLength = listItems.size() - start;

        if (pageLength > 0) {
            int end = (pageLength >= maxButtons) ? maxButtons : pageLength;
            System.arraycopy(listItems.toArray(), start, buttons, 1, end);

            if (listItems.size()> (maxButtons + start)) {
                buttons[maxButtons + 1] = new PageButton(true);

                if (page < 64) {
                    buttons[maxButtons + 1].setAmount(page + 1);
                }

            }
        }

        // --- BORDER DECORATION ---
        int rows = 6; // 54-slot chest = 6 rows
        int cols = 9;

        for (int slot = 0; slot < buttons.length; slot++) {
            // If already occupied by a real button, skip
            if (buttons[slot] != null) continue;

            int row = slot / cols;
            int col = slot % cols;

            boolean isBorder = (row == 0 || row == rows - 1 || col == 0 || col == cols - 1);

            if (isBorder) {
                Material paneType = ((row + col) % 2 == 0)
                        ? Material.ORANGE_STAINED_GLASS_PANE
                        : Material.WHITE_STAINED_GLASS_PANE;

                buttons[slot] = new Button(paneType, " ") {
                    @Override
                    public void onClick(Player player, ClickType clickType) {
                        // do nothing — purely decorative
                    }
                };
            }
        }

        return CompletableFuture.completedFuture(buttons);
    }

    protected void changePage(Player player, boolean forward) {
        if (forward) page++;
        else page--;
        refresh(player);
    }

    protected abstract Future<List<Button>> getListItems();

    protected class PageButton extends Button {

        boolean forward;

        public PageButton(boolean forward) {
			super(forward ? Material.GREEN_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE, forward ? ChatColor.GRAY.toString() + ("»") + ("") + ChatColor.GREEN.toString() + ("Next Page") : ChatColor.GRAY.toString() + ("«") + (" ") + ChatColor.RED.toString() + ("Previous Page"));
            this.forward = forward;
        }

        @Override
        public void onClick(Player player, ClickType clickType) {
            SoundCompat.UI_BUTTON_CLICK.play(player);
            changePage(player, forward);
        }

        @Override
        public int hashCode() {
            final int prime = 31;
            int result = super.hashCode();
            result = prime * result + getEnclosingInstance().hashCode();
            result = prime * result + (forward ? 1231 : 1237);
            return result;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj)
                return true;
            if (!super.equals(obj))
                return false;
            if (getClass() != obj.getClass())
                return false;
            PageButton other = (PageButton) obj;
            if (!getEnclosingInstance().equals(other.getEnclosingInstance()))
                return false;
            return (forward != other.forward);
        }

        private ListMenu getEnclosingInstance() {
            return ListMenu.this;
        }

        
    }
}
