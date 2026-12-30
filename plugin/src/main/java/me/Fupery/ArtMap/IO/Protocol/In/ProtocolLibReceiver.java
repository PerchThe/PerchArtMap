package me.Fupery.ArtMap.IO.Protocol.In;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.*;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.WrappedEnumEntityUseAction;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket;
import me.Fupery.ArtMap.Painting.ArtistHandler;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import static me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket.PacketInteract;
import static me.Fupery.ArtMap.IO.Protocol.In.Packet.ArtistPacket.PacketInteract.InteractType;

public class ProtocolLibReceiver extends PacketReceiver {

    private final Map<UUID, Long> lastUseEntity = new ConcurrentHashMap<>();
    private final PacketType leftClickType;
    private final PacketType attack;

    public ProtocolLibReceiver() {
        // ProtocolLib exposes the 26.x packet constants in its Paper build.
        try {
            leftClickType = (PacketType) PacketType.Play.Client.class.getField("PUNCH").get(null);
            attack = (PacketType) PacketType.Play.Client.class.getField("ATTACK").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Install the ProtocolLib Paper build for your Minecraft version", e);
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
        types.add(PacketType.Play.Client.POSITION_LOOK);
        types.add(attack);
        types.add(PacketType.Play.Client.USE_ENTITY);
        types.add(leftClickType);

        options.types(types.toArray(new PacketType[0]));
        ProtocolLibrary.getProtocolManager().addPacketListener(new DefaultPacketAdapter(options));
    }

    private EnumWrappers.EntityUseAction readEntityUseAction(PacketContainer packet) {
        try {
            WrappedEnumEntityUseAction wrapped = packet.getEnumEntityUseActions().readSafely(0);
            if (wrapped != null) {
                return wrapped.getAction();
            }
        } catch (Throwable ignored) {
        }
        try {
            return packet.getEntityUseActions().readSafely(0);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private ArtistPacket getPacketType(PacketContainer packet, Player player) {
        long now = System.currentTimeMillis();
        UUID playerId = player.getUniqueId();

        if (packet.getType() == attack) {
            lastUseEntity.put(playerId, now);
            return new PacketInteract(InteractType.ATTACK);
        }
        if (packet.getType() == PacketType.Play.Client.LOOK || packet.getType() == PacketType.Play.Client.POSITION_LOOK) {
            return new ArtistPacket.PacketLook(packet.getFloat().readSafely(0), packet.getFloat().readSafely(1));

        } else if (packet.getType() == PacketType.Play.Client.USE_ENTITY) {
            // Clients send USE_ENTITY before PUNCH when clicking an entity.
            // Inspect the actual EntityUseAction so ATTACK vs INTERACT is always accurate.
            lastUseEntity.put(playerId, now);
            EnumWrappers.EntityUseAction action = readEntityUseAction(packet);
            if (action == EnumWrappers.EntityUseAction.ATTACK) {
                return new PacketInteract(InteractType.ATTACK);
            }
            return new PacketInteract(InteractType.INTERACT);

        } else if (packet.getType() == leftClickType) {
            // Suppress the trailing PUNCH that follows USE_ENTITY on the same click
            Long lastUse = lastUseEntity.get(playerId);
            if (lastUse != null && (now - lastUse) < 50L) {
                return null;
            }
            return new PacketInteract(InteractType.ATTACK);
        }
        return null;
    }

    @Override
    public void close() {
        lastUseEntity.clear();
        ProtocolLibrary.getProtocolManager().removePacketListeners(ArtMap.instance());
    }

    class DefaultPacketAdapter extends PacketAdapter {
        DefaultPacketAdapter(AdapterParameteters options) {
            super(options);
        }

        @Override
        public void onPacketReceiving(PacketEvent event) {
            ArtMap plugin = ArtMap.instance();
            if (plugin == null || !plugin.isEnabled()) return;
            ArtistHandler handler = plugin.getArtistHandler();
            if (handler == null) return;
            try {
                Player player = event.getPlayer();
                if (!handler.containsPlayer(player)) return;

                ArtistPacket packet = getPacketType(event.getPacket(), player);
                if (packet == null) return;

                if (packet instanceof PacketInteract) {
                    // Cancel vanilla interaction on the easel entities immediately
                    event.setCancelled(true);
                }

                // Dispatch all Bukkit API / inventory / painting calls onto the main server thread
                plugin.getScheduler().SYNC.run(() -> {
                    ArtMap activePlugin = ArtMap.instance();
                    if (activePlugin != null && activePlugin.isEnabled() && player.isOnline() && handler.containsPlayer(player)) {
                        onPacketPlayIn(handler, player, packet);
                    }
                });
            } catch (UnsupportedOperationException e) {
                // ProtocolLib fake player exception bypass
            }
        }
    }

    @Override
    public void injectPlayer(Player player) throws ReflectiveOperationException {}

    @Override
    public void uninjectPlayer(Player player) {
        if (player != null) {
            lastUseEntity.remove(player.getUniqueId());
        }
    }
}