package me.Fupery.ArtMap.Heads;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

import javax.net.ssl.HttpsURLConnection;

import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Compatability.IHeadsRetriever;
import me.Fupery.ArtMap.api.Compatability.IHeadsRetriever.HeadCacheResponeType;
import me.Fupery.ArtMap.api.Compatability.IHeadsRetriever.HeadCacheType;
import me.Fupery.ArtMap.api.Compatability.IHeadsRetriever.TextureData;
import me.Fupery.ArtMap.api.Exception.HeadFetchException;

/**
 * Heads handler to be used with caching head textures.
 * 
 * @author wispoffates
 */
public class HeadsCache {
	private static String					API_PROFILE_LINK	= "https://sessionserver.mojang.com/session/minecraft/profile/";

	private static final Map<UUID, TextureData>	textureCache	= new ConcurrentHashMap<>();
	/** Map to convert names to UUIDs for players that have never logged in to the server.
	 * This is temporary till DB schema update that adds names to db.
	 */
	private static final Map<String, UUID> nameToUUID = new ConcurrentHashMap<>();
	private File						   cacheFile;
	private ArtMap plugin;

	/** Loads the cache from disk */
	public HeadsCache(ArtMap plugin) {
		this(plugin,plugin.getConfiguration().HEAD_PREFETCH);
	}

	public HeadsCache(ArtMap plugin, boolean prefetch) {
		this.plugin = plugin;
		//Load the cache file
		cacheFile = new File(plugin.getDataFolder(),"heads_cache.json");
		if(cacheFile.exists()) {
			this.loadCacheFile(cacheFile);
		}

		//init the cache
		if (prefetch) {
			plugin.getServer().getScheduler().runTaskLaterAsynchronously(plugin, this::initHeadCache
			, plugin.getConfiguration().HEAD_PREFETCH_DELAY);
		}
		//init the nameToUUID
		textureCache.forEach((uuid, data) -> {
			if (data != null && data.name != null) {
				nameToUUID.put(data.name, uuid);
			}
		});
	}

	public void updateCache(UUID playerId) {
		this.updateTexture(playerId);
	}

	private void initHeadCache() {
		int cached = 0;
		int mojang = 0;
		int server = 0;
		int failed = 0;
		int artistsCount = 0;
		try {
			List<UUID> artists = plugin.getArtDatabase().listArtists();
			artistsCount = artists.size();
			plugin.getLogger().info(MessageFormat.format("Async load of {0} artists started. {1} retrieved from disk cache.", artists.size(), textureCache.size()));
			// Stop async work when the server shuts down.
			for (UUID artist : artists) {
				if (!plugin.isEnabled()) return;
				if(this.isHeadCached(artist)) {
					cached++;
				} else {
					//Update the cache
					HeadCacheResponeType response = this.updateTexture(artist);
					if (!plugin.isEnabled()) return;
                    switch (response) {
						case MOJANG_API:
							mojang++;
							Thread.sleep(plugin.getConfiguration().HEAD_PREFETCH_PERIOD); //go real slow
							break;
						case CACHE:
							// cached is counted above to prevent unnecessary loading
							break;
						case NONE:
							failed++;
							if(plugin.getConfiguration().HEAD_FETCH_MOJANG) {
								//go slow if we failed an api call
								Thread.sleep(plugin.getConfiguration().HEAD_PREFETCH_PERIOD); 
							}
							break;
						case SERVER:
							server++;
							break;
						default:
							break;

					}
				}
			}
		} catch (Exception e) {
			if (!plugin.isEnabled()) return;
            plugin.getLogger().log(Level.SEVERE, "Exception during prefetch!",e);
		}
		if((cached+mojang) == 0 && artistsCount>0) {
			plugin.getLogger().warning("Could not preload any player heads! Is the server in offline mode and not behind a Bungeecord?");
		} else {
			plugin.getLogger().info(MessageFormat.format("Loaded {0} from disk cache, {1} from server, and {2} from mojang out of {3} artists with {4} failures", cached, server, mojang, artistsCount, failed));
			if(cached+mojang < artistsCount) {
				plugin.getLogger().info("Remaining artists will be loaded when needed.");
			}
		}
	}

