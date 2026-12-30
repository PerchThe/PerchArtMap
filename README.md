# ArtMap for Paper and Purpur 26.3+

Players can paint on 32×32 and 64×64 canvases. Minecraft displays each painting on one map.

## Installation

Use Java 25 with Paper or Purpur 26.3 and a matching ProtocolLib Paper build that supports the PUNCH and ATTACK packets. Later Minecraft releases need compatible server and ProtocolLib builds.

* WorldGuard and GriefPrevention are optional. Install WorldEdit when using WorldGuard.
* EssentialsX is optional. Its plugin name is `Essentials`. Give artists `artmap.prevent.afk` to prevent entering AFK while painting. The previous `artmap.ignore.afk` permission also works.
* Keep just one ArtMap JAR in the server plugins directory and restart the server.

Back up the ArtMap folder and world together while the server is stopped. On the same world, keep the existing database and Minecraft map files. Existing 32×32 paintings need no conversion. To move paintings into another world, use `/art export` on the source server and `/art import` at the destination. Copying Art.db alone leaves the world's corresponding maps behind.

## Canvases

Put leather in the four corners and an empty map in the center. Fill the remaining four slots with emeralds for a regular Canvas or diamonds for Canvas (64x64). Both sizes share one set of titles. Use a new title when saving an edited copy.

## Building

Open the root pom.xml in IntelliJ with JDK 25 or run `mvn clean verify` from the repository root with Maven 3.9. Install the shaded `plugin/target/ArtMap-<version>.jar`. The plugin includes ArtMap's API and cursor tables. The server supplies the plugin dependencies at runtime.

### Features

* Custom easel entity
* Basic filter for artwork titles
* Asynchronous protocol handling
* List & preview system to view artworks

### Permission nodes

* artmap.artist - allows players to use artmap
* artmap.admin - grants administrative override/deletion privileges
* artmap.artkit - Will give players access to all dyes when seated at an easel and the config option forceartkit is set to true.

## Move to Gitlab

I've moved this project to gitlab https://gitlab.com/BlockStack/ArtMap.  Mirroring has been setup so all commits should be available to fork on github.  But please submit issues on Gitlab.

### Attribution

This is not my original work and belongs to Fupery.  I continue maintenance of this plugin in his absence for my personal use.  As he had the code freely available I have continued that with my updates.

Bukkit plugin - allows players to draw directly onto minecraft maps. 
User guide at [ArtMap Wiki](https://gitlab.com/BlockStack/ArtMap/wikis/home).
