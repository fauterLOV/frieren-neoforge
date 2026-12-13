package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** A finely tiled, slightly bowed surface on the addon's own projected plane. */
public final class HoneycombWard {
    private static final float CELL = .238F;
    private static final float[] X = {.8660254F, 0, -.8660254F, -.8660254F, 0, .8660254F};
    private static final float[] Y = {.5F, 1, .5F, -.5F, -1, -.5F};
    private static final RenderType SURFACE = RenderType.create("frieren_ward", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES, 262144, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    private record Cell(float x, float y, float radius, float variation) {}

    // Resolve the optional visual API once. Missing/incompatible addons keep their renderer.
    private record Api(Method owner, Method pose, Method center, Method right, Method up, Method normal,
                       Method age, Method fade, Method capacity, Method hit, Method hitAge, List<Cell> cells) {
        static Api bind(Class<?> type) throws ReflectiveOperationException {
            Method pose = type.getMethod("visualPose", float.class);
            Class<?> frame = pose.getReturnType();
            Method inside = type.getMethod("inside", double.class, double.class);
            List<Cell> cells = new ArrayList<>();
            // Only sample the server's coverage when building the mesh. The fine
            // tiles follow the stepped outline of the original 19 collision cells.
            for (int r = -7; r <= 7; r++) for (int q = -9; q <= 9; q++) {
                float x = (q + .5F * r) * CELL * 1.7320508F, y = r * CELL * 1.5F;
                if ((boolean) inside.invoke(null, (double)x, (double)y)) {
                    cells.add(new Cell(x, y, (float)Math.hypot(x, y), (float)Math.sin(q * 73 + r * 17)));
                }
            }
            if (cells.isEmpty()) throw new IllegalStateException("Empty barrier footprint");
            FrierenMod.LOG.info("Honeycomb ward: {} cells on addon footprint", cells.size());
            return new Api(type.getMethod("owner"), pose, frame.getMethod("center"), frame.getMethod("right"),
                    frame.getMethod("up"), frame.getMethod("normal"), type.getMethod("age", float.class),
                    type.getMethod("fade", float.class), type.getMethod("capacity"), type.getMethod("visualHit", frame),
                    type.getMethod("hitAge", float.class), List.copyOf(cells));
        }
    }

    private static Api api;
    private static boolean unavailable;

    private HoneycombWard() {}

    public static boolean render(Entity ward, float partial, PoseStack stack, MultiBufferSource buffers) {
        if (unavailable) return false;
        try {
            if (api == null) api = Api.bind(ward.getClass());
            Object caster = api.owner.invoke(ward);
            if (!(caster instanceof FrierenEntity || caster instanceof Player)) return false;
            float fade = (float)api.fade.invoke(ward, partial);
            if (fade <= 0) return true;
            Object frame = api.pose.invoke(ward, partial);
            Vec3 right = (Vec3)api.right.invoke(frame), up = (Vec3)api.up.invoke(frame);
            Vec3 normal = (Vec3)api.normal.invoke(frame), center = (Vec3)api.center.invoke(frame);
            Vec3 offset = center.subtract(ward.getPosition(partial));
            Vec3 hit = (Vec3)api.hit.invoke(ward, frame);
            float hitAge = (float)api.hitAge.invoke(ward, partial);
            float age = (float)api.age.invoke(ward, partial);
            float dissolve = (float)api.capacity.invoke(ward) <= 0 ? 1 - fade : 0;
            Minecraft mc = Minecraft.getInstance();
            boolean through = mc.getCameraEntity() == caster && mc.options.getCameraType().isFirstPerson();
            Matrix4f plane = new Matrix4f(stack.last().pose()).mul(new Matrix4f(
                    (float)right.x, (float)right.y, (float)right.z, 0,
                    (float)up.x, (float)up.y, (float)up.z, 0,
                    (float)normal.x, (float)normal.y, (float)normal.z, 0,
                    (float)offset.x, (float)offset.y, (float)offset.z, 1));
            var out = buffers.getBuffer(SURFACE);
            float hx = (float)hit.dot(right), hy = (float)hit.dot(up);
            var ground = groundBelow(ward, center);
            for (Cell cell : api.cells) {
                float open = StaffPoseMath.ease((age - cell.radius * 1.55F - cell.variation * .4F) / 3F);
                if (open <= 0) continue;
                // A short local change in edge brightness only, no white overlay or flash.
                float dx = cell.x - hx, dy = cell.y - hy;
                float contact = Mth.clamp(1 - hitAge / 7, 0, 1) * Math.max(0, 1 - (dx*dx + dy*dy) / .72F);
                float alpha = fade * open * (through ? .41F : 1);
                float edge = .79F + .07F * cell.variation + .14F * contact;
                float fill = .15F + .055F * cell.variation + .065F * cell.radius;
                float scatter = 1 + dissolve * .24F;
                float x = cell.x * scatter, y = cell.y * scatter, z = dissolve * cell.variation * .55F;
                float radius = CELL * open * (1 - dissolve);
                if (!ground.isEmpty()) {
                    // Use the curved surface, not the flat spell plane. Fold the last
                    // row into whole cells instead of cutting through their borders.
                    Vec3 point = center.add(right.scale(x)).add(up.scale(y)).add(normal.scale(bow(x, y, z)));
                    double gap = clearance(ground, point);
                    float fit = Mth.clamp((float)((gap - .045) / (radius * 1.04)), 0, 1);
                    if (fit < .28F) continue;
                    radius *= fit;
                    alpha *= StaffPoseMath.ease((fit - .28F) / .62F);
                }
                tile(out, plane, x, y, z, radius, alpha * fill, alpha * edge);
            }
            return true;
        } catch (ReflectiveOperationException | ClassCastException | IllegalStateException e) {
            unavailable = true;
            FrierenMod.LOG.warn("Using the addon's standard ward renderer", e);
            return false;
        }
    }

    /** A small column of real collision boxes, including stairs, slabs and snow.
     *  A surface above the shield's centre is a ceiling, not a floor. */
    private static List<AABB> groundBelow(Entity ward, Vec3 center) {
        var floor = new ArrayList<AABB>();
        var area = new AABB(center.x - 3, center.y - 3.25, center.z - 3,
                center.x + 3, center.y + .01, center.z + 3);
        for (var shape : ward.level().getBlockCollisions(ward, area)) {
            shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                if (y1 <= center.y + .01) floor.add(new AABB(x0, y0, z0, x1, y1, z1));
            });
        }
        return floor;
    }

    private static double clearance(List<AABB> ground, Vec3 point) {
        double floor = Double.NEGATIVE_INFINITY;
        for (AABB box : ground) {
            if (point.x + CELL < box.minX || point.x - CELL > box.maxX
                    || point.z + CELL < box.minZ || point.z - CELL > box.maxZ) continue;
            floor = Math.max(floor, box.maxY);
        }
        return point.y - floor;
    }

    private static float bow(float x, float y, float z) {
        return z - .035F * (x*x + y*y);
    }

    private static void tile(VertexConsumer out, Matrix4f plane, float x, float y, float z,
                             float radius, float fill, float edge) {
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            float ax = X[i] * radius, ay = Y[i] * radius, bx = X[j] * radius, by = Y[j] * radius;
            vertex(out, plane, x, y, z, 0x1826AB, fill);
            vertex(out, plane, x + ax*.84F, y + ay*.84F, z, 0x1B67E6, fill);
            vertex(out, plane, x + bx*.84F, y + by*.84F, z, 0x1B67E6, fill);
            rim(out, plane, x, y, z, ax, ay, bx, by, .84F, .959F, 0x1B67E6, 0x32DFFF, fill, edge*.68F);
            rim(out, plane, x, y, z, ax, ay, bx, by, .959F, 1, 0x85F5FF, 0xF0FFFF, edge, edge);
        }
    }

    private static void rim(VertexConsumer out, Matrix4f p, float x, float y, float z,
                            float ax, float ay, float bx, float by, float inner, float outer,
                            int from, int to, float a, float b) {
        vertex(out,p,x+ax*inner,y+ay*inner,z,from,a);
        vertex(out,p,x+ax*outer,y+ay*outer,z,to,b);
        vertex(out,p,x+bx*outer,y+by*outer,z,to,b);
        vertex(out,p,x+bx*outer,y+by*outer,z,to,b);
        vertex(out,p,x+bx*inner,y+by*inner,z,from,a);
        vertex(out,p,x+ax*inner,y+ay*inner,z,from,a);
    }

    private static void vertex(VertexConsumer out, Matrix4f plane, float x, float y, float z, int rgb, float alpha) {
        // Bend at shared vertices so the edges of adjacent cells always meet.
        out.addVertex(plane, x, y, bow(x,y,z)).setColor(rgb | (Mth.clamp((int)(alpha*255),0,255) << 24));
    }
}
