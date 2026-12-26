package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.phys.Vec3;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Offline stills of the actual staff charge, in spell catalog order. No window, world,
 * GPU, art references or extra dependencies. The automatic crop changes the framing,
 * so these previews do not measure or compare the physical size of spells.
 *
 * PowerShell, JDK 21, from the project root, after compiling the magic source set
 * and generating the ModDev client launch files (prepareClientRun):
 * <pre>
 * $classes = 'build/preview-classes'
 * $merged = (Get-Item 'build/moddev/artifacts/neoforge-*-merged.jar').FullName
 * $deps = (Get-Content build/moddev/clientLegacyClasspath.txt) -join ';'
 * $cp = "$classes;build/classes/java/magic;src/magic/resources;$merged;libs/*;$deps"
 * javac -sourcepath tools/preview -encoding UTF-8 -proc:none -implicit:none -cp $cp -d $classes tools/preview/SpellPreview.java
 * java '-Djava.awt.headless=true' -cp $cp dev.xelking.frieren.client.SpellPreview build/previews
 * </pre>
 * Use --transparent for straight-alpha PNGs, or --code=C09 to render one catalog row.
 */
public final class SpellPreview extends Gathering {
    private static final int WIDTH = 1280, HEIGHT = 720, GRAPHITE = 0x151925;
    private static final int SAMPLES = 3;
    private static final String ATLAS = "/assets/frieren_magic/textures/effect/spellcraft.png";
    private final List<Vertex> vertices = new ArrayList<>();
    private final Vec3 forward, right, up;

    private record Vertex(double x, double y, double invZ, double uZ, double vZ, int tint) {}
    private record Frame(double x, double y, double zoom) {
        static Frame fit(double left, double top, double right, double bottom, int w, int h, double fill) {
            double zoom = fill * Math.min(w / (right - left), h / (bottom - top));
            if (!Double.isFinite(zoom) || zoom <= 0) throw new IllegalStateException("Empty spell frame");
            return new Frame((left + right) / 2, (top + bottom) / 2, zoom);
        }
    }

