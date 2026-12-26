package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** World-space strokes and swept volumes for the spell materials. */
final class SpellInk {
    private static final Vec3 Y = new Vec3(0, 1, 0);
    private static final Vec3 X = new Vec3(1, 0, 0);
    private final VertexConsumer out;
    private final Matrix4f pose;
    private final Vec3 camera;
    private final int tick;
    private final int fraction;

    SpellInk(VertexConsumer out, Matrix4f pose, Vec3 camera, float age) {
        this.out = out;
        this.pose = pose;
        this.camera = camera;
        tick = Mth.clamp((int) age, 0, 31);
        fraction = byteOf(age - tick);
    }

    static float ramp(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    static float sample(int key, int salt) {
        int bits = key * 0x1f123bb5 + salt * 0x5f356495;
        bits = (bits ^ (bits >>> 16)) * 0x45d9f3b;
        bits ^= bits >>> 16;
        return (bits & 0xffffff) / 16777216F;
    }

    static Vec3 perpendicular(Vec3 dir) {
        return dir.cross(Math.abs(dir.y) > 0.98 ? X : Y).normalize();
    }

    /** A camera-facing square containing an analytically drawn mark. */
    boolean mark(Vec3 center, float size, int layer, float seed, float alpha) {
        Vec3 c = center.subtract(camera);
        int opacity = byteOf(alpha * ramp(((float) c.length() - 0.16F) / 0.78F));
        if (opacity < 2 || size < 0.001F) return false;
        Vec3 view = c.normalize();
        Vec3 side = perpendicular(view);
        Vec3 u = side.scale(size);
        Vec3 v = side.cross(view).scale(size);
        int code = layer * 32 + tick;
        int tag = byteOf(seed);
        put(c.subtract(u).add(v), 0, -1, code, tag, opacity);
        put(c.add(u).add(v), 1, -1, code, tag, opacity);
        put(c.add(u).subtract(v), 1, 1, code, tag, opacity);
        put(c.subtract(u).subtract(v), 0, 1, code, tag, opacity);
        return true;
    }

    /** Joined, tapered stroke. A joint shares identical left and right vertices with its neighbour. */
    boolean stroke(Vec3[] path, float root, float tip, int layer, float seed, float alpha) {
        if (alpha < 0.008F || path.length < 2) return false;
        int code = layer * 32 + tick;
        int tag = byteOf(seed);
        Vec3 previousSide = null;
        Vec3 lastLeft = null, lastRight = null;
        float lastU = 0F, lastHalf = 0F;
        int lastOpacity = 0;
        boolean emitted = false;
        for (int i = 0; i < path.length; i++) {
            float u = i / (float) (path.length - 1);
            float half = root + (tip - root) * u;
            Vec3 c = path[i].subtract(camera);
            Vec3 tangent = path[Math.min(i + 1, path.length - 1)].subtract(path[Math.max(0, i - 1)]).normalize();
            Vec3 side = tangent.cross(c.normalize());
            if (side.lengthSqr() < 1.0E-6) {
                side = previousSide == null ? perpendicular(tangent) : previousSide;
            } else {
                side = side.normalize();
            }
            if (previousSide != null && side.dot(previousSide) < 0) side = side.scale(-1);
            Vec3 across = side.scale(half);
            Vec3 left = c.subtract(across), right = c.add(across);
            int opacity = byteOf(alpha * ramp(((float) c.length() - 0.24F) / 1.05F));
            if (i > 0 && (lastOpacity >= 2 || opacity >= 2)) {
                put(lastLeft, lastU, -lastHalf, code, tag, lastOpacity);
                put(left, u, -half, code, tag, opacity);
                put(right, u, half, code, tag, opacity);
                put(lastRight, lastU, lastHalf, code, tag, lastOpacity);
                emitted = true;
            }
            previousSide = side;
            lastLeft = left;
            lastRight = right;
            lastU = u;
            lastHalf = half;
            lastOpacity = opacity;
        }
        return emitted;
    }

    private static int byteOf(float value) {
        return Mth.clamp(Math.round(value * 255F), 0, 255);
    }

    /** Fixed world-space ring sections. UV.y >= 2 identifies a volume surface, not a billboard. */
    boolean tube(Vec3[] path, float root, float tip, int layer, float seed, float alpha, int sides) {
        if (alpha < 0.008F || path.length < 2) return false;
        sides = Mth.clamp(sides, 4, 12);
        int code = layer * 32 + tick, tag = byteOf(seed);
        Vec3[] previous = null;
        Vec3 previousAxis = null;
        float previousU = 0F;
        int previousAlpha = 0;
        boolean emitted = false;
        for (int i = 0; i < path.length; i++) {
            float u = i / (float) (path.length - 1);
            Vec3 tangent = path[Math.min(i + 1, path.length - 1)]
                    .subtract(path[Math.max(0, i - 1)]).normalize();
            if (tangent.lengthSqr() < 1.0E-8) return false;
            Vec3 side = previousAxis == null ? perpendicular(tangent)
                    : previousAxis.subtract(tangent.scale(previousAxis.dot(tangent))).normalize();
            if (side.lengthSqr() < 1.0E-8) side = perpendicular(tangent);
            Vec3 up = tangent.cross(side).normalize();
            float envelope = 0.06F + 0.94F * (float) Math.pow(Math.sin(Math.PI * u), 0.35);
            float half = (root + (tip - root) * u) * envelope;
            Vec3 center = path[i].subtract(camera);
            int opacity = byteOf(alpha * ramp(((float) center.length() - 0.24F) / 1.05F));
            Vec3[] ring = new Vec3[sides + 1];
            for (int j = 0; j <= sides; j++) {
                double angle = j * Math.PI * 2.0 / sides;
                ring[j] = center.add(side.scale(Math.cos(angle) * half))
                        .add(up.scale(Math.sin(angle) * half));
            }
            if (previous != null && (previousAlpha >= 2 || opacity >= 2)) {
                for (int j = 0; j < sides; j++) {
                    float a = 2F + j / (float) sides, b = 2F + (j + 1) / (float) sides;
                    put(previous[j], previousU, a, code, tag, previousAlpha);
                    put(ring[j], u, a, code, tag, opacity);
                    put(ring[j + 1], u, b, code, tag, opacity);
                    put(previous[j + 1], previousU, b, code, tag, previousAlpha);
                }
                emitted = true;
            }
            previous = ring;
            previousAxis = side;
            previousU = u;
            previousAlpha = opacity;
        }
        return emitted;
    }

    private void put(Vec3 point, float along, float across, int code, int tag, int alpha) {
        out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .setUv(along, across).setColor(code, fraction, tag, alpha);
    }
}
