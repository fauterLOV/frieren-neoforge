#version 150
uniform sampler2D Sampler0;
in vec2 uv;
in vec4 state;
out vec4 fragColor;

const vec3 PEARL = vec3(246, 251, 255) / 255.0;
const vec3 SHADE = vec3(189, 183, 205) / 255.0;
const vec3 INK   = vec3(65, 68, 86) / 255.0;
const vec3 GOLD  = vec3(215, 181, 108) / 255.0;

void main() {
    vec2 p = 2.0 * uv - 1.0;
    float radius = length(p);
    float aa = clamp(fwidth(radius) * 0.55, 0.001, 0.03);
    vec4 rune = texture(Sampler0, uv);
    // An offset impression of the actual runes, not another rotating decal.
    vec2 offset = vec2(0.55, 1.0) * clamp(aa, 0.002, 0.005);
    float shadow = texture(Sampler0, uv - offset).a;
    if (state.b > 0.5) {
        fragColor = rune * vec4(vec3(150, 95, 215) / 255.0, state.a);
        return;
    }

    // Integrate the fine lines over a pixel before inking, especially at fan scale.
    vec2 stepUV = min(fwidth(uv) * 0.28, vec2(0.008));
    vec2 other = vec2(stepUV.x, -stepUV.y);
    float stroke = (rune.a + texture(Sampler0, uv + stepUV).a
                  + texture(Sampler0, uv - stepUV).a + texture(Sampler0, uv + other).a
                  + texture(Sampler0, uv - other).a) * 0.2;
    float lock = state.r;
    float pulse = state.g;
    // Paired arcs close from the top and bottom, leaving the original seal open.
    float limit = 0.05 + 0.41 * lock;
    float arcs = 1.0 - smoothstep(limit - 0.025, limit + 0.025, abs(p.x));
    float hem = abs(radius - 0.956);
    float border = arcs * (1.0 - smoothstep(0.024 - aa, 0.024 + aa, hem));
    float thread = arcs * (1.0 - smoothstep(0.010 - aa, 0.010 + aa, hem));
    vec3 edge = mix(INK, mix(GOLD, PEARL, pulse), thread);
    vec3 paper = mix(SHADE, PEARL, 0.78 + 0.22 * lock);
    vec3 base = mix(INK, paper, smoothstep(0.04, 0.58, stroke));
    float keyline = 1.0 - smoothstep(0.006 - aa, 0.006 + aa, abs(radius - 0.976));
    vec3 color = mix(mix(base, INK, keyline), edge, border);
    float alpha = max(max(min(1.0, stroke * 1.55), shadow * 0.72), max(keyline * 0.85, border));
    float wave = 1.0 - smoothstep(0.02, 0.17, abs(radius - (1.0 - pulse) * 1.25));
    color = mix(color, vec3(1.0), pulse * wave * 0.85);
    fragColor = vec4(color, alpha * state.a);
}
