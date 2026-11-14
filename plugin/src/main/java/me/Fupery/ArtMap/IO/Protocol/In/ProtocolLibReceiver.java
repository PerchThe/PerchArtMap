package me.Fupery.ArtMap.IO.Protocol.In;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.*;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket;
import me.Fupery.ArtMap.Painting.ArtistHandler;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import static me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket.PacketInteract;
import static me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket.PacketInteract.InteractType;

public class ProtocolLibReceiver extends PacketReceiver {

    private final Map<UUID, Long> lastLeftClick = new ConcurrentHashMap<>();
    private PacketType leftClickType;

    public ProtocolLibReceiver() {
        // Dynamically resolve PUNCH (1.20.3+) or ARM_ANIMATION (Older versions)
        try {
            leftClickType = (PacketType) PacketType.Play.Client.class.getField("PUNCH").get(null);
        } catch (Exception e) {
            leftClickType = PacketType.Play.Client.ARM_ANIMATION;
        }
        registerListeners(ArtMap.instance());
    }

    private void registerListeners(JavaPlugin plugin) {
        PacketAdapter.AdapterParameteters options = new PacketAdapter.AdapterParameteters();
        options.plugin(plugin);
        options.optionAsync();
        options.connectionSide(ConnectionSide.CLIENT_SIDE);
        options.listenerPriority(ListenerPriority.HIGH);

        List<PacketType> types = new ArrayList<>();
        types.add(PacketType.Play.Client.LOOK);
        types.add(PacketType.Play.Client.USE_ENTITY);
        if (leftClickType != null) {
            types.add(leftClickType);
        }

        options.types(types.toArray(new PacketType[0]));
        ProtocolLibrary.getProtocolManager().addPacketListener(new DefaultPacketAdapter(options));
    }

    private ArtistPacket getPacketType(PacketContainer packet, Player player) {
        if (packet.getType() == PacketType.Play.Client.LOOK) {
            return new ArtistPacket.PacketLook(packet.getFloat().readSafely(0), packet.getFloat().readSafely(1));

        } else if (packet.getType() == leftClickType) {
            // ARM_ANIMATION / PUNCH is sent when a player Left-Clicks.
            lastLeftClick.put(player.getUniqueId(), System.currentTimeMillis());
            return new PacketInteract(InteractType.ATTACK);

        } else if (packet.getType() == PacketType.Play.Client.USE_ENTITY) {
            // Ignore the fake USE_ENTITY packet that trails a left-click
            Long lastClick = lastLeftClick.get(player.getUniqueId());
            if (lastClick != null && (System.currentTimeMillis() - lastClick) < 50) {
                return null;
            }
            return new PacketInteract(InteractType.INTERACT);
        }
        return null;
    }

    @Override
    public void close() {
        ProtocolLibrary.getProtocolManager().removePacketListeners(ArtMap.instance());
    }

    class DefaultPacketAdapter extends PacketAdapter {
        DefaultPacketAdapter(AdapterParameteters options) {
            super(options);
        }

        @Override
        public void onPacketReceiving(PacketEvent event) {
            ArtistHandler handler = ArtMap.instance().getArtistHandler();
            try {
                if (!handler.containsPlayer(event.getPlayer())) return;

                ArtistPacket packet = getPacketType(event.getPacket(), event.getPlayer());
                if (packet == null) return;

                if (!onPacketPlayIn(handler, event.getPlayer(), packet)) {
                    event.setCancelled(true);
                }
            } catch (UnsupportedOperationException e) {
                // ProtocolLib fake player exception bypass
            }
        }
    }

    @Override
    public void injectPlayer(Player player) throws ReflectiveOperationException {}

    @Override
    public void uninjectPlayer(Player player) {}
}