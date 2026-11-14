package me.Fupery.ArtMap.Painting.Brushes;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import me.Fupery.ArtMap.ArtMap;
import me.Fupery.ArtMap.Painting.Brush;
import me.Fupery.ArtMap.Painting.CachedPixel;
import me.Fupery.ArtMap.Painting.CanvasRenderer;
import me.Fupery.ArtMap.api.Colour.ArtDye;

public class Fill extends Brush {
    private final ArrayList<CachedPixel> lastFill;
    private int axisLength;
    private Dropper dropper;

    public Fill(CanvasRenderer renderer, Player player, Dropper dropper) {
        super(renderer, player);
        lastFill = new ArrayList<>();
        this.axisLength = getAxisLength();
        this.dropper = dropper;
        cooldownMilli = 350;
    }

    @Override
    public List<CachedPixel> paint(BrushAction action, ItemStack bucket, long strokeTime) {
        // Universal Click - Executes on both Left and Right clicks
        ItemStack offhand = this.player.getInventory().getItemInOffHand();
        ArtDye colour = ArtMap.instance().getDyePalette().getDye(offhand);

        if(colour == null) {
            if(dropper.checkMaterial(offhand) && dropper.getColour() != null) {
                clean();
                fillPixel(dropper.getColour());
                return this.lastFill;
            }
        }

        if (colour != null) {
            clean();
            fillPixel(colour);
        }

        return this.lastFill;
    }

    @Override
    public boolean checkMaterial(ItemStack bucket) {
        return bucket.getType() == Material.BUCKET;
    }

    @Override
    public void clean() {
        lastFill.clear();
    }

    private void fillPixel(ArtDye colour) {
        final byte[] pixel = getCurrentPixel();
        if (pixel != null) {
            final byte clickedColour = getPixelBuffer()[pixel[0]][pixel[1]];
            final byte setColour = colour.getDyeColour(clickedColour);
            fillBucket(pixel[0], pixel[1], clickedColour, setColour);
        }
    }

    private void fillPixel(byte setColour) {
        final byte[] pixel = getCurrentPixel();
        if (pixel != null) {
            final byte clickedColour = getPixelBuffer()[pixel[0]][pixel[1]];
            fillBucket(pixel[0], pixel[1], clickedColour, setColour);
        }
    }

    private void fillBucket(int startX, int startY, byte sourceColour, byte newColour) {
        if (sourceColour == newColour) return;

        boolean[][] coloured = new boolean[axisLength][axisLength];
        Queue<int[]> queue = new LinkedList<>();
        queue.add(new int[]{startX, startY});

        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            int x = p[0];
            int y = p[1];

            if (x < 0 || y < 0 || x >= axisLength || y >= axisLength) continue;
            if (coloured[x][y]) continue;
            if (getPixelBuffer()[x][y] != sourceColour) continue;

            addPixel(x, y, newColour);
            coloured[x][y] = true;
            lastFill.add(new CachedPixel(x, y, sourceColour));

            queue.add(new int[]{x - 1, y});
            queue.add(new int[]{x + 1, y});
            queue.add(new int[]{x, y - 1});
            queue.add(new int[]{x, y + 1});
        }
    }
}