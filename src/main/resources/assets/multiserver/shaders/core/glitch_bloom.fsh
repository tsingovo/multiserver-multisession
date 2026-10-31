#version 150
uniform sampler2D SceneSampler;
#moj_import <multiserver:transition.glsl>
in vec2 texCoord;
out vec4 fragColor;
float hash(float p) { return fract(sin(p * 127.1) * 43758.5453); }
vec3 glow(vec2 uv) {
    vec3 color = texture(SceneSampler, clamp(uv, 0.0, 1.0)).rgb;
    float saturation = max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b));
    return color * smoothstep(0.35, 0.75, max(color.r, max(color.g, color.b))) * smoothstep(0.2, 0.5, saturation);
}
void main() {
    float strength = sin(clamp(Phase.x, 0.0, 1.0) * 3.14159265);
    float charge = Effects.x;
    float flash = Effects.y;
    float shake = Effects.z;
    float beat = floor(Phase.z * 40.0);
    vec2 aspect = vec2(Screen.x / Screen.y, 1.0);
    vec2 center = texCoord - 0.5;
    vec2 uv = 0.5 + center * (1.0 - 0.035 * charge - 0.06 * flash - 0.02 * shake);
    uv += vec2(hash(beat) - 0.5, hash(beat + 83.0) - 0.5) * (0.018 * shake + strength * 4.0 / Screen.y);
    float ring = 0.0;
    if (Effects.w >= 0.0) {
        vec2 p = center * aspect;
        ring = exp(-pow((length(p) - Effects.w * 2.2) * 14.0, 2.0)) * (1.0 - smoothstep(0.0, 0.55, Effects.w));
        uv -= normalize(p + 1e-5) / aspect * ring * 0.035;
    }
    float aberration = 0.002 * strength + 0.006 * charge + 0.02 * flash + 0.01 * ring;
    vec3 color = vec3(texture(SceneSampler, clamp(uv + center * aberration, 0.0, 1.0)).r,
                      texture(SceneSampler, clamp(uv, 0.0, 1.0)).g,
                      texture(SceneSampler, clamp(uv - center * aberration, 0.0, 1.0)).b);
    vec3 halo = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float angle = float(i) * 0.78539816;
        vec2 offset = vec2(cos(angle), sin(angle)) / Screen.xy;
        halo += glow(uv + offset * 5.0) * 0.09;
        halo += glow(uv + offset * 14.0) * 0.045;
    }
    color += halo * (strength * 0.7 + flash);
    color = mix(color, vec3(dot(color, vec3(0.3, 0.59, 0.11))), charge * 0.5);
    float vignette = smoothstep(0.3, 0.85, length(center * aspect));
    color *= 1.0 - vignette * min(0.9, 0.25 * strength + 0.65 * charge);
    color = mix(color, vec3(0.85, 0.97, 1.0), flash * 0.85);
    color += vec3(0.5, 0.9, 1.0) * ring * 0.45;
    fragColor = vec4(color, 1.0);
}
