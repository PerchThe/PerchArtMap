package me.Fupery.ArtMap;

import java.util.List;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.Assert;
import org.junit.Test;

public class ArtMapTest {
    @Test
    public void pluginRequirements() throws Exception {
        try (var resource = getClass().getResourceAsStream("/plugin.yml")) {
            var description = new PluginDescriptionFile(resource);
            Assert.assertEquals("ArtMap", description.getName());
            Assert.assertEquals("26.3", description.getAPIVersion());
            Assert.assertEquals(List.of("ProtocolLib"), description.getDepend());
            Assert.assertEquals(List.of("WorldGuard", "GriefPrevention", "Essentials"),
                    description.getSoftDepend());
        }
    }
}
