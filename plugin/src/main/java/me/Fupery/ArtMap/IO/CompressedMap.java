package me.Fupery.ArtMap.IO;

import java.io.IOException;
import java.util.Arrays;

import org.bukkit.map.MapView;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.IO.ColourMap.ArtworkCodec;


public class CompressedMap extends MapId {
    private byte[] compressedMap;

    public CompressedMap(int id, int hash, byte[] compressedMap) {
        super(id, hash);
        this.compressedMap = Arrays.copyOf(compressedMap, compressedMap.length);
    }

    public static CompressedMap compress(MapView mapView) throws IOException {
		return compress(mapView.getId(), ArtMap.instance().getReflection().getMap(mapView));
    }

    // Retained for the old flat-file converter and the blank-map test command only.
    public static CompressedMap compress(int mapId, byte[] map) throws IOException {
        return compress(mapId, map, 32);
    }

    public static CompressedMap compress(int id, byte[] pixels, int width) throws IOException {
        byte[] snapshot = pixels.clone();
        return new CompressedMap(id, Arrays.hashCode(snapshot), ArtworkCodec.encode(snapshot, width));
    }

    public ArtworkCodec.Decoded verifiedImage() throws IOException {
        return ArtworkCodec.decodeVerified(compressedMap, getHash());
    }

    public byte[] getCompressedMap() {
        return Arrays.copyOf(this.compressedMap, this.compressedMap.length);
    }

    public byte[] decompressMap() {
        try {
            return verifiedImage().pixels128();
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot restore map " + getId(), ex);
        }
    }
}
