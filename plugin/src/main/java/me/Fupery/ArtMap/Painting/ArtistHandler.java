package me.Fupery.ArtMap.Painting;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import me.Fupery.ArtMap.api.Exception.ArtMapException;
import me.Fupery.ArtMap.api.Exception.DuplicateArtworkException;
import me.Fupery.ArtMap.api.Exception.PermissionException;
import me.Fupery.ArtMap.Easel.Canvas;
import me.Fupery.ArtMap.Easel.Easel;
import me.Fupery.ArtMap.Easel.EaselEffect;
import me.Fupery.ArtMap.IO.MapArt;
import me.Fupery.ArtMap.IO.TitleFilter;
import me.Fupery.ArtMap.IO.Database.Map;
import me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket;
import me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket.PacketInteract.InteractType;
import me.Fupery.ArtMap.IO.Protocol.In.Packet.PacketType;
import me.Fupery.ArtMap.Painting.Brush.BrushAction;
import me.Fupery.ArtMap.Recipe.ArtMaterial;
import me.Fupery.ArtMap.Utils.ItemUtils;
import me.Fupery.ArtMap.Utils.TitlePromptDialog;
import me.Fupery.ArtMap.api.Painting.IArtistHandler;

public class ArtistHandler implements IArtistHandler {

	public static final NamespacedKey EDITOR_ACTIVE_KEY = new NamespacedKey("evergreen", "editor_active");
	public static final String EDITOR_TAG = "artmap";

	private final ConcurrentHashMap<UUID, ArtSession> artists;

	public ArtistHandler() {
		artists = new ConcurrentHashMap<>();
	}

	public boolean isInOtherEditor(Player player) {
		if (player == null) return false;
		String activeTag = player.getPersistentDataContainer().get(EDITOR_ACTIVE_KEY, PersistentDataType.STRING);
		if (activeTag != null && !EDITOR_TAG.equals(activeTag)) {
			return true;
		}
		return !containsPlayer(player) && player.hasMetadata("evergreen_editor_active");
	}

	public void clearStaleEditorLock(Player player) {
		if (player == null || containsPlayer(player)) return;
		PersistentDataContainer pdc = player.getPersistentDataContainer();
		if (EDITOR_TAG.equals(pdc.get(EDITOR_ACTIVE_KEY, PersistentDataType.STRING))) {
			pdc.remove(EDITOR_ACTIVE_KEY);
		}
		player.removeMetadata("evergreen_editor_active", ArtMap.instance());
	}

	public boolean handlePacket(Player sender, ArtistPacket packet) {
		if (packet == null || sender == null) {
			return true;
		}
		if (artists.containsKey(sender.getUniqueId())) {
			ArtSession session = artists.get(sender.getUniqueId());
			PacketType type = packet.getType();

			if (type == PacketType.LOOK) {
				ArtistPacket.PacketLook packetLook = (ArtistPacket.PacketLook) packet;
				session.updatePosition(packetLook.getYaw(), packetLook.getPitch());
				return true;
				// Handle Save brush
			} else if (type == PacketType.INTERACT && ArtMaterial
					.getCraftItemType(sender.getInventory().getItemInMainHand()) == ArtMaterial.PAINT_BRUSH) {
				return this.handlePaintBrush(sender, session);
			} else if (type == PacketType.INTERACT) {
				InteractType click = ((ArtistPacket.PacketInteract) packet).getInteraction();
				session.paint(sender.getInventory().getItemInMainHand(),
						(click == InteractType.ATTACK) ? BrushAction.LEFT_CLICK : BrushAction.RIGHT_CLICK);
				session.sendMap(sender);
				return false;
			}
		} else {
			try {
				removePlayer(sender);
			} catch (SQLException | IOException e) {
				ArtMap.instance().getLogger().log(Level.SEVERE, "Error exiting art session!", e);
			}
		}
		return true;
	}

