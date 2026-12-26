#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 stroke;
out float radius;
flat out int layer;
flat out float age;
flat out float seed;
out float energy;
out vec3 viewPosition;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    viewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;
    stroke = UV0;
    // Divide in the fragment shader, after interpolation across tapered quads.
    radius = abs(UV0.y);
    int code = int(Color.r * 255.0 + 0.5);
    layer = code / 32;
    age = float(code % 32) + Color.g;
    seed = Color.b;
    energy = Color.a;
}
