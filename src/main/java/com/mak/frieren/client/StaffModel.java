package com.mak.frieren.client;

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
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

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
    private static final ResourceLocation INVENTORY_ICON =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/item/staff_icon.png");

    /** Where a disk texture is registered. Fixed, so reloads do not leak ids. */
    private static final ResourceLocation DISK_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "dynamic_staff");

    private static final ResourceLocation JAR_MESH =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "staff/staff.json");

    public static final float BOTTOM = 0.0F;
    public static final float GRIP = 0.0F;

    private static StaffModel instance;
    private static boolean dirty;

    private StaffMesh mesh;
    private ResourceLocation texture = JAR_TEXTURE;
    private String source = "missing";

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

    public float unit() { return mesh == null ? StaffMesh.HEIGHT / 37.23F : mesh.unit(); }
    public float gemY() { return mesh == null ? 23.389436F : mesh.gemY(); }
    Vector3f gemCentre() { return mesh == null ? new Vector3f(0, gemY() * unit(), 0) : mesh.gemCentre(); }
    float centreY() { return mesh == null ? 0 : mesh.centreY(); }
    public ResourceLocation texture() { return texture; }

    /** Finite wooden shaft, excluding the ring/crystal; used by the hand solve. */
    public float shaftBottom() { return mesh == null || mesh.body().empty() ? -.4F : mesh.body().minY() * unit(); }
    public float shaftTop() { return mesh == null || mesh.body().empty() ? 1F : mesh.body().maxY() * unit(); }
    public String source() { return source; }
    public float heightBlocks() { return mesh == null ? 0 : StaffMesh.HEIGHT; }

    private static Path configMesh() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff").resolve("staff.json");
    }

    private static Path configTexture() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("staff").resolve("staff.png");
    }

    private static StaffModel load() {
        Path override = configMesh();
        StaffModel model = new StaffModel();
        if (Files.exists(override)) {
            try {
                byte[] bytes = Files.readAllBytes(override);
                // Earlier packs shipped a verbatim copy of the old model in config.
                // A user export, even with the same file name, still takes precedence.
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                if (hash.equals("4b07629511df3aab4b212d84c03b3400115726a61313e98e54368ad139234890")) {
                    FrierenMod.LOG.info("Using updated staff in place of unmodified legacy copy {}", override);
                } else {
                    model.mesh = StaffMesh.read(new StringReader(new String(bytes, StandardCharsets.UTF_8)));
                    model.source = override.toString();
                }
            } catch (Exception e) {
                FrierenMod.LOG.warn("Invalid staff mesh {}, using last good or bundled mesh", override, e);
                if (instance != null && instance.mesh != null) return instance;
            }
        }
        if (model.mesh == null) {
            try (InputStream in = StaffModel.class.getResourceAsStream("/assets/frieren/staff/staff.json")) {
                if (in == null) throw new IOException("Missing " + JAR_MESH);
                model.mesh = StaffMesh.read(new InputStreamReader(in, StandardCharsets.UTF_8));
                model.source = "jar:" + JAR_MESH;
            } catch (Exception e) {
                FrierenMod.LOG.warn("Could not load the bundled staff mesh", e);
                return instance == null ? model : instance;
            }
        }
        model.texture = model.resolveTexture();
        FrierenMod.LOG.info("Staff mesh: {} ({} blocks, unit={})", model.source, model.heightBlocks(), model.unit());
        return model;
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

    /** External mesh and atlas overrides still show their own 3D preview. */
    boolean renderIcon(PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (!source.startsWith("jar:") || !JAR_TEXTURE.equals(texture)) return false;
        VertexConsumer icon = buffer.getBuffer(RenderType.entityCutoutNoCull(INVENTORY_ICON));
        for (int corner = 0; corner < 4; corner++) {
            float x = corner == 1 || corner == 2 ? 1 : 0;
            float y = corner >= 2 ? 1 : 0;
            icon.addVertex(pose.last().pose(), x, y, .5F)
                    .setColor(0xFFFFFFFF).setUv(x, 1 - y).setOverlay(overlay).setLight(light)
                    .setNormal(pose.last(), 0, 0, 1);
        }
        return true;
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
        if (mesh == null) return;
        if (!mesh.body().empty()) {
            pose.pushPose();
            float width = shaftThickness * mesh.shaftScale();
            pose.scale(width, 1.0F, width);
            draw(pose, buffer, light, mesh.body());
            pose.popPose();
        }
        draw(pose, buffer, light, mesh.head());
        draw(pose, buffer, light, mesh.gem());
    }

    private void draw(PoseStack pose, MultiBufferSource buffer, int light, StaffMesh.Part part) {
        if (part.empty()) return;
        float[] quads = part.vertices();
        float unit = mesh.unit();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        Matrix4f matrix = pose.last().pose();

        for (int i = 0; i < quads.length; i += 20) {
            var normal = part.normals()[i / 20];
            for (int vertex = 0; vertex < 4; vertex++) {
                int b = i + vertex * 5;

                consumer.addVertex(matrix,
                                quads[b] * unit,
                                quads[b + 1] * unit,
                                quads[b + 2] * unit)
                        .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                        .setUv(quads[b + 3], quads[b + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose.last(), normal.x, normal.y, normal.z);
            }
        }
    }
}
