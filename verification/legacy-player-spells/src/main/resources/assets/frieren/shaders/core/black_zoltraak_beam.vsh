#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 uv;
out float age;
out float energy;
out float halfWidth;
out float span;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    span = max(Color.g * 128.0, 0.01);
    halfWidth = abs(UV0.y);
    age = Color.r * 255.0 + Color.b;
    energy = Color.a;
}
