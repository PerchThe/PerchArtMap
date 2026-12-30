package me.Fupery.ArtMap.Compatibility;

import me.Fupery.ArtMap.Compatibility.impl.EssentialsCompat;
import me.Fupery.ArtMap.api.IArtMap;
import net.ess3.api.events.AfkStatusChangeEvent;
import org.bukkit.entity.Player;
import org.junit.Test;
import static org.mockito.Mockito.*;

public class EssentialsCompatTest {
    @Test
    public void protectsOnlyActiveArtistsEnteringAfkWithPermission() {
        var plugin = mock(IArtMap.class, RETURNS_DEEP_STUBS);
        var listener = new EssentialsCompat(plugin);
        Player player = mock(Player.class);
        var event = mock(AfkStatusChangeEvent.class, RETURNS_DEEP_STUBS);
        when(event.getAffected().getBase()).thenReturn(player);
        when(event.getValue()).thenReturn(true);
        when(plugin.getArtistHandler().containsPlayer(player)).thenReturn(true);
        listener.onAFKEvent(event);
        verify(event, never()).setCancelled(true);

        when(player.hasPermission("artmap.prevent.afk")).thenReturn(true);
        listener.onAFKEvent(event);
        verify(event).setCancelled(true);
        when(player.hasPermission("artmap.prevent.afk")).thenReturn(false);
        when(player.hasPermission("artmap.ignore.afk")).thenReturn(true);
        listener.onAFKEvent(event);
        verify(event, times(2)).setCancelled(true);

        when(event.getValue()).thenReturn(false);
        listener.onAFKEvent(event);
        when(event.getValue()).thenReturn(true);
        when(plugin.getArtistHandler().containsPlayer(player)).thenReturn(false);
        listener.onAFKEvent(event);
        verify(event, times(2)).setCancelled(true);
    }
}
