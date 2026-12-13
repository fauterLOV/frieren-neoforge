package com.mak.frieren.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Her staff, straight out of the Blockbench mesh.
 *
 * The file is a flat list of quads with UVs, so nothing here needs a model
 * loader: it is drawn as-is with the cleaned texture.
 *
 * The mesh is swappable without a rebuild. Drop a Blockbench export at
 * {@code config/frieren/staff/staff.json} — and optionally {@code staff.png}
 * next to it — and it replaces the one inside the jar. Nothing else has to be
 * retuned: the unit scale, the gem pivot and the texture all come from the file
 * that was actually loaded, so a re-export keeps the same in-world height even
 * if the model's own units change.
 */
public final class StaffModel {

    /** The texture shipped in the jar. */
    private static final ResourceLocation JAR_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/staff.png");

    /** Where a disk texture is registered. Fixed, so reloads do not leak ids. */
    private static final ResourceLocation DISK_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "dynamic_staff");

    private static final ResourceLocation JAR_MESH =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "staff/staff.json");

    /**
     * How tall the staff should be in blocks. The mesh is rescaled to this
     * whatever its own units are, so a re-export cannot silently change the size.
     */
    private static final float TARGET_HEIGHT = 2.56F;

    public static final float BOTTOM = 0.0F;
    public static final float GRIP = 0.0F;

    private static StaffModel instance;
    private static boolean dirty;

    /** Gem centre along +Y, in model units. The beam starts here. */
    private float gemY;

    /** Blocks per model unit, derived from the mesh extent. */
    private float unit;

    private ResourceLocation texture = JAR_TEXTURE;
    private String source = "jar";

    private float[] body = new float[0];
    private float[] head = new float[0];
    private float[] gem = new float[0];
    private float textureSize = 128.0F;

    private StaffModel() {}

    public static StaffModel get() {
        if (instance == null || dirty) {
            instance = load();
            dirty = false;
        }
        return instance;
    }

    /**
     * The mesh if it is already loaded, without ever triggering a read.
     *
     * Reading touches the texture manager, which belongs to the render thread, so
     * anything running on the command thread has to use this instead of get().
     */
    public static StaffModel peek() {
        return dirty ? null : instance;
    }

    /**
     * Drops the cached mesh and texture. Cheap to call: the actual read happens on
     * the next render, on the render thread, so a command can request it safely.
     */
    public static void reload() {
        dirty = true;
    }

    public float unit() { return unit; }
    public float gemY() { return gemY; }
    public ResourceLocation texture() { return texture; }

    /** Finite wooden shaft, excluding the ring/crystal; used by the hand solve. */
    public float shaftBottom() { return shaftExtent(false); }
    public float shaftTop() { return shaftExtent(true); }

    private float shaftExtent(boolean top) {
        float value = top ? -Float.MAX_VALUE : Float.MAX_VALUE;
        for (int i = 1; i < body.length; i += 5) {
            value = top ? Math.max(value, body[i]) : Math.min(value, body[i]);
        }
        return body.length == 0 ? (top ? 1.0F : -0.4F) : value * unit;
    }

    /** Where the mesh came from, for /frieren staff info. */
    public String source() { return source; }

    /** Height in blocks, for the info line. */
    public float heightBlocks() { return (top() - bottom()) * unit; }

    private float top() {
        float max = -Float.MAX_VALUE;
        boolean first = true;
        for (float[] group : new float[][]{body, head, gem}) {
            for (int i = 1; i < group.length; i += 5) {
                max = first ? group[i] : Math.max(max, group[i]);
                first = false;
            }
        }
        return first ? 0.0F : max;
    }

    private float bottom() {
        float min = Float.MAX_VALUE;
        boolean first = true;
        for (float[] group : new float[][]{body, head, gem}) {
            for (int i = 1; i < group.length; i += 5) {
                min = first ? group[i] : Math.min(min, group[i]);
                first = false;
            }
        }
        return first ? 0.0F : min;
    }

    private static Path configMesh() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff").resolve("staff.json");
    }

    private static Path configTexture() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff").resolve("staff.png");
    }

    private static StaffModel load() {
        StaffModel model = new StaffModel();

        Path override = configMesh();
        boolean fromDisk = Files.exists(override);

        try (InputStream in = fromDisk ? Files.newInputStream(override)
                : StaffModel.class.getResourceAsStream("/assets/frieren/staff/staff.json")) {

            if (in == null) {
                FrierenMod.LOG.warn("Staff mesh is missing from the jar");
                model.unit = TARGET_HEIGHT / 130.4F;
                model.gemY = 79.8F;
                return model;
            }

            model.source = fromDisk ? override.toString() : "jar:" + JAR_MESH;

            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                model.textureSize = root.has("texture") ? root.get("texture").getAsFloat() : 128.0F;

                model.body = read(root, "body");
                model.head = read(root, "head");
                model.gem = read(root, "gem");
            }
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read the staff mesh, keeping the last good one", e);
            if (instance != null) return instance;
        }

        model.unit = model.deriveUnit();
        model.gemY = model.deriveGemY();
        model.texture = model.resolveTexture();

        FrierenMod.LOG.info("Staff mesh: {} ({} blocks, unit={})",
                model.source, String.format(java.util.Locale.ROOT, "%.2f", model.heightBlocks()),
                String.format(java.util.Locale.ROOT, "%.5f", model.unit));

        return model;
    }

    /**
     * Blocks per unit. The mesh is rescaled so it is always TARGET_HEIGHT tall,
     * which is what keeps a re-export from silently growing or shrinking her.
     */
    private float deriveUnit() {
        float extent = top() - bottom();
        if (extent < 1.0F) return TARGET_HEIGHT / 130.4F;
        return TARGET_HEIGHT / extent;
    }

    /** Gem centre, so the beam follows a remodelled staff instead of a constant. */
    private float deriveGemY() {
        if (gem.length == 0) return 79.8F;

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (int i = 1; i < gem.length; i += 5) {
            min = Math.min(min, gem[i]);
            max = Math.max(max, gem[i]);
        }
        return (min + max) * 0.5F;
    }

    /**
     * A staff.png next to the override mesh replaces the texture too, so a
     * remodelled staff does not have to reuse the old UV layout's palette.
     */
    private ResourceLocation resolveTexture() {
        Path png = configTexture();
        if (!Files.exists(png)) return JAR_TEXTURE;

        try (InputStream in = Files.newInputStream(png)) {
            NativeImage image = NativeImage.read(in);
            TextureManager manager = Minecraft.getInstance().getTextureManager();
            manager.release(DISK_TEXTURE);
            manager.register(DISK_TEXTURE, new DynamicTexture(image));
            return DISK_TEXTURE;
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read the staff texture override, using the jar one", e);
            return JAR_TEXTURE;
        }
    }

    private static float[] read(JsonObject root, String key) {
        if (!root.has(key)) return new float[0];

        JsonArray array = root.getAsJsonArray(key);
        float[] data = new float[array.size()];
        int index = 0;
        for (JsonElement value : array) data[index++] = value.getAsFloat();
        return data;
    }

    /** Draws the staff at the current pose origin, standing on the Y axis. */
    public void render(PoseStack pose, MultiBufferSource buffer, int light) {
        renderWith(pose, buffer, light, StaffRenderConfig.thickness);
    }

    /**
     * Same, but the shaft can be thinned on its own.
     *
     * The reference has a slim shaft and a wide ring; scaling the whole model on X
     * and Z shrank the ring as well, which made the top look pinched. Only the
     * shaft takes the extra thinning now.
     */
    public void renderWith(PoseStack pose, MultiBufferSource buffer, int light, float shaftThickness) {
        if (body.length == 0 && head.length == 0) return;

        if (body.length > 0) {
            pose.pushPose();
            pose.scale(shaftThickness, 1.0F, shaftThickness);
            draw(pose, buffer, light, body);
            pose.popPose();
        }

        if (head.length > 0) {
            draw(pose, buffer, light, head);

            if (gem.length > 0) {
                draw(pose, buffer, light, gem);
            }
        }
    }

    private void draw(PoseStack pose, MultiBufferSource buffer, int light, float[] quads) {
        if (quads.length == 0) return;

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        Matrix4f matrix = pose.last().pose();

        for (int i = 0; i < quads.length; i += 20) {
            for (int vertex = 0; vertex < 4; vertex++) {
                int b = i + vertex * 5;

                consumer.addVertex(matrix,
                                quads[b] * unit,
                                quads[b + 1] * unit,
                                quads[b + 2] * unit)
                        .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                        .setUv(quads[b + 3] / textureSize, quads[b + 4] / textureSize)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(0.0F, 1.0F, 0.0F);
            }
        }
    }
}