    private static Vec3 view(double yawDegrees, double pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees), pitch = Math.toRadians(pitchDegrees);
        return new Vec3(6 * Math.sin(yaw) * Math.cos(pitch), 6 * Math.sin(pitch),
                -6 * Math.cos(yaw) * Math.cos(pitch));
    }

    // A few charges move primarily along the aim axis. View those from the side
    // to keep a crystal, beam or nested ring from hiding behind its own origin.
    private static Vec3 camera(String id) {
        return switch (id) {
            case "nephtear" -> view(47, -18);
            case "zoltraak_demon", "zoltraak_ancient" -> view(-61, 19);
            case "piercer" -> view(-55, 16);
            case "volley", "catastravia" -> view(-28, 19);
            case "spears" -> view(9, 19);
            case "appraisal" -> view(21, -18);
            case "sanctuary" -> view(-22, 8);
            case "traces" -> view(-10, -6);
            case "bose" -> view(-45, 16);
            case "zart" -> view(10, 30);
            case "ansehelsiela" -> view(-38, 15);
            default -> view(0, 0);
        };
    }

    private static double charge(String id) {
        // Capture transient shapes before the sign closes or the motes disappear.
        return switch (id) {
            case "suppress" -> .35;
            case "guise", "crepe", "seal_art", "quiet_prayer", "gold_reversal" -> .47;
            case "zart", "heal" -> .52;
            case "breach", "cloak", "poison_test", "coin", "monument" -> .59;
            case "diagoldze" -> .73;
            default -> 1;
        };
    }

    private SpellPreview(Catalog.Entry spell) {
        super(null, null, camera(spell.id()));
        forward = eye.reverse().normalize();
        right = side(forward);
        up = right.cross(forward);
        double q = charge(spell.id());
        int budget = remaining;
        gather(spell.id(), Vec3.ZERO, Z, q * spell.cast() * 20, q);
        if (vertices.isEmpty() || vertices.size() != (budget - remaining) * 4 || remaining == 0 || fade != 1)
            throw new IllegalStateException("Incomplete geometry for " + spell.id());
    }

    // Capture the final quads after all Brush opacity, budget, and atlas calculations.
    @Override void vertex(Vec3 point, int tint, float u, float v) {
        Vec3 delta = point.subtract(eye);
        double depth = delta.dot(forward);
        if (!Double.isFinite(delta.lengthSqr()) || !(depth > .01) || !(u >= 0 && u <= 1 && v >= 0 && v <= 1)
                || (tint >>> 24) == 0) throw new IllegalArgumentException("Invalid spell vertex " + point);
        vertices.add(new Vertex(delta.dot(right) / depth, -delta.dot(up) / depth, 1 / depth,
                u / depth, v / depth, tint));
    }

    private Frame bounds(int w, int h) {
        double x1 = Double.POSITIVE_INFINITY, y1 = x1, x2 = -x1, y2 = -x1;
        for (Vertex v : vertices) {
            x1 = Math.min(x1, v.x); y1 = Math.min(y1, v.y);
            x2 = Math.max(x2, v.x); y2 = Math.max(y2, v.y);
        }
        return Frame.fit(x1, y1, x2, y2, w, h, .96);
    }

    /** Rasterise the same triangle pairs in submission order. Preserve the pixel
     * atlas with nearest sampling. Filtering happens only at the final resolve. */
    private static final class Raster {
        final int[] pixels, atlas;
        final int w, h;

        Raster(int w, int h, int[] atlas) {
            this.w = w;
            this.h = h;
            this.atlas = atlas;
            pixels = new int[w * h];
        }

        void paint(List<Vertex> vertices, Frame frame) {
            Arrays.fill(pixels, 0);
            for (int i = 0; i < vertices.size(); i += 4) {
                Vertex a = vertices.get(i), b = vertices.get(i + 1), c = vertices.get(i + 2), d = vertices.get(i + 3);
                triangle(a, b, c, frame);
                triangle(a, c, d, frame);
            }
        }

        // Top-left rule. Shared edges of translucent triangles must be blended exactly once.
        private static boolean inside(double edge, boolean include) {
            return edge > 0 || (edge == 0 && include);
        }
        private static boolean inclusive(double dx, double dy) {
            return dy < 0 || (dy == 0 && dx > 0);
        }
        private void triangle(Vertex a, Vertex b, Vertex c, Frame f) {
            double ax = (a.x - f.x) * f.zoom + w * .5, ay = (a.y - f.y) * f.zoom + h * .5;
            double bx = (b.x - f.x) * f.zoom + w * .5, by = (b.y - f.y) * f.zoom + h * .5;
            double cx = (c.x - f.x) * f.zoom + w * .5, cy = (c.y - f.y) * f.zoom + h * .5;
            double area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
            if (Math.abs(area) < 1e-9) return;
            double sign = Math.copySign(1, area);
            boolean edgeA = inclusive(sign * (cx - bx), sign * (cy - by));
            boolean edgeB = inclusive(sign * (ax - cx), sign * (ay - cy));
            boolean edgeC = inclusive(sign * (bx - ax), sign * (by - ay));
            int left = Math.max(0, (int)Math.floor(Math.min(ax, Math.min(bx, cx))));
            int top = Math.max(0, (int)Math.floor(Math.min(ay, Math.min(by, cy))));
            int right = Math.min(w, (int)Math.ceil(Math.max(ax, Math.max(bx, cx))));
            int bottom = Math.min(h, (int)Math.ceil(Math.max(ay, Math.max(by, cy))));
            for (int y = top; y < bottom; y++) {
                double py = y + .5;
                for (int x = left; x < right; x++) {
                    double px = x + .5;
                    double i = sign * ((cx - bx) * (py - by) - (cy - by) * (px - bx));
                    if (!inside(i, edgeA)) continue;
                    double j = sign * ((ax - cx) * (py - cy) - (ay - cy) * (px - cx));
                    if (!inside(j, edgeB)) continue;
                    double k = sign * ((bx - ax) * (py - ay) - (by - ay) * (px - ax));
                    if (!inside(k, edgeC)) continue;
                    double scale = 512 / (i * a.invZ + j * b.invZ + k * c.invZ);
                    int u = (int)((i * a.uZ + j * b.uZ + k * c.uZ) * scale);
                    int v = (int)((i * a.vZ + j * b.vZ + k * c.vZ) * scale);
                    int texel = atlas[512 * v + u];
                    if ((texel >>> 24) != 0) blendPixel(y * w + x, texel, a.tint);
                }
            }
        }

        // Premultiplied RGBA lets the same render resolve onto graphite or transparency.
        private void blendPixel(int index, int rgba, int tint) {
            int opacity = ((rgba >>> 24) * (tint >>> 24) + 127) / 255;
            int before = pixels[index], inv = 255 - opacity;
            int mixed = (opacity + ((before >>> 24) * inv + 127) / 255) << 24;
            for (int shift = 0; shift < 24; shift += 8) {
                int src = ((rgba >> shift & 255) * (tint >> shift & 255) + 127) / 255;
                mixed |= ((src * opacity + (before >> shift & 255) * inv + 127) / 255) << shift;
            }
            pixels[index] = mixed;
        }

        // The transparent corners of glow sprites are often wider than the sign.
        // Find the visible bounds at low resolution before the final high resolution pass.
        Frame visible(Frame f, int width, int height) {
            int left = w, top = h, right = -1, bottom = -1;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                if ((pixels[y * w + x] >>> 24) < 4) continue;
                left = Math.min(left, x); top = Math.min(top, y);
                right = Math.max(right, x); bottom = Math.max(bottom, y);
            }
            return Frame.fit(f.x + (left - w * .5) / f.zoom, f.y + (top - h * .5) / f.zoom,
                    f.x + (right + 1 - w * .5) / f.zoom, f.y + (bottom + 1 - h * .5) / f.zoom,
                    width, height, .78);
        }

        void resolve(int[] image, boolean transparent) {
            int count = SAMPLES * SAMPLES;
            for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) {
                int red = 0, green = 0, blue = 0, alpha = 0;
                for (int row = 0; row < SAMPLES; row++) {
                    int start = (y * SAMPLES + row) * w + x * SAMPLES;
                    for (int col = 0; col < SAMPLES; col++) {
                        int argb = pixels[start + col];
                        alpha += argb >>> 24;
                        red += argb >> 16 & 255;
                        green += argb >> 8 & 255;
                        blue += argb & 255;
                    }
                }
                int argb;
                if (alpha == 0 || (transparent && alpha <= count / 2)) argb = transparent ? 0 : GRAPHITE;
                else if (transparent) {
                    argb = ((alpha + count / 2) / count) << 24
                            | ((red * 255 + alpha / 2) / alpha) << 16
                            | ((green * 255 + alpha / 2) / alpha) << 8
                            | (blue * 255 + alpha / 2) / alpha;
                } else {
                    int den = 255 * count, bg = den - alpha;
                    argb = ((red * 255 + bg * (GRAPHITE >> 16 & 255) + den / 2) / den) << 16
                            | ((green * 255 + bg * (GRAPHITE >> 8 & 255) + den / 2) / den) << 8
                            | (blue * 255 + bg * (GRAPHITE & 255) + den / 2) / den;
                }
                image[y * WIDTH + x] = argb;
            }
        }
    }

    private static int[] atlas() throws IOException {
        try (InputStream in = Objects.requireNonNull(SpellPreview.class.getResourceAsStream(ATLAS), ATLAS)) {
            BufferedImage image = ImageIO.read(in);
            if (image == null || image.getWidth() != 512 || image.getHeight() != 512)
                throw new IOException("Expected a 512x512 spell atlas");
            return image.getRGB(0, 0, 512, 512, null, 0, 512);
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) throw new IllegalArgumentException("SpellPreview output-directory [--transparent] [--code=C09]");
        Path output = Files.createDirectories(Path.of(args[0]));
        String filter = null;
        boolean transparent = false;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--transparent")) transparent = true;
            else if (args[i].startsWith("--code=")) filter = args[i].substring(7);
            else throw new IllegalArgumentException("Unknown option " + args[i]);
        }
        ImageIO.setUseCache(false);
        int[] atlas = atlas();
        Raster draft = new Raster(WIDTH / 2, HEIGHT / 2, atlas);
        Raster full = new Raster(WIDTH * SAMPLES, HEIGHT * SAMPLES, atlas);
        BufferedImage png = new BufferedImage(WIDTH, HEIGHT,
                transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        int[] pixels = ((DataBufferInt)png.getRaster().getDataBuffer()).getData();
        Map<Integer, String> seen = new HashMap<>();
        int count = 0;
        System.out.println("code\tid\tcharge\tquads\tbytes");
        for (Catalog.Entry spell : Catalog.ALL) {
            if (filter != null && !spell.code().equalsIgnoreCase(filter)) continue;
            SpellPreview capture = new SpellPreview(spell);
            Frame geometry = capture.bounds(draft.w, draft.h);
            draft.paint(capture.vertices, geometry);
            Frame view = draft.visible(geometry, full.w, full.h);
            full.paint(capture.vertices, view);
            full.resolve(pixels, transparent);
            String other = seen.putIfAbsent(Arrays.hashCode(pixels), spell.code());
            if (other != null) System.err.println("Check duplicate frames: " + other + " / " + spell.code());
            Path file = output.resolve(spell.code() + "_" + spell.id() + ".png");
            if (!ImageIO.write(png, "PNG", file.toFile())) throw new IOException("No PNG writer available");
            System.out.printf(Locale.ROOT, "%s\t%s\t%.2f\t%d\t%d%n", spell.code(), spell.id(), charge(spell.id()),
                    capture.vertices.size() / 4, Files.size(file));
            count++;
        }
        if (count == 0) throw new IllegalArgumentException("Unknown spell code " + filter);
        System.err.println("Exported " + count + " spells, " + seen.size() + " distinct frames.");
    }
}
