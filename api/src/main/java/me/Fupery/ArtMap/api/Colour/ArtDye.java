package me.Fupery.ArtMap.api.Colour;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import me.Fupery.ArtMap.api.Painting.Pixel;

import java.util.Arrays;
import java.util.List;


public abstract class ArtDye {
    private final String localizedName;
    private final String englishName;   //Minecraft servers do not like localized names as recipe keys
    private final ChatColor chatColour;
    private final List<Material> materials;

    /**
     * Durability value of -1 indicates that items of any durability will be accepted
     */
    protected ArtDye(String localizedName, String englishName, ChatColor chatColor, Material... materials) {
        this.localizedName = localizedName;
        this.englishName = englishName;
        this.chatColour = chatColor;
        this.materials = Arrays.asList(materials);
    }

    public abstract void apply(Pixel pixel);

    public abstract byte getDyeColour(byte currentPixelColour);

    public String name() {
        return chatColour + localizedName;
    }

    public String rawName() {
        return localizedName;
    }

    public String englishName() {
        return englishName.toUpperCase();
    }


    public ChatColor getDisplayColour() {
        return chatColour;
    }

    public Material getMaterial() {
        return materials.get(0); // default material
    }

    public List<Material> getMaterials() {
        return materials;
    }

    public boolean isValidMaterial(Material mat) {
        return materials.contains(mat);
    }

    public ItemStack toItem() {
		ItemStack item = new ItemStack(materials.get(0));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(chatColour + localizedName);
        item.setItemMeta(meta);
        return item;
    }

    public abstract byte getColour();
}
