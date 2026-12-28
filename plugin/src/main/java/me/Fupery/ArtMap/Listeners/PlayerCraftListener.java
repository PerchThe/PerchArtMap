package me.Fupery.ArtMap.Listeners;

import java.sql.SQLException;
import java.util.logging.Level;

import me.Fupery.ArtMap.Recipe.ArtItem;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.CartographyInventory;
import org.bukkit.inventory.ItemStack;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.api.Exception.ArtMapException;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.Utils.ItemUtils;
import me.Fupery.ArtMap.api.Utils.VersionHandler.BukkitVersion;

class PlayerCraftListener implements RegisteredListener {

    @EventHandler
    public void onPlayerCraftEvent(CraftItemEvent event) {
        if(!ArtItem.isArtwork(event.getCurrentItem())) {
            return;
        }
        ItemStack result = event.getCurrentItem();

        // Tuinity fork sends nulls sometimes so handle it.
        if (result == null) {
            return;
        }
        // Disallow players from copying ArtMap maps in the crafting table
        if (result.getType() == Material.FILLED_MAP) {
            MapArt art;
            try {
                art = ArtMap.instance().getArtDatabase().getArtwork(ItemUtils.getMapID(result)
                    .orElseThrow(()-> new ArtMapException("Artwork does not have a mapview!")))
                    .orElseThrow(()-> new ArtMapException("Artwork not found!"));
            } catch (SQLException | ArtMapException e) {
                ArtMap.instance().getLogger().log(Level.SEVERE, "Database error!", e);
                event.getWhoClicked().sendMessage("Error Retrieving Artwork check logs.");
                return;
            }
            if (art != null) {
                if (event.getWhoClicked().getUniqueId().equals(art.getArtistPlayer().getUniqueId())) {
                    Player player = (Player) event.getWhoClicked();
                    ItemStack artworkItem = art.getMapItem();
                    if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                        onShiftClick(artworkItem, player, event);
                    } else {
                        result.setItemMeta(artworkItem.getItemMeta());
                    }
                } else {
                    Lang.NO_CRAFT_PERM.send(event.getWhoClicked());
                    event.setResult(Event.Result.DENY);
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if(!ArtItem.isArtwork(event.getCurrentItem())) {
            return;
        }
        // Tuinity fork sometimes throws a null even down the pipe
        if (event == null) {
            return;
        }
        // one check this if 1.14+
        if (ArtMap.instance().getBukkitVersion().getVersion().isLessThan(BukkitVersion.v1_14)) {
            return;
        }
        // exit if not a cartogaphy inventory
        if (!(event.getInventory() instanceof CartographyInventory)) {
            return;
        }
        // if the result is empty there is nothing to do
        ItemStack result = event.getCurrentItem();
        if (result == null) {
            return;
        }
        // Disallow players from copying ArtMap maps in the crafting table
        if (result.getType() == Material.FILLED_MAP) {
            MapArt art;
            try {
                art = ArtMap.instance().getArtDatabase().getArtwork(ItemUtils.getMapID(result)
                    .orElseThrow(()-> new ArtMapException("Artwork does not have a mapview!")))
                    .orElseThrow(()-> new ArtMapException("Artwork not found!"));
            } catch (SQLException | ArtMapException e) {
                ArtMap.instance().getLogger().log(Level.SEVERE, "Database error!", e);
                event.getWhoClicked().sendMessage("Error Retrieving Artwork check logs.");
                return; 
            }
            if (art != null) {
                if (event.getWhoClicked().getUniqueId().equals(art.getArtistPlayer().getUniqueId())) {
                    ItemStack artworkItem = art.getMapItem();
                    result.setItemMeta(artworkItem.getItemMeta());
                } else {
                    Lang.NO_CRAFT_PERM.send(event.getWhoClicked());
                    event.setResult(Event.Result.DENY);
                    event.setCancelled(true);
                }
            }
        } 
    }


    private void onShiftClick(ItemStack artworkItem, Player player, CraftItemEvent event) {
        event.setCancelled(true);

        ItemStack[] items = event.getInventory().getMatrix();
        int minStack = Integer.MAX_VALUE;
        int nonEmptySlots = 0;
        for (ItemStack item : items) {
            if (item != null && item.getType() != Material.AIR) {
                nonEmptySlots++;
                if (item.getAmount() < minStack) {
                    minStack = item.getAmount();
                }
            }
        }
        if (nonEmptySlots == 0 || minStack <= 0 || minStack == Integer.MAX_VALUE) {
            return;
        }

        int perCraft = event.getCurrentItem() != null && event.getCurrentItem().getAmount() > 0
                ? event.getCurrentItem().getAmount()
                : nonEmptySlots;
        int totalProduced = minStack * perCraft;

        // Decrement each used slot by minStack instead of wiping unmatched extra items
        for (int idx = 0; idx < items.length; idx++) {
            ItemStack item = items[idx];
            if (item != null && item.getType() != Material.AIR) {
                int remaining = item.getAmount() - minStack;
                if (remaining <= 0) {
                    items[idx] = null;
                } else {
                    item.setAmount(remaining);
                }
            }
        }
        event.getInventory().setMatrix(items);

        // Give in legal stacks <= maxStackSize (64)
        int maxStack = Math.max(1, artworkItem.getMaxStackSize());
        while (totalProduced > 0) {
            int give = Math.min(totalProduced, maxStack);
            ItemStack stack = artworkItem.clone();
            stack.setAmount(give);
            ItemUtils.giveItem(player, stack);
            totalProduced -= give;
        }
    }

	@Override
    public void unregister() {
        CraftItemEvent.getHandlerList().unregister(this);
        InventoryClickEvent.getHandlerList().unregister(this);
    }
}