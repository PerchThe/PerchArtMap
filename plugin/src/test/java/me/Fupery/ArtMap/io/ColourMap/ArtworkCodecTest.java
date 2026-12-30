package me.Fupery.ArtMap.IO.ColourMap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.GZIPOutputStream;

/** Check both resolutions against the original 32x32 formatter. */
public final class ArtworkCodecTest {
    interface Operation { void run() throws IOException; }
    static void reject(Operation op) throws IOException {
        try { op.run(); } catch (IOException expected) { return; }
        throw new AssertionError("Invalid input accepted");
    }
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("Mismatch");
    }
    static byte[] gzip(byte[] raw) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var stream = new GZIPOutputStream(out)) { stream.write(raw); }
        return out.toByteArray();
    }
    @org.junit.Test
    public void roundTrips() throws IOException {
        var legacy = new f32x32();
        Random random = new Random(54071);
        for (int width : new int[]{32,64}) {
            for (int trial = 0; trial < 100; trial++) {
                byte[] raw = new byte[width * width];
                if (trial > 0) random.nextBytes(raw);
                byte[] full = new byte[16384];
                for (int i = 0; i < full.length; i++) {
                    full[i] = raw[(i / 128 * width / 128) * width + (i % 128 * width / 128)];
                }
                int hash = Arrays.hashCode(full);
                byte[] blob = ArtworkCodec.encode(full, width);
                var decoded = ArtworkCodec.decodeVerified(blob, hash);
                check(decoded.width() == width && Arrays.equals(full, decoded.pixels128()));
                check(Arrays.equals(full, ArtworkCodec.decode(gzip(raw)).pixels128()));
                if (width == 32) {
                    byte[] old = legacy.generateBLOB(full);
                    var read = ArtworkCodec.decodeVerified(old, hash);
                    check(read.width() == 32 && Arrays.equals(read.pixels128(), legacy.readBLOB(old)));
                    check(Arrays.equals(legacy.readBLOB(blob), full));
                }
                reject(() -> ArtworkCodec.decodeVerified(blob, hash + 1));
                reject(() -> ArtworkCodec.decode(Arrays.copyOf(blob, blob.length - 1)));
                blob[blob.length - 8] ^= 1;
                reject(() -> ArtworkCodec.decode(blob));
            }
            System.out.println("Passed 100 cases at width " + width);
        }
        reject(() -> ArtworkCodec.encode(new byte[16384],128));
        reject(() -> ArtworkCodec.decode(gzip(new byte[16384])));
        byte[] detail = new byte[16384];
        detail[16383] = 1;
        reject(() -> ArtworkCodec.encode(detail, 32));
        reject(() -> ArtworkCodec.encode(detail, 64));
        reject(() -> ArtworkCodec.encode(detail, 16));
        reject(() -> ArtworkCodec.encode(new byte[1024], 32));
        reject(() -> ArtworkCodec.decode(null));
        for (int size : new int[]{0, 512, 1025, 4095, 8192, 16385, 100000})
            reject(() -> ArtworkCodec.decode(gzip(new byte[size])));
        System.out.println("Passed invalid size and detail-loss checks");
    }
}
