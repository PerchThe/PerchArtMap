package me.Fupery.ArtMap.Menu.HelpMenu;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.Menu.API.ChildMenu;
import me.Fupery.ArtMap.Menu.API.ListMenu;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Event.MenuCloseReason;
import me.Fupery.ArtMap.Menu.Handler.CacheableMenu;
import me.Fupery.ArtMap.Recipe.ArtItem;

import static me.Fupery.ArtMap.Menu.HelpMenu.ArtistArtworksMenu.formatTitle;

public class DeleteConfirmationMenu extends ListMenu implements ChildMenu {
	private final ArtistArtworksMenu parent;
	private final boolean adminViewing;
	private final MapArt artwork;

	public DeleteConfirmationMenu(ArtistArtworksMenu parent, MapArt artwork, boolean adminViewing) {
		super(formatTitle("ArtMap"), 45, 0);
		this.parent = parent;
		this.adminViewing = adminViewing;
		this.artwork = artwork;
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
	protected Future<List<Button>> getListItems() {
		List<Button> buttons = new ArrayList<>();
		buttons.add(new AcceptButton(this.parent, this.artwork, adminViewing));
		return CompletableFuture.completedFuture(buttons);
	}

	@Override
	public Future<Button[]> getButtons() {
		Button[] buttons = new Button[45];

		// Slot 0: Back button
		buttons[0] = new Button(Material.RED_STAINED_GLASS_PANE, ChatColor.DARK_GRAY.toString() + ("« ") + ChatColor.RED.toString() + ("Previous Page")) {
			@Override
			public void onClick(Player player, ClickType clickType) {
				ArtMap.instance().getMenuHandler().openMenu(player, parent);
			}
		};

		// Place Accept button in the center (slot 22)
		try {
			List<Button> listItems = getListItems().get();
			if (!listItems.isEmpty()) {
				buttons[22] = listItems.get(0);
			}
		} catch (Exception e) {
			ArtMap.instance().getLogger().log(Level.SEVERE, "Error creating delete confirmation button!", e);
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

	private static class AcceptButton extends Button {
		private final MapArt artwork;
		private final ArtistArtworksMenu artworkMenu;

		private AcceptButton(ArtistArtworksMenu menu, MapArt artwork, boolean adminButton) {
			super(Material.REDSTONE);
			ItemMeta meta = new ItemStack(Material.REDSTONE).getItemMeta();
			meta.setDisplayName(HelpMenu.ACCEPT_NAME);
			List<String> lore = new ArrayList<>();
			lore.add(HelpMenu.ACCEPT_TEXT);
			meta.setLore(lore);
			setItemMeta(meta);
			this.artwork = artwork;
			this.artworkMenu = menu;
		}



		@Override
		public void onClick(Player player, ClickType clickType) {
			if (clickType == ClickType.LEFT) {
				ArtMap.instance().getMenuHandler().closeMenu(player, MenuCloseReason.DONE);

				ArtMap.instance().getScheduler().SYNC.run(() -> {
					if (this.artwork.getArtist().equals(player.getUniqueId()) || player.hasPermission("artmap.admin")) {
						try {
							ArtMap.instance().getArtDatabase().deleteArtwork(this.artwork);
							player.sendMessage(String.format(Lang.DELETED.get(), this.artwork.getTitle()));
						} catch (SQLException | NoSuchFieldException | IllegalAccessException e) {
							ArtMap.instance().getLogger().log(Level.SEVERE, "Error deleting artwork!!", e);
							player.sendMessage("Error deleting Artwork check logs.");
							return;
						}
					} else {
						player.sendMessage(Lang.NO_PERM.get());
						return;
					}
					ArtMap.instance().getMenuHandler().openMenu(player, this.artworkMenu);
				});
			}
		}
	}
}

