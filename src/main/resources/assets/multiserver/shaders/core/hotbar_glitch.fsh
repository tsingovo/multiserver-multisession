#version 150
uniform sampler2D SceneSampler;
uniform sampler2D PreviousSampler;
layout(std140) uniform Transition {
    mat4 Unused;
    mat4 UnusedProjection;
    vec4 Gui;
    vec4 Phase;
    vec4 Screen;
};
in vec2 texCoord;
out vec4 fragColor;
float hash(float p) { return fract(sin(p * 127.1) * 43758.5453); }
void main() {
    vec4 original = texture(SceneSampler, texCoord);
    vec2 pixel = texCoord * Gui.xy;
    float x = pixel.x - floor(Gui.x * 0.5);
    bool mainBar = abs(x) <= 92.0 && pixel.y <= 24.0;
    bool hasOffhand = x < 0.0 ? (Gui.z < 0.0 || Gui.w < 0.0) : (Gui.z > 0.0 || Gui.w > 0.0);
    bool offhand = hasOffhand && abs(x) >= 92.0 && abs(x) <= 121.0 && pixel.y <= 24.0;
    if ((!mainBar && !offhand) || Phase.x <= 0.0) { fragColor = original; return; }
    float slot = mainBar ? clamp(floor((x + 90.0) / 20.0), 0.0, 8.0) : 9.0;
    float settled = smoothstep(slot * 0.045, slot * 0.045 + 0.5, Phase.y);
    float strength = Phase.x * (1.0 - settled);
    float beat = floor(Phase.z * 30.0);
    float noise = hash(slot * 13.0 + beat);
    float row = floor(pixel.y / 3.0);
    float shift = (hash(row + beat * 17.0) - 0.5) * 22.0 * strength;
    vec2 uv = clamp(texCoord + vec2(shift / Gui.x, 0.0), vec2(0.0), vec2(1.0));
    vec4 current = texture(SceneSampler, uv);
    vec4 previous = texture(PreviousSampler, uv);
    float target = Phase.w > 0.5 ? settled : 1.0;
    vec3 color = mix(previous.rgb, current.rgb, target);
    vec2 separation = vec2(7.0 * strength / Gui.x, 0.0);
    vec3 ghostCurrent = vec3(texture(SceneSampler, clamp(uv + separation, 0.0, 1.0)).r,
                             current.g, texture(SceneSampler, clamp(uv - separation, 0.0, 1.0)).b);
    vec3 ghostPrevious = vec3(texture(PreviousSampler, clamp(uv + separation, 0.0, 1.0)).r,
                              previous.g, texture(PreviousSampler, clamp(uv - separation, 0.0, 1.0)).b);
    color = mix(color, mix(ghostPrevious, ghostCurrent, target), strength);
    vec3 errorColor = noise < 0.33 ? vec3(1.0, 0.03, 0.7) : (noise < 0.67 ? vec3(0.04, 0.9, 1.0) : vec3(0.7, 1.0, 0.03));
    float pixels = hash(floor(pixel.x * 2.0) + floor(pixel.y * 2.0) * 91.0 + beat);
    color = mix(color, color.brg, strength * 0.75);
    color = mix(color, 1.0 - color.gbr, step(0.72, noise) * strength * 0.8);
    color = mix(color, errorColor * (0.25 + 0.75 * pixels), strength * (0.35 + 0.4 * noise));
    fragColor = vec4(mix(color, original.rgb, settled), 1.0);
}
