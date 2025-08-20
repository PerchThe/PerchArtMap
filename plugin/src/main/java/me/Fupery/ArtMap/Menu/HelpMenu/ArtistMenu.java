package me.Fupery.ArtMap.Menu.HelpMenu;

import java.sql.SQLException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;

import me.Fupery.ArtMap.Menu.Button.ArtistMenuButton;
import me.Fupery.ArtMap.Menu.Button.CloseButton;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.meta.SkullMeta;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.api.Exception.HeadFetchException;
import me.Fupery.ArtMap.Menu.API.ChildMenu;
import me.Fupery.ArtMap.Menu.API.ListMenu;
import me.Fupery.ArtMap.Menu.API.SoundCompat;
import me.Fupery.ArtMap.Menu.Button.Button;
import me.Fupery.ArtMap.Menu.Handler.CacheableMenu;

public class ArtistMenu extends ListMenu implements ChildMenu {

	private final Player viewer;
	private static boolean haveWarnedUser = false;

	// Pane slots from your config
	private static final int[] WSGP_SLOTS = {5,50,48,3,0,8,45,53};
	private static final int[] GSGP_SLOTS = {9,10,16,17,36,37,43,44,1,2,6,7,46,47,51,52};

	public ArtistMenu(Player viewer) {
		super(ChatColor.BLUE + Lang.MenuTitle.MENU_ARTIST.get(), ArtMap.instance().getMenuHandler().MENU.HELP, 0);
		this.viewer = viewer;
	}

	@Override
	public CacheableMenu getParent(Player viewer) {
		return ArtMap.instance().getMenuHandler().MENU.HELP.get(viewer);
	}

	@Override
	protected Future<List<Button>> getListItems() {
		FutureTask<List<Button>> task = new FutureTask<>(() -> {
			List<UUID> artists;
			try {
				artists = ArtMap.instance().getArtDatabase().listArtists(this.viewer.getUniqueId());
			} catch (SQLException e) {
				ArtMap.instance().getLogger().log(Level.SEVERE, "Database error!", e);
				return new ArrayList<>();
			}
			List<Button> buttons = new LinkedList<>();

			int notCached = artists.size() - ArtMap.instance().getHeadsCache().getCacheSize();
			if (notCached > 1 && !haveWarnedUser) {
				this.viewer.sendMessage(MessageFormat.format(
						"ArtMap: {0} artist(s) currently not cached you might see some incorrect heads until they are all loaded.", notCached));
				haveWarnedUser = true;
			}

			// Load the player's own head first
			ArtworkListButton playerButton = null;
			try {
				playerButton = new ArtworkListButton(viewer.getUniqueId(), true);
			} catch (HeadFetchException e) {
				try {
					playerButton = new ArtworkListButton(viewer.getUniqueId(), false);
				} catch (HeadFetchException ignored) {}
			}

			// Add all other artist heads
			for (UUID artist : artists) {
				try {
					buttons.add(new ArtworkListButton(artist, true));
				} catch (HeadFetchException e) {
					try {
						buttons.add(new ArtworkListButton(artist, false));
					} catch (HeadFetchException ignored) {}
				}
			}

			// Sort alphabetically
			buttons.sort((o1, o2) -> o1.getItemMeta().getDisplayName().toLowerCase()
					.compareTo(o2.getItemMeta().getDisplayName().toLowerCase()));

			buttons.add(0, playerButton); // Add viewer first
			return buttons;
		});
		ArtMap.instance().getScheduler().ASYNC.run(task);
		return task;
	}

	@Override
	public Future<Button[]> getButtons() {
		int maxButtons = 52;
		Button[] buttons = new Button[maxButtons + 2]; // 54 slots

		// Ensure cached buttons are loaded first
		if (cachedButtons == null) {
			try {
				cachedButtons = getListItems().get();
			} catch (Exception e) {
				ArtMap.instance().getLogger().log(Level.SEVERE,"Interrupted creating menu buttons!",e);
				cachedButtons = new ArrayList<>(); // fallback to empty list
			}
		}

		// 1️⃣ Place backward page button (slot 0)
		if (page < 1) {
			if (this.parent.isPresent()) {
				String[] back = { ChatColor.GRAY + "« " + ChatColor.RED + "Previous Page" };
				buttons[0] = new ArtistMenuButton(this.parent.get(), Material.RED_STAINED_GLASS_PANE, back);
			} else {
				buttons[0] = new CloseButton();
			}
		} else {
			buttons[0] = new PageButton(false);
			if (page > 0) buttons[0].setAmount(page);
		}

		// 2️⃣ Place forward page button (slot 8)
		int startIndexNextPage = (page + 1) * maxButtons;
		if (startIndexNextPage < cachedButtons.size()) {
			// There is a next page
			buttons[8] = new PageButton(true);
			buttons[8].setAmount(page + 2);
		} else {
			// No next page → show decorative pane
			buttons[8] = new Button(Material.WHITE_STAINED_GLASS_PANE, " ") {
				@Override
				public void onClick(Player player, ClickType clickType) {}
			};
		}

		// 3️⃣ Place decorative panes, skip 0, 4, 8, 49
		for (int slot : WSGP_SLOTS) {
			if (slot == 0 || slot == 4 || slot == 8 || slot == 49) continue;
			buttons[slot] = new Button(Material.WHITE_STAINED_GLASS_PANE, " ") {
				@Override
				public void onClick(Player player, ClickType clickType) {}
			};
		}
		for (int slot : GSGP_SLOTS) {
			if (slot == 0 || slot == 4 || slot == 8 || slot == 49) continue;
			buttons[slot] = new Button(Material.ORANGE_STAINED_GLASS_PANE, " ") {
				@Override
				public void onClick(Player player, ClickType clickType) {}
			};
		}

		// 4️⃣ Fill remaining empty slots with artist heads
		List<Button> listItems = cachedButtons;
		int start = page * maxButtons;
		int index = 0;

		for (int i = 0; i < buttons.length; i++) {
			if (i == 0 || i == 4 || i == 8 || i == 49) continue;
			if (buttons[i] == null && index + start < listItems.size()) {
				buttons[i] = listItems.get(index + start);
				index++;
			}
		}

		return CompletableFuture.completedFuture(buttons);
	}

	public Player getViewer() {
		return Bukkit.getPlayer(this.viewer.getUniqueId());
	}

	private ArtistMenu getMenu() {
		return this;
	}

	public class ArtworkListButton extends Button {

		final UUID artist;
		String artistName;

		public ArtworkListButton(UUID artist, boolean loadHeads) throws HeadFetchException {
			super(Material.PLAYER_HEAD);
			this.artist = artist;

			SkullMeta meta = (SkullMeta) getItemMeta();
			this.artistName = artist.toString();
			meta.setDisplayName(artist.toString());
			if(loadHeads) {
				meta = (SkullMeta) ArtMap.instance().getHeadsCache().getHead(artist).getItemMeta();
				this.artistName = meta.getDisplayName();
			}
			meta.setLore(Collections.singletonList(HelpMenu.CLICK));
			setItemMeta(meta.clone());
		}

		@Override
		public void onClick(Player player, ClickType clickType) {
			SoundCompat.UI_BUTTON_CLICK.play(player);
			ArtMap.instance().getMenuHandler().openMenu(player,
					new ArtistArtworksMenu(getMenu(), this.artist, this.artistName, player.hasPermission("artmap.admin"), 0));
		}
	}
}
