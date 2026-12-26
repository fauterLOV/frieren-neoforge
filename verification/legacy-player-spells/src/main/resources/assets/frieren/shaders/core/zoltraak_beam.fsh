#version 150
in vec2 uv;
in float age;
in float energy;
in float halfWidth;
out vec4 fragColor;

// From frieren.png: hair highlight, cloth, hair shadow, belt and trim.
const vec3 PEARL = vec3(246, 251, 255) / 255.0;
const vec3 CLOTH = vec3(244, 239, 239) / 255.0;
const vec3 SHADE = vec3(189, 183, 205) / 255.0;
const vec3 INK   = vec3(65, 68, 86) / 255.0;
const vec3 GOLD  = vec3(215, 181, 108) / 255.0;

void main() {
    float x = uv.x;
    // Divide after interpolation: a tapered quad otherwise kinks along its diagonal.
    float v = uv.y / max(halfWidth, 0.0001);
    // The whole ray hits immediately; only the highlight travels.
    float front = (x + 0.08 - age * 0.35) / 0.095;
    float flash = exp(-front * front);
    float taper = sqrt(clamp((1.0 - x) * 30.0, 0.0, 1.0));
    float ripple = sin(x * 68.0 - age * 3.5) * sin(x * 23.0 + age);
    float width = (0.245 + 0.009 * ripple + 0.045 * flash) * max(taper, 0.12);
    float d = abs(v) / width;
    float aa = clamp(fwidth(v) * 0.55 / width, 0.012, 0.85);
    float coverage = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, d);
    float detail = 1.0 - smoothstep(0.14, 0.48, aa);

    // Broad cel-shaded planes survive downscaling. Avoid a black hairline at a distance.
    vec3 face = mix(PEARL, CLOTH, smoothstep(0.35 - aa, 0.35 + aa, d));
    face = mix(face, SHADE, smoothstep(0.61 - aa, 0.61 + aa, d));
    face = mix(face, INK, (0.48 + 0.52 * detail) * smoothstep(0.85 - aa, 0.85 + aa, d));
    float cuff = 1.0 - smoothstep(0.06, 0.20, x);
    float piping = 1.0 - smoothstep(0.055, 0.085 + aa, abs(d - 0.74));
    face = mix(face, GOLD, piping * detail * max(cuff, flash));
    face = mix(face, vec3(1.0), flash * (1.0 - smoothstep(0.38, 0.72, d)));

    // Premultiplied body holds its values on snow. Emission adds light outside the ink.
    float mask = energy * smoothstep(0.0, 0.004, x) * (1.0 - smoothstep(0.99, 1.0, x));
    float glow = exp(-v * v * 7.5) * (0.43 + 0.20 * flash) * (1.0 - coverage);
    fragColor = vec4((face * coverage + vec3(0.34, 0.64, 1.0) * glow) * mask, coverage * mask);
}
