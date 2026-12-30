package me.Fupery.ArtMap.Easel;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.IO.Database.Map;
import me.Fupery.ArtMap.Recipe.ArtItem;
import me.Fupery.ArtMap.Recipe.ArtMaterial;
import me.Fupery.ArtMap.Utils.ItemUtils;
import me.Fupery.ArtMap.api.Easel.ClickType;
import me.Fupery.ArtMap.api.Exception.ArtMapException;
import net.md_5.bungee.api.ChatColor;

public final class EaselEvent {
	private static final Set<Location> pendingMounts = ConcurrentHashMap.newKeySet();

	private final Easel easel;
	private final ClickType click;
	private final Player player;

	public EaselEvent(Easel easel, ClickType click, Player player) {
		this.easel = easel;
		this.click = click;
		this.player = player;
	}

	public void callEvent() {
		if (!player.hasPermission("artmap.artist")) {
			Lang.NO_PERM.send(player);
			return;
		}
		if (ArtMap.instance().getArtistHandler().isInOtherEditor(player)) {
			player.sendMessage(ChatColor.RED + "Exit your current editor mode before using an easel!");
			return;
		}
		if (easel.isBeingUsed()) {
			Lang.ActionBar.ELSE_USING.send(player);
			easel.playEffect(EaselEffect.USE_DENIED);
			return;
		}
		if (ArtMap.instance().getPreviewManager().endPreview(player))
			return;

		Location easelKey = easel.getLocation().getBlock().getLocation();
		if (pendingMounts.contains(easelKey)) {
			return;
		}

		switch (click) {
			case LEFT_CLICK:
				Lang.ActionBar.EASEL_HELP.send(player);
				return;
			case RIGHT_CLICK:
				if (easel.getItem().getType() == Material.FILLED_MAP) {
					// If the easel has a canvas, player rides the easel
					try {
						Optional<Integer> mapId = ItemUtils.getMapID(easel.getItem());
						if(mapId.isPresent()) {
							ArtMap.instance().getArtistHandler().addPlayer(player, easel,
								new Map(mapId.get()),
								EaselPart.getYawOffset(easel.getFacing()));
						} else {
							ArtMap.instance().getLogger().warning("Broken map on easel for player " + player.getName());
							Lang.ERROR_ON_EASEL.send(player);
						}
					} catch (Exception e) {
						Lang.ERROR_ON_EASEL.send(player);
                        ArtMap.instance().getLogger().log(Level.SEVERE, "Failure having player mount the Easel!", e);
					}
					return;
				} else if (easel.getItem().getType() != Material.AIR) {
					// remove items that were added while instance is unloaded etc.
					try {
						easel.removeItem();
					} catch (SQLException | ArtMapException e) {
						ArtMap.instance().getLogger().log(Level.SEVERE, "Unexpected item on Easel!", e);
					}
					return;
				}
				ItemStack itemInHand = player.getInventory().getItemInMainHand();
				ArtMaterial material = ArtMaterial.getCraftItemType(itemInHand);

				if (material != null && material.canvasWidth() > 0) {
                    try {
                        var db = ArtMap.instance().getArtDatabase();
                        Map map = db.createMap();
                        if (map == null) throw new java.io.IOException("No canvas world");
                        db.initializeDraft(map, map.readData(), material.canvasWidth());
                        map.update(player);
                        mountCanvas(player.getInventory().getHeldItemSlot(), itemInHand, new Canvas(map, player.getName()));
                    } catch (Exception e) {
                        Lang.ERROR_ON_EASEL.send(player);
                        ArtMap.instance().getLogger().log(Level.SEVERE, "Error creating canvas", e);
                    }
                } else if (ArtItem.isArtwork(itemInHand)) {
				// Atomic in-flight guard prevents rapid double-click async DB race artwork dupe
				if (!pendingMounts.add(easelKey)) {
					return;
				}
				final int heldSlot = player.getInventory().getHeldItemSlot();
				final ItemStack expectedItem = itemInHand.clone();

				// Edit an artwork on the easel
				ArtMap.instance().getScheduler().ASYNC.run(() -> {
					Optional<MapArt> art;
					int id;
					boolean unsaved;
					try {
						id = ItemUtils.getMapID(expectedItem).orElseThrow(()-> new ArtMapException("Artwork does not have a mapview!"));
						art = ArtMap.instance().getArtDatabase().getArtwork(id);
						unsaved = ArtMap.instance().getArtDatabase().containsUnsavedArtwork(id);
					} catch(Exception e) {
						pendingMounts.remove(easelKey);
						ArtMap.instance().getScheduler().SYNC.run(() -> {
							if (player.isOnline()) player.sendMessage("Error placing art on the Easel!");
						});
						ArtMap.instance().getLogger().log(Level.SEVERE, "Error placing art on easel for edit!",e );
						return;
					}
					ArtMap.instance().getScheduler().SYNC.run(() -> {
						try {
							if (!player.isOnline() || easel.isBeingUsed() || easel.getFacing() == null
									|| !ArtMap.instance().getEasels().containsKey(easel.getLocation())
									|| easel.getItem().getType() != Material.AIR) {
								return;
							}
							ItemStack currentInSlot = player.getInventory().getItem(heldSlot);
							if (currentInSlot == null || currentInSlot.getAmount() < 1 || !currentInSlot.isSimilar(expectedItem)) {
								return;
							}
							if (art.isPresent()) {
								if (!player.getUniqueId().equals(art.get().getArtistPlayer().getUniqueId()) && !player.hasPermission("artmap.admin")) {
									Lang.ActionBar.NO_EDIT_PERM.send(player);
									easel.playEffect(EaselEffect.USE_DENIED);
									return;
								}
								try {
									Canvas canvas = new Canvas.CanvasCopy(art.get().getMap().cloneMap(), art.get());
									mountCanvas(heldSlot, currentInSlot, canvas);
								} catch (Exception e) {
									player.sendMessage("Error placing art on the Easel!");
									ArtMap.instance().getLogger().log(Level.SEVERE, "Error placing art on easel for edit!",e );
								}
							} else if ( unsaved ) {
								Canvas canvas = new Canvas(id, player.getName());
								mountCanvas(heldSlot, currentInSlot, canvas);
							} else {
								Lang.ActionBar.NEED_CANVAS.send(player);
								easel.playEffect(EaselEffect.USE_DENIED);
							}
						} finally {
							pendingMounts.remove(easelKey);
						}
					});
				});
			} else {
				Lang.ActionBar.NEED_CANVAS.send(player);
				easel.playEffect(EaselEffect.USE_DENIED);
			}
			return;

		case SHIFT_RIGHT_CLICK:
			/*
			if (easel.hasItem()) {
				this.player.sendMessage(Lang.SAVE_ARTWORK.get());
				this.player.sendMessage(Lang.SAVE_ARTWORK_2.get());
				return;
			}*/
			easel.breakEasel();
		}
	}

	private void mountCanvas(int heldSlot, ItemStack itemInHand, Canvas canvas) {
		if (!easel.mountCanvas(canvas)) {
			return;
		}
		if (itemInHand.getAmount() > 1) {
			itemInHand.setAmount(itemInHand.getAmount() - 1);
			player.getInventory().setItem(heldSlot, itemInHand);
		} else {
			player.getInventory().setItem(heldSlot, null);
		}
	}
}
