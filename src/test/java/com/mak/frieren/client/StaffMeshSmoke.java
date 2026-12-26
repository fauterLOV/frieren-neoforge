package com.mak.frieren.client;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Checks the shipped geometry, including the part boundary affected by shaft scaling. */
public final class StaffMeshSmoke {
    private StaffMeshSmoke() {}

    public static void verify() {
        StaffMesh mesh;
        java.awt.image.BufferedImage atlas;
        try (var in = StaffMeshSmoke.class.getResourceAsStream("/assets/frieren/staff/staff.json")) {
            if (in == null) throw new AssertionError("Staff not in resource output");
            mesh = StaffMesh.read(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        try (var in = StaffMeshSmoke.class.getResourceAsStream("/assets/frieren/textures/entity/staff.png")) {
            if (in == null) throw new AssertionError("Missing staff atlas");
            atlas = ImageIO.read(in);
            if (atlas == null || atlas.getWidth() != 360 || atlas.getHeight() != 360)
                throw new AssertionError("Expected a 360 x 360 staff atlas");
        } catch (java.io.IOException exception) { throw new AssertionError(exception); }
        try (var in = StaffMeshSmoke.class.getResourceAsStream("/assets/frieren/textures/item/staff_icon.png")) {
            if (in == null) throw new AssertionError("Missing inventory icon");
            var icon = ImageIO.read(in);
            if (icon == null || icon.getWidth() != 32 || icon.getHeight() != 32 || !icon.getColorModel().hasAlpha())
                throw new AssertionError("Expected a transparent 32 x 32 staff icon");
            for (int y = 0; y < 32; y++) {
                boolean occupied = false;
                for (int x = 0; x < 32; x++) {
                    if (icon.getRGB(x, y) >>> 24 == 0) continue;
                    if (x == 0 || x == 31 || y == 0 || y == 31) throw new AssertionError("Clipped inventory icon");
                    occupied = true;
                }
                if (y > 0 && y < 31 && !occupied) throw new AssertionError("Gap in inventory icon at " + y);
            }
        } catch (java.io.IOException exception) { throw new AssertionError(exception); }
        close(mesh.shaftScale() * .5F, 1, "Default shaft width multiplier");
        close(mesh.body().minY() * mesh.unit(), StaffGripPose.SHAFT_MIN, "Grip to foot");
        close(mesh.head().maxY() * mesh.unit() - mesh.centreY(), StaffMesh.HEIGHT / 2, "Display pivot");
        float[] body = mesh.body().vertices();
        int sides = 0;
        float scale = 37.23F / 647;
        // Count only the core crossing the grip. Short bands meet it at its ends.
        if (mesh.body().maxY() * mesh.unit() < StaffGripPose.SHAFT_MAX)
            throw new AssertionError("Support hand above shaft");
        for (int face = 0; face < body.length; face += 20) {
            float bottom = Float.POSITIVE_INFINITY, top = Float.NEGATIVE_INFINITY;
            for (int index = face; index < face + 20; index += 5) {
                bottom = Math.min(bottom, body[index + 1]);
                top = Math.max(top, body[index + 1]);
            }
            if (top <= 0 || bottom >= 0) continue;
            for (int index = face; index < face + 20; index += 5) {
                close(Math.abs(body[index]), 8.35F * scale, "Shaft half width");
                close(Math.abs(body[index + 2]), 8.35F * scale, "Shaft half depth");
            }
            close(top - bottom, 344 * scale, "Shaft centre length");
            sides++;
        }
        if (sides != 4) throw new AssertionError("Expected one shaft through the grip");
        if (mesh.gem().normals().length != 30) throw new AssertionError("Expected a ruby with four bevels");
        var anchor = mesh.gemCentre().div(mesh.unit());
        close(anchor.x, 0, "Ruby X");
        close(anchor.y, 23.389436F, "Ruby Y");
        close(anchor.z, 0, "Ruby Z");
        float[] ruby = mesh.gem().vertices();
        float rx = 0, ry = 0, rz = 0;
        for (int index = 0; index < ruby.length; index += 5) {
            rx = Math.max(rx, Math.abs(ruby[index] - anchor.x));
            ry = Math.max(ry, Math.abs(ruby[index + 1] - anchor.y));
            rz = Math.max(rz, Math.abs(ruby[index + 2] - anchor.z));
        }
        close(rx, 28.5F * scale, "Ruby half width");
        close(ry, 26.8F * scale, "Ruby half height");
        close(rz, 14.2F * scale, "Ruby half depth");
        for (var p : new StaffMesh.Part[]{mesh.body(), mesh.head(), mesh.gem()}) {
            for (var n:p.normals()) if (Math.abs(n.lengthSquared()-1)>1e-5F) throw new AssertionError("Bad normal");
            float[] v=p.vertices();
            for (int i=0; i<v.length; i+=20) {
                int x1 = Math.round(v[i+3]*atlas.getWidth()), x2 = Math.round(v[i+13]*atlas.getWidth());
                int y1 = Math.round(v[i+4]*atlas.getHeight()), y2 = Math.round(v[i+14]*atlas.getHeight());
                if (x1 == x2 || y1 == y2) throw new AssertionError("Collapsed UV at quad " + i/20);
                for (int x=Math.min(x1,x2); x<Math.max(x1,x2); x++) {
                    for (int y=Math.min(y1,y2); y<Math.max(y1,y2); y++) {
                        if ((atlas.getRGB(x,y) >>> 24) != 255)
                            throw new AssertionError("Transparent atlas sample at " + x + ", " + y);
                    }
                }
            }
            for (int i=0;i<v.length;i+=5) {
                if (v[i+3]<0 || v[i+3]>1 || v[i+4]<0 || v[i+4]>1) throw new AssertionError("Off-atlas UV");
            }
        }
        if (mesh.gem().empty() || !(mesh.gemY() > mesh.body().maxY())) throw new AssertionError("Bad gem pivot");
        String custom = """
                {"body":[0,0,0,0,0, 1,0,0,0,0, 1,1,0,0,0, 0,1,0,0,0],
                 "gem":[-3,1,2,0,0, -2,1,2,0,0, -2,2,2,0,0, -3,2,2,0,0]}
                """;
        StaffMesh legacy = StaffMesh.read(new StringReader(custom));
        close(legacy.shaftScale(), 1, "Legacy shaft multiplier");
        var offset = legacy.gemCentre();
        close(offset.x, -2.5F * legacy.unit(), "Custom gem X");
        close(offset.y, 1.5F * legacy.unit(), "Custom gem Y");
        close(offset.z, 2 * legacy.unit(), "Custom gem Z");
        for (String broken : new String[]{"{}", "{\"texture\":0}", "{\"body\":[0,1,2,3,4]}",
                custom.replace("{", "{\"shaftScale\":0,")}) {
            try { StaffMesh.read(new StringReader(broken)); throw new AssertionError("Accepted " + broken); }
            catch (IllegalArgumentException expected) { /* fall back on reload */ }
        }
    }

    private static void close(float actual, float expected, String label) {
        if (!(Math.abs(actual - expected) < .002F)) throw new AssertionError(label + ": " + actual + " != " + expected);
    }
}
