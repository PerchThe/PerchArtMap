package me.Fupery.ArtMap.Heads;

import java.util.UUID;
import me.Fupery.ArtMap.Compatibility.impl.HeadRetrieval;
import org.bukkit.OfflinePlayer;
import org.junit.Assert;
import org.junit.Test;
import static org.mockito.Mockito.*;

public class HeadsTest {
    @Test
    public void uncachedOfflinePlayersNeedNoProfileLookup() throws Exception {
        var retriever = new HeadRetrieval();
        var player = mock(OfflinePlayer.class);
        Assert.assertTrue(retriever.getTextureData(player).isEmpty());
        verify(player).isOnline();
        verifyNoMoreInteractions(player);
        Assert.assertTrue(retriever.getHeadMeta(UUID.randomUUID(), null).isEmpty());
    }
}
