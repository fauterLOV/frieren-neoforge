package com.mak.frieren.client;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

/** Builds the isolated 256x128 v6 hair/ear atlas from the active 128x128 skin. */
public final class FrierenHairAtlas {
    private static final int CLEAR = 0x00FFFFFF;
    private static final int ATLAS_WIDTH = 256;
    private static final int ATLAS_HEIGHT = 128;

    private FrierenHairAtlas() {}

    public static BufferedImage compose(BufferedImage input) throws IOException {
        BufferedImage skin = normalize(input);
        BufferedImage atlas = new BufferedImage(ATLAS_WIDTH, ATLAS_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = atlas.createGraphics();
        graphics.setComposite(java.awt.AlphaComposite.Src);
        graphics.drawImage(skin, 0, 0, null);
        graphics.dispose();

        for (int side : new int[]{1, -1}) {
            drawEar(atlas, skin, side);
            drawLocks(atlas, skin, side);
        }
        if (hasScarf(skin)) {
            for (ScarfBox box : SCARF) box.paint(atlas, skin);
        }
        return atlas;
    }

    // HD Alex: the eight spare texels after the right arm store seven yarn
    // colours followed by the SCF marker. Ordinary skins remain untouched.
    static boolean hasScarf(BufferedImage skin) {
        return skin.getWidth() == 128 && skin.getRGB(119, 40) == 0xff534346;
    }

    record ScarfBox(String name, int u, float x, float y, float z, int w, int h, int d, String... front) {
        void paint(BufferedImage atlas, BufferedImage skin) {
            for (int row = 0; row < (d + h) * 2; row++) {
                for (int col = 0; col < (w + d) * 4; col++) {
                    int level;
                    if (row < 2 * d) {
                        if (col < 2 * d || col >= 2 * d + 4 * w) continue;
                        level = col < 2 * (d + w) ? 4 : 1;
                    } else {
                        int fy = row - 2 * d;
                        int fx = col - 2 * d;
                        level = fx >= 0 && fx < 2 * w ? front[fy].charAt(fx) - '0'
                                : fy == h * 2 - 1 ? 1 : fy < 2 ? 4 : 3;
                    }
                    atlas.setRGB(u * 2 + col, 96 + row, skin.getRGB(112 + level, 40));
                }
            }
        }
    }

    static final ScarfBox[] SCARF = {
        new ScarfBox("wrap", 64, -4f, .05f, -3.4f, 8, 3, 6,
                "4455555544555544", "4555555544555544", "4444444433444443",
                "3344443333344433", "2233333222333332", "1122222111222221"),
        new ScarfBox("knot", 92, -2.5f, .32f, -4.15f, 4, 3, 1,
                "34555543", "45555554", "44444443", "34444432", "23333322", "11222211"),
        new ScarfBox("tail", 102, 1.2f, .55f, -3.77f, 3, 4, 1,
                "344455", "334455", "234444", "233444", "123344", "223333", "323232", "121212")
    };

    /** Pixel-for-pixel check against the Blockbench export used by the v6 model. */
    public static int compare(Path skinFile, Path atlasFile) throws IOException {
        BufferedImage actual = compose(ImageIO.read(skinFile.toFile()));
        BufferedImage expected = ImageIO.read(atlasFile.toFile());
        if (expected == null || expected.getWidth() != ATLAS_WIDTH || expected.getHeight() != ATLAS_HEIGHT) {
            throw new IOException("Expected v6 atlas is not 256x128");
        }
        int different = 0;
        for (int y = 0; y < ATLAS_HEIGHT; y++) {
            for (int x = 0; x < ATLAS_WIDTH; x++) {
                if (actual.getRGB(x, y) != expected.getRGB(x, y)) different++;
            }
        }
        return different;
    }

    private static BufferedImage normalize(BufferedImage input) throws IOException {
        if (input == null || input.getWidth() != input.getHeight()
                || (input.getWidth() != 64 && input.getWidth() != 128)) {
            throw new IOException("Frieren skin must be 64x64 or 128x128");
        }
        BufferedImage skin = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = skin.createGraphics();
        graphics.setComposite(java.awt.AlphaComposite.Src);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.drawImage(input, 0, 0, 128, 128, null);
        graphics.dispose();
        return skin;
    }

    private static void drawEar(BufferedImage atlas, BufferedImage skin, int side) {
        int u = side > 0 ? 66 : 78;
        int extra = side > 0 ? 69 : 106;
        for (int i = 0; i < 8; i++) {
            int sx = side > 0 ? 6 + i : 41 - i;
            int col = side > 0 ? i : 7 - i;
            for (int row = 0; row < 6; row++) {
                int y = 26 + row;
                int under = skin.getRGB(sx, y);
                int over = skin.getRGB(sx + 64, y);
                int pixel = under;
                if ((over >>> 24) != 0 && red(over) > blue(over)
                        && (row < 2 || row >= 4 || i == 3)) pixel = over;
                if (row >= 2 && i < 2) pixel = CLEAR;
                if (row >= 4 && i != 2 && i != 3) pixel = CLEAR;
                if (row < 2 && blue(pixel) > red(pixel)) pixel = skin.getRGB(70, 26 + row);

                // Anime variant: retain the existing painted ear pixels, flatten them,
                // and move the edge onto its own UV island instead of stretching it.
                if (row == 1 && i == 0) pixel = CLEAR;
                if (row == 2 && i < 3) pixel = CLEAR;
                if (row == 2 && i == 3) pixel = skin.getRGB(10, 28);
                if (row >= 3) pixel = CLEAR;
                if (row >= 3 && (i == 4 || i == 5)) {
                    pixel = skin.getRGB(8, 28);
                    if (row == 4) pixel = skin.getRGB(73, 29);
                    if (row == 5) pixel = skin.getRGB(73, 31);
                }

                atlas.setRGB(u * 2 + col, 4 + row, pixel);
                atlas.setRGB(u * 2 + 15 - col, 4 + row, pixel);
                if (red(under) > blue(under)) atlas.setRGB(sx, y, skin.getRGB(48 + i, y));
                if (red(over) > blue(over)) atlas.setRGB(sx + 64, y, CLEAR);
            }
        }
        atlas.setRGB(extra, 26, CLEAR);
        atlas.setRGB(extra, 27, CLEAR);
    }

    private static void drawLocks(BufferedImage atlas, BufferedImage skin, int side) {
        int v = side > 0 ? 10 : 31;
        for (int n = 0; n < 5; n++) {
            int width, height, u;
            if (n == 0) {
                width = 6; height = 22; u = 66;
            } else {
                width = 2; height = 24; u = 81 + (n - 1) * 6;
            }
            int depth = n == 0 ? 6 : 2;
            drawBoxFaces(atlas, skin, u * 2, v * 2, width, height, depth, n);
        }
    }

    private static void drawBoxFaces(BufferedImage atlas, BufferedImage skin,
                                     int u, int v, int width, int height, int depth, int n) {
        int a = u + depth;
        int b = a + width;
        int c = b + depth;
        int k = v + depth;
        int j = k + height;
        drawFace(atlas, skin, "east", u, k, a, j, n);
        drawFace(atlas, skin, "north", a, k, b, j, n);
        drawFace(atlas, skin, "west", b, k, c, j, n);
        drawFace(atlas, skin, "south", c, k, c + width, j, n);
        drawFace(atlas, skin, "up", b, k, a, v, n);
        drawFace(atlas, skin, "down", b + width, v, b, k, n);
    }

    private static void drawFace(BufferedImage atlas, BufferedImage skin, String face,
                                 int u1, int v1, int u2, int v2, int n) {
        int x = Math.min(u1, u2);
        int y = Math.min(v1, v2);
        int width = Math.abs(u2 - u1);
        int height = Math.abs(v2 - v1);
        int shift = switch (face) {
            case "east" -> 0;
            case "west" -> 3;
            case "north" -> 1;
            case "south" -> 2;
            case "up" -> 2;
            case "down" -> 1;
            default -> throw new IllegalArgumentException(face);
        };
        for (int row = 0; row < height; row++) {
            int sy = 16 + (16 * row / height);
            if (face.equals("up")) sy = 16 + row;
            if (face.equals("down")) sy = 26 + row;
            for (int col = 0; col < width; col++) {
                int sx = 48 + ((2 * (shift + n) + col) % 16);
                int atlasX = x + col;
                int atlasY = y + row;
                if (atlasX >= 128 && atlasX < ATLAS_WIDTH && atlasY >= 0 && atlasY < ATLAS_HEIGHT) {
                    atlas.setRGB(atlasX, atlasY, skin.getRGB(sx, sy));
                }
            }
        }
    }

    private static int red(int argb) { return (argb >>> 16) & 0xFF; }
    private static int blue(int argb) { return argb & 0xFF; }
}