	/**
	 * Initialize the cache from a file.
	 * @param cacheFile The file the textures are cached in.
	 */
	private void loadCacheFile(File cacheFile) {
		try( FileReader reader = new FileReader(cacheFile); ) {
            Gson gson = plugin.getGson(true);
            Type collectionType = new TypeToken<Map<UUID,TextureData>>() {
            }.getType();
			Map<UUID,TextureData> loadedCache = gson.fromJson(reader, collectionType);
			if(loadedCache != null && !loadedCache.isEmpty()) {
				textureCache.putAll(loadedCache);
			} else {
				plugin.getLogger().warning("HeadCache load was null? Creating new empty cache.");
			}
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failure parsing head cache! Will start with an empty cache.", e);
        }
	}

	/**
	 * Save the cache to a file.
	 * @param cacheFile The file the textures should be cached in.
	 */
	private synchronized void saveCacheFile(File cacheFile) {
		try( FileWriter writer = new FileWriter(cacheFile) ){
			Gson gson = plugin.getGson(true);
			Type collectionType = new TypeToken<Map<UUID,TextureData>>() {
			}.getType();
			gson.toJson(new HashMap<>(textureCache), collectionType, writer);	
		} catch (IOException e) {
			plugin.getLogger().log(Level.SEVERE, "Failure writing head cache!", e);
		}
	}

	/**
	 * Create a head item with the provided texture.
	 * 
	 * @param playerId The ID of the player get the skull for.
	 * 
	 * @return The Skull.
	 * @throws HeadFetchException 
	 */
	public ItemStack getHead(UUID playerId) throws HeadFetchException {
		ItemStack head = new ItemStack(Material.PLAYER_HEAD, 1);
		IHeadsRetriever headsRetriever = plugin.getCompatManager().getHeadsRetriever();
		if(!this.isHeadCached(playerId)) {
			this.updateTexture(playerId);
		}
		TextureData textureData = textureCache.get(playerId);
		Optional<SkullMeta> meta = headsRetriever.getHeadMeta(playerId,textureData);
		if (!meta.isPresent()) { //try loading it the normal way
			SkullMeta headmeta = (SkullMeta) head.getItemMeta();
			OfflinePlayer player = plugin.getServer().getOfflinePlayer(playerId);
			if(player.hasPlayedBefore()) {
				// Avoid triggering Paper's async Mojang profile download (HTTP 429 storm) for uncached
				// offline players when headFetchMojang is disabled.
				if (player.isOnline() || plugin.getConfiguration().HEAD_FETCH_MOJANG) {
					headmeta.setOwningPlayer(player);
				}
				headmeta.setDisplayName(player.getName());
				head.setItemMeta(headmeta);
			}
			return head; 
		}
		head.setItemMeta(meta.get());
		return head;
	}

	/**
	 * Check if the provided player's texture is cached.
	 * @param playerId The UUID of the player to check.
	 * @return True if the player texture is cached.
	 */
	public boolean isHeadCached(UUID playerId) {
		return textureCache.containsKey(playerId);
	}

	/**
	 * Retrieve the name of the player from the cache.
	 * @param playerId The id of the player to lookup.
	 * @return The name of the player or null if it wasn't cached.
	 */
	public String getPlayerName(UUID playerId) {
		if(textureCache.containsKey(playerId)) {
			return textureCache.get(playerId).name;
		}
		return null;
	}

	/**
	 * Search the cache for a artist name that matches the search term.
	 * @param term The search term.
	 * @return An array of matching names and an empty array if none or found.
	 */
	public List<String> searchCache(String term) {
		return nameToUUID.keySet().stream().filter( name -> name.contains(term)).collect(Collectors.toList());
	}

