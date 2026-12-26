#version 150
uniform sampler2D Sampler0;
in vec2 uv;
in vec4 state;
out vec4 fragColor;

void main() {
    vec4 flare = texture(Sampler0, uv) * state;
    // Keep the soft impact underneath a single, sharply inked flash.
    vec2 p = (uv - 0.5) * 2.0;
    vec2 q = abs(p) * vec2(1.52, 0.90);
    float star = sqrt(q.x) + sqrt(q.y);
    float aa = clamp(fwidth(star) * 0.45, 0.005, 0.058);
    float cover = 1.0 - smoothstep(0.66 - aa, 0.66 + aa, star);
    float rim = smoothstep(0.595 - aa, 0.595 + aa, star);
    // An offset speed line, tapered at both ends.
    vec2 axis = vec2(p.x * 0.88 + p.y * 0.48, p.y * 0.88 - p.x * 0.48);
    float line = abs(axis.y) + abs(axis.x - 0.07) * 0.038;
    float lw = max(fwidth(line) * 0.5, 0.002);
    float slash = (1.0 - smoothstep(0.022 - lw, 0.022 + lw, line))
                * (1.0 - smoothstep(0.40, 0.67, abs(axis.x)));
    rim *= 1.0 - slash;
    cover = max(cover, slash);
    vec3 ink = vec3(65, 68, 86) / 255.0;
    vec3 flash = mix(state.rgb, vec3(1.0), 0.77);
    vec3 edge = mix(ink, state.rgb, 0.22);
    float opacity = cover * state.a;
    float under = flare.a * (1.0 - opacity);
    float alpha = opacity + under;
    if (alpha < 0.003) discard;
    vec3 color = (mix(flash, edge, rim) * opacity + flare.rgb * under) / alpha;
    fragColor = vec4(color, alpha);
}
