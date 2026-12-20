package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * A {@link MultiBufferSource} that clips everything drawn through it against a
 * plane. Reelseiden passes one of these per half of a sliced creature to the
 * creature's normal renderer.
 */
final class ClippingBufferSource implements MultiBufferSource {
    private final MultiBufferSource delegate;
    private final Vec3 point;
    private final Vec3 normal;
    private final int side;
    private final Map<RenderType, ClippingVertexConsumer> clipped = new HashMap<>();
    private final Map<RenderType, VertexConsumer> direct = new HashMap<>();

    ClippingBufferSource(MultiBufferSource delegate, Vec3 point, Vec3 normal, int side) {
        this.delegate = delegate;
        this.point = point;
        this.normal = normal;
        this.side = side;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        VertexFormat.Mode mode = type.mode();
        if (mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLES) {
            return direct.computeIfAbsent(type, delegate::getBuffer);
        }
        return clipped.computeIfAbsent(type, t -> new ClippingVertexConsumer(delegate.getBuffer(t), point, normal, side,
                mode == VertexFormat.Mode.QUADS ? 4 : 3));
    }

    /** Commits the last vertex and drains every clipped buffer; call once after rendering. */
    void flush() {
        for (ClippingVertexConsumer consumer : clipped.values()) consumer.flush();
    }
}