	/**
	 * Retrieve the player id for the given name from the cache.
	 * @param playername The playername to get the ID of.
	 * @return Optionally the player id if cached.
	 */
	public Optional<UUID> getPlayerUUID(String playername) {
		return Optional.ofNullable(nameToUUID.get(playername));
	}

	protected HeadCacheResponeType updateTexture(UUID playerId) {
		try {
			//Try and get the head texture from the server
			OfflinePlayer player = plugin.getServer().getOfflinePlayer(playerId);
			//Dont try from the server if they havent been on it recently
			if(player.hasPlayedBefore()) {
				IHeadsRetriever headsRetriever = plugin.getCompatManager().getHeadsRetriever();
				Optional<TextureData> textData = headsRetriever.getTextureData(player);
				if(textData.isPresent()) {
					textureCache.put(playerId, textData.get());
					this.saveCacheFile(cacheFile);
					if (player.getName() != null) {
						nameToUUID.put(player.getName(), player.getUniqueId());
					}
					return HeadCacheResponeType.SERVER;
				}
			}
			//Use the mojang if the local server look up dies
			if(plugin.getConfiguration().HEAD_FETCH_MOJANG) {
				Optional<TextureData> data = getSkinUrl(playerId);
				if(plugin.isEnabled() && data.isPresent()) {
					textureCache.put(playerId, data.get());
					this.saveCacheFile(cacheFile);
					if (data.get().name != null) {
						nameToUUID.put(data.get().name, playerId);
					}
					return HeadCacheResponeType.MOJANG_API;
				}
			}
		} catch( Exception e ) {
			plugin.getLogger().log(Level.FINE, "Headfetch failure!", e);
		}
		return HeadCacheResponeType.NONE;
	}

	/**
	 * Retrieve the current cache size.
	 * 
	 * @return The current cache size.
	 */
	public int getCacheSize() {
		return textureCache.size();
	}

	/*
	 * HTTP Methods
	 */
	private String getContent(String link) throws HeadFetchException {
		BufferedReader br = null;
		try {
			URL url = new URI(link).toURL();
			HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
			conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
			String inputLine;
			StringBuilder sb = new StringBuilder();
			while ((inputLine = br.readLine()) != null) {
				sb.append(inputLine);
			}
			br.close();
			return sb.toString();
		} catch (MalformedURLException | URISyntaxException e) {
			plugin.getLogger().log(Level.SEVERE, "Failure getting head!", e);
			throw new HeadFetchException("Failure getting head!",e);
		} catch (IOException e) {
			plugin.getLogger().info("Error retrieving head texture.  Server is likely over API limit temporarily.  The head will be fetched on use later.");
			throw new HeadFetchException("Error retrieving head texture.  Server is likely over API limit temporarily.  The head will be fetched on use later.",e);
		} finally {
			try {
				if(br != null) {
					br.close();
				}
			} catch (IOException e) {
				//don't care on close.
			}
		}
	}

	private Optional<TextureData> getSkinUrl(UUID uuid) throws HeadFetchException {
		String id = uuid.toString().replace("-", "");
		try {
			String json = getContent(API_PROFILE_LINK + id);
			if(json == null) {
				throw new HeadFetchException("Skin texture could not be loaded! invalid uuid!");
			}
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			String name = o.get("name").getAsString();
			JsonArray jArray= o.get("properties").getAsJsonArray();
			String jsonBase64 = null;
			if(jArray.size() > 0) {
				jsonBase64 = jArray.get(0).getAsJsonObject().get("value").getAsString();
			} else {
				return Optional.empty();
			}
			return Optional.of(new TextureData(name, jsonBase64, HeadCacheType.PROFILE));
		} catch ( Throwable e ) {
			throw new HeadFetchException(API_PROFILE_LINK+id+ " :: Failure parsing skin texture json. You may ignore ths warning.",e);
		}
	}
}