	private boolean handlePaintBrush(Player sender, ArtSession session) {
		// check if the paintbrush has been disabled
		if (ArtMap.instance().getConfiguration().DISABLE_PAINTBRUSH) {
			Lang.PAINTBRUSH_DISABLED.send(sender);
			return false;
		}

		// handle click with paint brush in main hand causes save
		if (sender.isInsideVehicle() && ArtMap.instance().getArtistHandler().containsPlayer(sender)) {
			ArtMap.instance().getScheduler().SYNC.run(() -> {
				TitlePromptDialog.open(
						sender,
						"Save Artwork",
						"Enter a title for your painting and click Save.",
						"",
						"Save Artwork",
						title -> {
							if (!sender.isOnline() || getCurrentSession(sender) != session || !session.isActive()) {
								return;
							}
							TitleFilter filter = new TitleFilter(Lang.Filter.ILLEGAL_EXPRESSIONS.get());
							if (title == null || title.isEmpty() || !filter.check(title)) {
								sender.sendMessage(Lang.BAD_TITLE.get());
								return;
							}
							Easel easel = session.getEasel();
							try {
								session.persistMap(false);
								Canvas canvas = Canvas.getCanvas(easel.getItem()).orElseThrow(() -> new ArtMapException("Failed to retrieve canvas!"));
								MapArt art1 = ArtMap.instance().getArtDatabase().saveArtwork(canvas, title, sender);
								ArtMap.instance().getArtistHandler().removePlayer(sender);
								easel.setItem(new ItemStack(Material.AIR));
								ItemUtils.giveItem(sender, art1.getMapItem());
								sender.sendMessage(String.format(Lang.PREFIX + Lang.SAVE_SUCCESS.get(), title));
								easel.playEffect(EaselEffect.SAVE_ARTWORK);
							} catch (DuplicateArtworkException | PermissionException e) {
								sender.sendMessage(e.getMessage());
							} catch (SQLException | IOException | NoSuchFieldException | IllegalAccessException | ArtMapException sqe) {
								sender.sendMessage(String.format(Lang.PREFIX + Lang.SAVE_FAILURE.get(), title));
								ArtMap.instance().getLogger().log(Level.SEVERE, "Error saving artwork!", sqe);
							}
						}
				);
			});
			return true;
		}
		return false;
	}

	public void addPlayer(final Player player, Easel easel, Map map, int yawOffset)
			throws ReflectiveOperationException, SQLException, IOException {
		if (isInOtherEditor(player)) {
			player.sendMessage(ChatColor.RED + "Exit your current editor mode before using an easel!");
			return;
		}
		var db = ArtMap.instance().getArtDatabase();
        if (db.getArtwork(map.getMapId()).isPresent())
            throw new IOException("Cannot edit a published map in place");
        var image = db.getArtworkCompressedMap(map.getMapId())
                .orElseThrow(() -> new IOException("Missing draft " + map.getMapId())).verifiedImage();
        ArtSession session = new ArtSession(player, easel, map, yawOffset, image.width());
		if (session.start(player)) {
			ArtMap.instance().getProtocolManager().getPacketReceiver().injectPlayer(player);
			artists.put(player.getUniqueId(), session);
			session.setActive(true);
		}
	}

	public Easel getEasel(Player player) {
		if (artists.containsKey(player.getUniqueId())) {
			return artists.get(player.getUniqueId()).getEasel();
		}
		return null;
	}

	public boolean containsPlayer(Player player) {
		if(player==null) {
			return false;
		}
		return (artists.containsKey(player.getUniqueId()));
	}

	public boolean containsPlayer(UUID player) {
		if(player==null) {
			return false;
		}
		return artists.containsKey(player);
	}

	public void removePlayer(final Player player) throws SQLException, IOException {
		if (!containsPlayer(player))
			return;// just for safety :)
		ArtSession session = artists.get(player.getUniqueId());
		if (!session.isActive())
			return;
		artists.remove(player.getUniqueId());
		session.end(player);
		ArtMap.instance().getProtocolManager().getPacketReceiver().uninjectPlayer(player);
	}

	public ArtSession getCurrentSession(Player player) {
		return artists.get(player.getUniqueId());
	}

	public ArtSession getCurrentSession(UUID player) {
		return artists.get(player);
	}

	private void clearPlayers() {
		for (UUID uuid : new java.util.ArrayList<>(artists.keySet())) {
			try {
				Player player = Bukkit.getPlayer(uuid);
				if (player != null) {
					removePlayer(player);
				} else {
					ArtSession session = artists.remove(uuid);
					if (session != null && session.isActive()) {
						session.end(null);
					}
				}
			} catch (SQLException | IOException e) {
				ArtMap.instance().getLogger().log(Level.SEVERE,"Error clearing players art session!",e);
			}
		}
		for (Player online : Bukkit.getOnlinePlayers()) {
			clearStaleEditorLock(online);
		}
	}

	public Set<UUID> getArtists() {
		return artists.keySet();
	}

	public void stop() {
		clearPlayers();
		ArtMap.instance().getProtocolManager().getPacketReceiver().close();
	}
}