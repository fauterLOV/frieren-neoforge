package com.mak.frieren.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Vector3f;

import java.io.Reader;

/** Validated Blockbench quads. Bounds, normalized UVs and normals are computed once per reload. */
record StaffMesh(Part body, Part head, Part gem, float unit, float shaftScale,
                 float centreY, float gemX, float gemY, float gemZ) {
    static final float HEIGHT = 2.56F;
    record Part(float[] vertices, Vector3f[] normals, float minY, float maxY) {
        boolean empty() { return vertices.length == 0; }

        float centre(int axis) {
            float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
            for (int index = axis; index < vertices.length; index += 5) {
                min = Math.min(min, vertices[index]);
                max = Math.max(max, vertices[index]);
            }
            return min * .5F + max * .5F;
        }
    }

    Vector3f gemCentre() {
        return new Vector3f(gemX, gemY, gemZ).mul(unit);
    }

    static StaffMesh read(Reader reader) {
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        float texture = root.has("texture") ? number(root.get("texture")) : 128;
        if (texture <= 0) throw new IllegalArgumentException("Expected a positive staff UV resolution");
        float shaftScale = root.has("shaftScale") ? number(root.get("shaftScale")) : 1;
        if (shaftScale <= 0 || shaftScale > 4) throw new IllegalArgumentException("Invalid staff shaft scale");
        Part body = part(root, "body", texture);
        Part head = part(root, "head", texture);
        Part gem = part(root, "gem", texture);
        if (body.empty() && head.empty()) throw new IllegalArgumentException("Empty staff mesh");
        float top = Math.max(body.maxY, Math.max(head.maxY, gem.maxY));
        float bottom = Math.min(body.minY, Math.min(head.minY, gem.minY));
        float unit = HEIGHT / (top - bottom);
        if (!Float.isFinite(unit) || unit <= 0) throw new IllegalArgumentException("Invalid staff height");
        float centreY = (bottom * .5F + top * .5F) * unit;
        return new StaffMesh(body, head, gem, unit, shaftScale, centreY, gem.empty() ? 0 : gem.centre(0),
                gem.empty() ? top : gem.centre(1), gem.empty() ? 0 : gem.centre(2));
    }

    private static float number(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !Float.isFinite(value.getAsFloat())) throw new IllegalArgumentException("Invalid staff number");
        return value.getAsFloat();
    }

    private static Part part(JsonObject root, String key, float texture) {
        JsonArray array = root.has(key) ? root.getAsJsonArray(key) : new JsonArray();
        if (array.size() % 20 != 0) throw new IllegalArgumentException("Incomplete staff quad in " + key);
        float[] v = new float[array.size()];
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < v.length; i++) {
            v[i] = number(array.get(i));
            if (i % 5 >= 3) {
                v[i] /= texture;
                if (!Float.isFinite(v[i])) throw new IllegalArgumentException("Invalid staff UV");
            } else if (i % 5 == 1) {
                min = Math.min(min, v[i]);
                max = Math.max(max, v[i]);
            }
        }
        Vector3f[] normals = new Vector3f[v.length / 20];
        for (int i = 0; i < v.length; i += 20) {
            // Cross the diagonals, so a triangle encoded with a repeated vertex works too.
            Vector3f n = new Vector3f(v[i+10] - v[i], v[i+11] - v[i+1], v[i+12] - v[i+2])
                    .cross(v[i+15] - v[i+5], v[i+16] - v[i+6], v[i+17] - v[i+7]);
            if (!Float.isFinite(n.lengthSquared())) throw new IllegalArgumentException("Invalid staff face");
            normals[i / 20] = n.lengthSquared() > 1e-20F ? n.normalize() : n.set(0, 1, 0);
        }
        return new Part(v, normals, min, max);
    }
}
