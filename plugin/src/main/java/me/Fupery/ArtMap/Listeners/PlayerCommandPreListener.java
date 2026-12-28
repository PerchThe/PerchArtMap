package me.Fupery.ArtMap.Listeners;


import java.util.HashSet;
import java.util.Set;

import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.api.Config.Lang;
import net.md_5.bungee.api.ChatColor;
	
class PlayerCommandPreListener implements RegisteredListener {
	
	private Set<String> blacklist = new HashSet<>();
	
	public PlayerCommandPreListener(){
		String blacklistdata = ArtMap.instance().getConfiguration().BLACKLIST;
		if(blacklistdata != null){
			String[] commandarray = blacklistdata.split(",");
			for (String command: commandarray) {
				blacklist.add(command.trim());
			}
		}
	}
	
	@EventHandler
	public void onCommandPre(PlayerCommandPreprocessEvent event){
		if (ArtMap.instance().getArtistHandler().containsPlayer(event.getPlayer())) {
			String message = event.getMessage().trim().toLowerCase();
			if (message.startsWith("/")) {
				String rawBase = message.substring(1).split("\\s+")[0];
				String base = rawBase.contains(":") ? rawBase.substring(rawBase.indexOf(':') + 1) : rawBase;
				if (rawBase.startsWith("evergreendisplayentities:")
						|| rawBase.startsWith("perchdisplayentities:")
						|| rawBase.startsWith("displayentities:")
						|| rawBase.startsWith("evergreenentityeditor:")
						|| base.equals("de")
						|| base.equals("displayentities")
						|| base.equals("displayentity")
						|| base.equals("ee")
						|| base.equals("entityeditor")) {
					event.setCancelled(true);
					event.getPlayer().sendMessage(Lang.PREFIX + ChatColor.RED + "Exit the easel before using editor commands.");
					return;
				}
				if (ArtMap.instance().getArtistHandler().getCurrentSession(event.getPlayer()) != null
						&& ArtMap.instance().getArtistHandler().getCurrentSession(event.getPlayer()).isInArtKit()) {
					for (String disallowed : this.blacklist) {
						if (!disallowed.isEmpty() && message.startsWith(disallowed.toLowerCase(), 1)) {
							event.setCancelled(true);
							event.getPlayer().sendMessage(Lang.PREFIX + ChatColor.RED + "This command can't be used at an easel.");
							return;
						}
					}
				}
			}
		}
	}
	
    @Override
    public void unregister() {
        PlayerCommandPreprocessEvent.getHandlerList().unregister(this);
	}
}
