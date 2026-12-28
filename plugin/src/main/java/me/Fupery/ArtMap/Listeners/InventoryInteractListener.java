package me.Fupery.ArtMap.Listeners;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.Painting.ArtSession;
import me.Fupery.ArtMap.Recipe.ArtItem;
import me.Fupery.ArtMap.Utils.ItemUtils;

class InventoryInteractListener implements RegisteredListener {

    @EventHandler
    public void onPlayerItemHeld(PlayerItemHeldEvent event) {
        checkPreviewing(event.getPlayer(), event);
    }

    private boolean isExternalInventory(InventoryType type) {
        return type != InventoryType.PLAYER
                && type != InventoryType.CRAFTING
                && type != InventoryType.CREATIVE;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        checkPreviewing(player, event);
        checkArtKitPagination(player, event.getCurrentItem(), event);

        ArtSession session = ArtMap.instance().getArtistHandler().getCurrentSession(player);
        boolean inArtKit = session != null && session.isInArtKit();

        // ALWAYS lock armor slots while in ArtKit (never hidden behind an else-if!)
        if (inArtKit && event.getSlotType() == InventoryType.SlotType.ARMOR) {
            event.setCancelled(true);
            return;
        }

        // Prevent ArtKit items & armor smuggling via external inventories (chests, /ec, etc.)
        if (player.getGameMode() != GameMode.CREATIVE && isExternalInventory(event.getView().getTopInventory().getType())) {
            if (isKitDrop(player, event.getCurrentItem()) || isKitDrop(player, event.getCursor())) {
                event.setCancelled(true);
                return;
            }
            if (inArtKit) {
                if (event.getClick() == ClickType.NUMBER_KEY) {
                    int hotbarSlot = event.getHotbarButton();
                    ItemStack hotbarItem = (hotbarSlot >= 0 && hotbarSlot < 9) ? player.getInventory().getItem(hotbarSlot) : null;
                    if (isKitDrop(player, hotbarItem) || event.getClickedInventory() != player.getInventory()) {
                        event.setCancelled(true);
                        return;
                    }
                }
                if (event.getClick() == ClickType.SWAP_OFFHAND) {
                    if (isKitDrop(player, player.getInventory().getItemInOffHand())
                            || event.getClickedInventory() != player.getInventory()) {
                        event.setCancelled(true);
                        return;
                    }
                }
                if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR
                        || event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ArtSession session = ArtMap.instance().getArtistHandler().getCurrentSession(player);
        boolean inArtKit = session != null && session.isInArtKit();

        if (player.getGameMode() != GameMode.CREATIVE && isExternalInventory(event.getView().getTopInventory().getType())) {
            if (inArtKit || isKitDrop(player, event.getOldCursor())) {
                int topSize = event.getView().getTopInventory().getSize();
                for (int rawSlot : event.getRawSlots()) {
                    if (rawSlot < topSize) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        //end preview if they were dropping items in preview
        if (ArtMap.instance().getPreviewManager().endPreview(event.getPlayer())) {
            event.setCancelled(true);
        }

        //no throwing artkit items
		if (ArtMap.instance().getArtistHandler().getCurrentSession(event.getPlayer()) != null) {
			if (ArtMap.instance().getArtistHandler().getCurrentSession(event.getPlayer()).isInArtKit()) {
                event.setCancelled(true);
			}
		}

        //no throwing artkit items really I mean it
        if (isKitDrop(event.getPlayer(), event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerPickup(EntityPickupItemEvent e) {
        if(e.getEntity() instanceof Player) {
            Player player = (Player) e.getEntity();
            if (ArtMap.instance().getArtistHandler().getCurrentSession(player) != null) {
                if (ArtMap.instance().getArtistHandler().getCurrentSession(player).isInArtKit()) {
                    e.setCancelled(true);
                }
            }
        }
    }

    private void checkPreviewing(Player player, Cancellable event) {
        if (ArtMap.instance().getPreviewManager().endPreview(player)) {
            event.setCancelled(true);
        }
    }

	private void checkArtKitPagination(Player player, ItemStack itemStack, Cancellable event) {
		if (ArtMap.instance().getArtistHandler().containsPlayer(player)) {
			if (ItemUtils.hasKey(itemStack, "Artkit:Next")) {
				event.setCancelled(true);
				ArtMap.instance().getArtistHandler().getCurrentSession(player).nextKitPage(player);
			}
			if (ItemUtils.hasKey(itemStack, "Artkit:Back")) {
				event.setCancelled(true);
				ArtMap.instance().getArtistHandler().getCurrentSession(player).prevKitPage(player);
			}
		}
	}

    private boolean isKitDrop(Player player, ItemStack itemStack) {
        if (itemStack != null && ArtMap.instance().getArtistHandler().containsPlayer(player)) {
			if (ItemUtils.hasKey(itemStack, ArtItem.KIT_KEY) || ItemUtils.hasKey(itemStack, "Artkit:Next")
					|| ItemUtils.hasKey(itemStack, "Artkit:Back")) {
				return true;
			}
        }
        return false;
    }

    @Override
    public void unregister() {
        PlayerItemHeldEvent.getHandlerList().unregister(this);
        InventoryClickEvent.getHandlerList().unregister(this);
        InventoryDragEvent.getHandlerList().unregister(this);
        PlayerDropItemEvent.getHandlerList().unregister(this);
        EntityPickupItemEvent.getHandlerList().unregister(this);
    }
}
