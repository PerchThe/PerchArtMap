package me.Fupery.ArtMap.Menu.HelpMenu;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.Menu.API.ChildMenu;
import me.Fupery.ArtMap.Menu.API.ListMenu;
import me.Fupery.ArtMap.Menu.API.SoundCompat;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Button.CloseButton;
import me.Fupery.ArtMap.Menu.Button.ArtistMenuButton;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.Menu.Handler.CacheableMenu;
import me.Fupery.ArtMap.Preview.ArtPreview;
import me.Fupery.ArtMap.Recipe.ArtItem;
import me.Fupery.ArtMap.Utils.ItemUtils;
import me.Fupery.ArtMap.IO.TitleFilter;
import me.Fupery.ArtMap.Utils.TitlePromptDialog;

import static me.Fupery.ArtMap.Menu.HelpMenu.ArtistArtworksMenu.formatTitle;

public class ArtPieceMenu extends ListMenu implements ChildMenu {
	private final ArtistArtworksMenu parent;
	private final Player viewer;
	private final MapArt artwork;

	public ArtPieceMenu(ArtistArtworksMenu parent, MapArt artwork, Player viewer) {
		super(formatTitle("ArtMap"), 45, 0);
		this.parent = parent;
		this.artwork = artwork;
		this.viewer = viewer;
	}

	private static String formatTitle(String title) {
		return ChatColor.DARK_GRAY + "              • " + ChatColor.YELLOW + title + ChatColor.DARK_GRAY + " •";
	}

	public static boolean isPreviewItem(ItemStack item) {
		return item != null && item.getType() == Material.FILLED_MAP && item.hasItemMeta()
				&& item.getItemMeta().hasLore() && item.getItemMeta().getLore().get(0).equals(ArtItem.PREVIEW_KEY);
	}

	@Override
	public CacheableMenu getParent(Player viewer) {
		return parent;
	}

	@Override
	public void onMenuCloseEvent(Player viewer, MenuCloseReason reason) {
		if (reason == MenuCloseReason.SPECIAL) return;
		ItemStack offHand = viewer.getInventory().getItemInOffHand();
		if (isPreviewItem(offHand)) {
			viewer.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
		}
	}

	@Override
	protected Future<List<Button>> getListItems() {
		FutureTask<List<Button>> task = new FutureTask<>(() -> {
			List<Button> buttons = new ArrayList<>();
			buttons.add(new PreviewButton(this, this.artwork, viewer));
			if (this.viewer.hasPermission("artmap.admin") || this.artwork.getArtist().equals(this.viewer.getUniqueId())) {
				buttons.add(new DeleteButton(this.parent, this.artwork));
				buttons.add(new RenameButton(this.parent, this.artwork));
			}
			return buttons;
		});
		ArtMap.instance().getScheduler().SYNC.run(task);
		return task;
	}

	@Override
	public Future<Button[]> getButtons() {
		Button[] buttons = new Button[45];

		// Slot 0: Back or Close button
		if (this.parent != null) {
			buttons[0] = new Button(Material.RED_STAINED_GLASS_PANE, ChatColor.DARK_GRAY.toString() + ("« ") + ChatColor.RED.toString() + ("Previous Page")) {
				@Override
				public void onClick(Player player, ClickType clickType) {
					SoundCompat.UI_BUTTON_CLICK.play(player);
					ArtMap.instance().getMenuHandler().openMenu(player, parent);
				}
			};
		} else {
			buttons[0] = new Button(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "Close") {
				@Override
				public void onClick(Player player, ClickType clickType) {
					SoundCompat.UI_BUTTON_CLICK.play(player);
					ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.DONE);
				}
			};
		}

		// Place artwork buttons at slots 30, 31, 32
		try {
			List<Button> listItems = getListItems().get();
			if (listItems.size() > 0) buttons[21] = listItems.get(0);
			if (listItems.size() > 1) buttons[22] = listItems.get(1);
			if (listItems.size() > 2) buttons[23] = listItems.get(2);
		} catch (Exception e) {
			ArtMap.instance().getLogger().log(Level.SEVERE, "Error creating menu buttons!", e);
		}

		// White stained glass slots
		int[] whiteSlots = {5, 4, 41, 39, 40, 3, 36, 8, 36, 44};
		for (int slot : whiteSlots) {
			buttons[slot] = new DecorativeButton(Material.WHITE_STAINED_GLASS_PANE);
		}

		// Orange stained glass slots
		int[] orangeSlots = {9, 10, 16, 17, 27, 28, 34, 35, 43, 1, 2, 6, 7, 37, 38, 42, 43};
		for (int slot : orangeSlots) {
			buttons[slot] = new DecorativeButton(Material.ORANGE_STAINED_GLASS_PANE);
		}

