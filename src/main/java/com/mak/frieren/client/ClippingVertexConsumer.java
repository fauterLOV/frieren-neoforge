package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

/**
 * A {@link VertexConsumer} that clips every quad or triangle against a plane
 * before passing it to the real buffer.
 *
 * Reelseiden splits a dying creature's model into two halves without shaders:
 * the renderer is simply run twice, each time through a wrapper that keeps
 * only the geometry on one side of the cut plane and discards the rest. The
 * clip is real geometry clipping (Sutherland–Hodgman): a quad that straddles
 * the plane is cut into a clean polygon, so the cut edge is straight instead
 * of following the model's original polygons.
 *
 * Because only vertices are touched, this works with any entity renderer that
 * draws through a {@code MultiBufferSource} — vanilla models, EMF/Fresh
 * Animations, armor and held-item layers — and needs no custom shader, so it
 * cannot conflict with Iris or Sodium.
 */
final class ClippingVertexConsumer implements VertexConsumer {
    private static final int MAX_POLY = 8;

    private final VertexConsumer delegate;
    private final double px, py, pz;
    private final double nx, ny, nz;
    private final int side;
    private final int primitive;

    private final V[] poly = new V[MAX_POLY];
    private final V[] out = new V[MAX_POLY + 2];
    private final double[] dist = new double[MAX_POLY];
    private int count;

    private boolean pending;
    private double cx, cy, cz;
    private int cr = 255, cg = 255, cb = 255, ca = 255;
    private float u, v;
    private int u1a, u1b, u2a, u2b;
    private float nx0, ny0 = 1F, nz0;

    ClippingVertexConsumer(VertexConsumer delegate, Vec3 point, Vec3 normal, int side, int primitive) {
        this.delegate = delegate;
        this.px = point.x;
        this.py = point.y;
        this.pz = point.z;
        this.nx = normal.x;
        this.ny = normal.y;
        this.nz = normal.z;
        this.side = side;
        this.primitive = primitive;
        for (int i = 0; i < MAX_POLY; i++) poly[i] = new V();
        for (int i = 0; i < MAX_POLY + 2; i++) out[i] = new V();
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        finish();
        cx = x;
        cy = y;
        cz = z;
        cr = cg = cb = ca = 255;
        u = v = 0F;
        u1a = u1b = u2a = u2b = 0;
        nx0 = 0F;
        ny0 = 1F;
        nz0 = 0F;
        pending = true;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        cr = red;
        cg = green;
        cb = blue;
        ca = alpha;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        u1a = u;
        u1b = v;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        u2a = u;
        u2b = v;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        nx0 = x;
        ny0 = y;
        nz0 = z;
        return this;
    }

    /** Commits the pending vertex; the next addVertex call (or flush) finishes it. */
    private void finish() {
        if (!pending) return;
        pending = false;
        V p = poly[count++];
        p.set(cx, cy, cz, cr, cg, cb, ca, u, v, u1a, u1b, u2a, u2b, nx0, ny0, nz0);
        if (count == primitive) {
            emitClipped();
            count = 0;
        }
    }

    /** Must be called after the renderer returns: commits the last vertex and drains the buffer. */
    void flush() {
        finish();
        if (count > 0) {
            // Incomplete primitive: forward it untouched so nothing is silently lost.
            for (int i = 0; i < count; i++) emit(poly[i]);
            count = 0;
        }
    }

    private void emitClipped() {
        for (int i = 0; i < primitive; i++) {
            V a = poly[i];
            dist[i] = side * ((a.x - px) * nx + (a.y - py) * ny + (a.z - pz) * nz);
        }
        int n = 0;
        for (int i = 0; i < primitive; i++) {
            int j = (i + 1) % primitive;
            V a = poly[i];
            V b = poly[j];
            double da = dist[i];
            double db = dist[j];
            if (da >= 0.0) out[n++].copy(a);
            if ((da >= 0.0) != (db >= 0.0)) {
                double t = da / (da - db);
                out[n++].lerp(a, b, t);
            }
        }
        if (n < 3) return;
        if (n == 3) {
            emitQuad(out[0], out[1], out[2], out[2]);
        } else if (n == 4) {
            emitQuad(out[0], out[1], out[2], out[3]);
        } else {
            emitQuad(out[0], out[1], out[2], out[3]);
            for (int i = 3; i < n - 1; i++) emitQuad(out[0], out[i], out[i + 1], out[i + 1]);
        }
    }

    private void emitQuad(V a, V b, V c, V d) {
        emit(a);
        emit(b);
        emit(c);
        emit(d);
    }

    private void emit(V p) {
        delegate.addVertex((float) p.x, (float) p.y, (float) p.z)
                .setColor(p.r, p.g, p.b, p.a)
                .setUv(p.u, p.v)
                .setUv1(p.u1a, p.u1b)
                .setUv2(p.u2a, p.u2b)
                .setNormal(p.nx, p.ny, p.nz);
    }

    private static final class V {
        double x, y, z;
        int r, g, b, a;
        float u, v;
        int u1a, u1b, u2a, u2b;
        float nx, ny, nz;

        void set(double x, double y, double z, int r, int g, int b, int a, float u, float v,
                 int u1a, int u1b, int u2a, int u2b, float nx, float ny, float nz) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            this.u = u;
            this.v = v;
            this.u1a = u1a;
            this.u1b = u1b;
            this.u2a = u2a;
            this.u2b = u2b;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
        }

        void copy(V o) {
            set(o.x, o.y, o.z, o.r, o.g, o.b, o.a, o.u, o.v, o.u1a, o.u1b, o.u2a, o.u2b, o.nx, o.ny, o.nz);
        }

        void lerp(V p, V q, double t) {
            float f = (float) t;
            x = p.x + (q.x - p.x) * t;
            y = p.y + (q.y - p.y) * t;
            z = p.z + (q.z - p.z) * t;
            r = (int) Math.round(p.r + (q.r - p.r) * t);
            g = (int) Math.round(p.g + (q.g - p.g) * t);
            b = (int) Math.round(p.b + (q.b - p.b) * t);
            a = (int) Math.round(p.a + (q.a - p.a) * t);
            u = p.u + (q.u - p.u) * f;
            v = p.v + (q.v - p.v) * f;
            u1a = (int) Math.round(p.u1a + (q.u1a - p.u1a) * t);
            u1b = (int) Math.round(p.u1b + (q.u1b - p.u1b) * t);
            u2a = (int) Math.round(p.u2a + (q.u2a - p.u2a) * t);
            u2b = (int) Math.round(p.u2b + (q.u2b - p.u2b) * t);
            nx = p.nx + (q.nx - p.nx) * f;
            ny = p.ny + (q.ny - p.ny) * f;
            nz = p.nz + (q.nz - p.nz) * f;
        }
    }
}
