package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Shared curved-beam mesh builder. The path and profile are deliberately
 * separate from a spell's gameplay so the same beam language can be reused by
 * Zoltraak, Three Spears, Sharp Wire, and later spells with their own silhouettes.
 *
 * UV = path fraction and signed transverse distance in world units. Colour:
 * red = age, green = path span, blue = fractional tick, alpha = energy.
 */
public final class SpellBeamRenderer {
    private SpellBeamRenderer() {}

    public record Path(Vec3 start, Vec3 controlA, Vec3 controlB, Vec3 end, int segments) {
        public Path {
            if (start == null || controlA == null || end == null) {
                throw new IllegalArgumentException("Beam path points cannot be null");
            }
            segments = Math.max(4, segments);
        }

        public static Path quadratic(Vec3 start, Vec3 control, Vec3 end, int segments) {
            return new Path(start, control, null, end, segments);
        }

        public static Path cubic(Vec3 start, Vec3 controlA, Vec3 controlB, Vec3 end, int segments) {
            return new Path(start, controlA, controlB, end, segments);
        }

        public Vec3 at(float t) {
            float u = 1.0F - t;
            if (controlB == null) {
                return start.scale(u * u).add(controlA.scale(2.0F * u * t)).add(end.scale(t * t));
            }
            return start.scale(u * u * u)
                    .add(controlA.scale(3.0F * u * u * t))
                    .add(controlB.scale(3.0F * u * t * t))
                    .add(end.scale(t * t * t));
        }
    }

    /** Width values are relative to the spell's world scale. */
    public record Profile(float start, float middle, float end, float bulge, float taper) {
        public static final Profile ZOLTRAAK = new Profile(0.34F, 1.20F, 0.24F, 1.0F, 1.02F);
        public static final Profile RAPID = new Profile(0.28F, 1.05F, 0.20F, 1.0F, 1.04F);
        public static final Profile GREAT = new Profile(0.46F, 1.42F, 0.30F, 1.0F, 1.0F);

        public float halfWidth(float t, float scale, float widthMultiplier) {
            t = Math.max(0.0F, Math.min(1.0F, t));
            float front = start + (middle - start) * smooth(t * 2.0F);
            float back = middle + (end - middle) * smooth((t - 0.5F) * 2.0F);
            float value = t < 0.5F ? front : back;
            float envelope = (float) Math.pow(Math.sin(Math.PI * Math.min(1.0F, t * taper)), 2.16);
            return 0.44F * scale * widthMultiplier * (value * 0.55F + envelope * 0.45F * bulge);
        }

        private static float smooth(float t) {
            t = Math.max(0.0F, Math.min(1.0F, t));
            return t * t * (3.0F - 2.0F * t);
        }
    }

    /** Points must be camera-relative. Adjacent quads share both positions at each seam. */
    public static int render(VertexConsumer consumer, Matrix4f matrix, Path path, Vec3 up,
                             float scale, float widthMultiplier, Profile profile,
                             float age, float energy) {
        if (consumer == null || matrix == null || path == null || up == null || energy <= 0.01F) {
            return 0;
        }
        Vec3 previous = path.start();
        float previousHalf = profile.halfWidth(0.0F, scale, widthMultiplier);
        Vec3 point = path.at(1.0F / path.segments());
        Vec3 side = ribbonSide(point.subtract(previous), previous, up, null);
        float span = (float) path.start().distanceTo(path.end());
        int ageByte = Math.max(0, Math.min(255, (int) age));
        int fractionByte = byteValue(age - ageByte);
        int energyByte = byteValue(energy);
        int spanByte = byteValue(span / 128.0F);
        int quads = 0;

        for (int i = 1; i <= path.segments(); i++) {
            float t = i / (float) path.segments();
            Vec3 next = i == path.segments() ? point : path.at((i + 1) / (float) path.segments());
            float half = profile.halfWidth(t, scale, widthMultiplier);
            if (point.distanceToSqr(previous) < 1.0E-8) {
                previous = point;
                point = next;
                previousHalf = half;
                continue;
            }
            Vec3 nextSide = ribbonSide(next.subtract(previous), point, up, side);
            float u0 = (i - 1) / (float) path.segments();
            Vec3 a0 = previous.add(side.scale(previousHalf));
            Vec3 b0 = previous.subtract(side.scale(previousHalf));
            Vec3 a1 = point.add(nextSide.scale(half));
            Vec3 b1 = point.subtract(nextSide.scale(half));
            vertex(consumer, matrix, a0, u0, -previousHalf, ageByte, spanByte, fractionByte, energyByte);
            vertex(consumer, matrix, a1, t, -half, ageByte, spanByte, fractionByte, energyByte);
            vertex(consumer, matrix, b1, t, half, ageByte, spanByte, fractionByte, energyByte);
            vertex(consumer, matrix, b0, u0, previousHalf, ageByte, spanByte, fractionByte, energyByte);
            previous = point;
            point = next;
            side = nextSide;
            previousHalf = half;
            quads++;
        }
        return quads;
    }

    private static Vec3 ribbonSide(Vec3 tangent, Vec3 position, Vec3 up, Vec3 previous) {
        Vec3 direction = tangent.normalize();
        Vec3 side = direction.cross(position.normalize());
        if (side.lengthSqr() < 1.0E-6) {
            if (previous != null) return previous;
            side = direction.cross(up);
            if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        }
        side = side.normalize();
        return previous != null && side.dot(previous) < 0.0 ? side.scale(-1.0) : side;
    }

    private static int byteValue(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255.0F)));
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 p, float u, float v,
                               int age, int span, int fraction, int energy) {
        consumer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .setUv(u, v)
                .setColor(age, span, fraction, energy);
    }
}