		return CompletableFuture.completedFuture(buttons);
	}



	private static class DecorativeButton extends Button {
		private DecorativeButton(Material mat) {
			super(mat, " ");
		}
		@Override
		public void onClick(Player player, ClickType clickType) {
			// No action
		}
	}

	// ================= BUTTONS =================

	private static class PreviewButton extends Button {
		private final MapArt artwork;
		private final ArtPieceMenu artworkMenu;

		private PreviewButton(ArtPieceMenu menu, MapArt artwork, Player player) {
			super(Material.FILLED_MAP);
			MapMeta meta = (MapMeta) artwork.getMapItem().getItemMeta();
			meta.setMapView(ArtMap.getMap(artwork.getMapId()));
			List<String> lore = meta.getLore();
			lore.add(HelpMenu.CLICK);
			if (player.hasPermission("artmap.admin")) {
				lore.add(ChatColor.GOLD + Lang.ADMIN_RECIPE.get());
			} else if (artwork.getArtistPlayer().equals(player)) {
				lore.add(ChatColor.GOLD + Lang.RECIPE_PLAYER_MAP_COPY.get());
			}
			meta.setLore(lore);
			setItemMeta(meta);
			this.artwork = artwork;
			this.artworkMenu = menu;
		}

		@Override
		public void onClick(Player player, ClickType clickType) {
			if (clickType == ClickType.LEFT) {
				ItemStack offHand = player.getInventory().getItemInOffHand();
				if (offHand.getType() == Material.AIR || isPreviewItem(offHand)) {
					ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.SPECIAL);
					ArtMap.instance().getPreviewManager().startPreview(player, new ArtPreview(artwork));
					ArtMap.instance().getMenuHandler().openMenu(player, this.artworkMenu);
				} else {
					Lang.EMPTY_HAND_PREVIEW.send(player);
				}
			} else if (clickType == ClickType.RIGHT) {
				if (player.hasPermission("artmap.admin")) {
					SoundCompat.BLOCK_CLOTH_FALL.play(player);
					ArtMap.instance().getScheduler().SYNC.run(() -> ItemUtils.giveItem(player, artwork.getMapItem()));
				} else if (artwork.getArtistPlayer().equals(player)) {
					if (player.getInventory().contains(Material.MAP)) {
						ItemStack map = player.getInventory().all(Material.MAP).values().iterator().next();
						map.setAmount(map.getAmount() - 1);
						ArtMap.instance().getScheduler().SYNC.run(() -> ItemUtils.giveItem(player, artwork.getMapItem()));
					} else {
						player.sendMessage(Lang.RECIPE_PLAYER_MAP_COPY_MISSING.get());
					}
				} else {
					Lang.NO_PERM.send(player);
				}
			}
		}
	}

	private static class DeleteButton extends Button {
		private final MapArt artwork;
		private final ArtistArtworksMenu parent;

		private DeleteButton(ArtistArtworksMenu parent, MapArt artwork) {
			super(Material.REDSTONE);
			ItemMeta meta = new ItemStack(Material.REDSTONE).getItemMeta();
			meta.setDisplayName(HelpMenu.DELETE_NAME);
			meta.setLore(Collections.singletonList(HelpMenu.DELETE_TEXT));
			setItemMeta(meta);
			this.artwork = artwork;
			this.parent = parent;
		}

		@Override
		public void onClick(Player player, ClickType clickType) {
			if (clickType == ClickType.LEFT) {
				ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.DONE);
				ArtMap.instance().getScheduler().SYNC.run(() ->
						ArtMap.instance().getMenuHandler().openMenu(player,
								new DeleteConfirmationMenu(this.parent, this.artwork, false))
				);
			}
		}
	}

	private static class RenameButton extends Button {
		private final MapArt artwork;
		private final ArtistArtworksMenu artworkMenu;

		private RenameButton(ArtistArtworksMenu menu, MapArt artwork) {
			super(Material.WRITABLE_BOOK);
			ItemMeta meta = new ItemStack(Material.WRITABLE_BOOK).getItemMeta();
			meta.setDisplayName(HelpMenu.RENAME_NAME);
			meta.setLore(Collections.singletonList(HelpMenu.RENAME_TEXT));
			setItemMeta(meta);
			this.artwork = artwork;
			this.artworkMenu = menu;
		}

		@Override
		public void onClick(Player player, ClickType clickType) {
			if (clickType == ClickType.LEFT) {
				ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.DONE);

				if (this.artwork.getArtist().equals(player.getUniqueId()) || player.hasPermission("artmap.admin")) {
					TitlePromptDialog.open(
							player,
							"Rename Artwork",
							"Enter a new title for this artwork.",
							this.artwork.getTitle(),
							"Rename Artwork",
							newTitle -> {
								if (!player.isOnline()) return;
								TitleFilter filter = new TitleFilter(Lang.Filter.ILLEGAL_EXPRESSIONS.get());
								if (newTitle == null || newTitle.isEmpty() || !filter.check(newTitle)) {
									player.sendMessage(Lang.BAD_TITLE.get());
									return;
								}
								try {
									ArtMap.instance().getArtDatabase().renameArtwork(this.artwork, newTitle);
									player.sendMessage(String.format(Lang.RENAMED.get(), this.artwork.getTitle()));
									ArtMap.instance().getMenuHandler().openMenu(player, this.artworkMenu.getParent(player));
								} catch (SQLException | NoSuchFieldException | IllegalAccessException e) {
									ArtMap.instance().getLogger().log(Level.SEVERE, "Rename Artwork Failure!", e);
									player.sendMessage("Error Renaming Artwork check logs.");
								}
							}
					);
				} else {
					player.sendMessage(Lang.NO_PERM.get());
				}
			}
		}
	}
}