package me.Fupery.ArtMap.IO.ColourMap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** PerchArtMap palette bytes, stored row by row. No database or Bukkit access. */
public final class ArtworkCodec {
    private static final int SIDE = 128;
    private static final int FULL = SIDE * SIDE;
    private ArtworkCodec() {}

    public static int factor(int width) throws IOException {
        return switch (width) {
            case 32, 64 -> SIDE / width;
            default -> throw new IOException("Unsupported artwork width " + width);
        };
    }

    public static final class Decoded {
        private final int width;
        private final byte[] pixels;

        private Decoded(int width, byte[] pixels) {
            this.width = width;
            this.pixels = pixels;
        }

        public int width() { return width; }
        public byte[] pixels128() { return pixels.clone(); }
        public int mapHash() { return Arrays.hashCode(pixels); }
    }

    /** Validate the saved hash before allowing an edit or automatic repair. */
    public static Decoded decodeVerified(byte[] blob, int expectedHash) throws IOException {
        Decoded image = decode(blob);
        if (image.mapHash() != expectedHash) {
            throw new IOException("Stored hash differs from expanded pixels. Inspect this map before writing.");
        }
        return image;
    }

    /** Decode one saved image. Use decodeVerified for rows with a known hash. */
    public static Decoded decode(byte[] blob) throws IOException {
        if (blob == null || blob.length == 0) throw new IOException("Missing map data");
        byte[] raw;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(blob))) {
            raw = in.readNBytes(64 * 64 + 1);
        }
        int width = switch (raw.length) {
            case 1024 -> 32;
            case 4096 -> 64;
            default -> throw new IOException("Invalid or oversized map payload, read " + raw.length + " bytes");
        };
        int step = factor(width);
        byte[] full = new byte[FULL];
        for (int y = 0; y < SIDE; y++) {
            for (int x = 0; x < SIDE; x++) {
                full[y * SIDE + x] = raw[(y / step) * width + x / step];
            }
        }
        return new Decoded(width, full);
    }

    /** Input must be a stable 128x128 snapshot. Refuse any loss of detail. */
    public static byte[] encode(byte[] full, int width) throws IOException {
        int step = factor(width);
        if (full == null || full.length != FULL) throw new IOException("Expected a 128x128 map");
        byte[] raw = new byte[width * width];
        for (int y = 0; y < width; y++) {
            for (int x = 0; x < width; x++) {
                int start = y * step * SIDE + x * step;
                byte colour = full[start];
                for (int dy = 0; dy < step; dy++) {
                    for (int dx = 0; dx < step; dx++) {
                        if (full[start + dy * SIDE + dx] != colour) {
                            throw new IOException("Saving at " + width + " would lose detail near " + x + "," + y);
                        }
                    }
                }
                raw[y * width + x] = colour;
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(raw);
        }
        return out.toByteArray();
    }
}
