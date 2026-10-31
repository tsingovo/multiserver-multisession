#version 150
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
#moj_import <multiserver:transition.glsl>
in vec2 texCoord;
out vec4 fragColor;

void main() {
    float progress = Phase.x;
    bool incoming = Phase.y > 0.5;
    float depth = texture(DepthSampler, texCoord).r;
    float sky = incoming ? smoothstep(0.5, 0.64, progress) : 1.0 - smoothstep(0.36, 0.6, progress);
    vec3 background = mix(vec3(0.005, 0.004, 0.018), vec3(0.028, 0.008, 0.06), texCoord.y);
    float line = pow(max(0.0, sin(texCoord.y * Screen.y * 0.42 + Phase.z * 13.0)), 28.0);
    background += vec3(0.018, 0.008, 0.028) * line;
    if (depth >= 0.999999) background = mix(background, texture(SceneSampler, texCoord).rgb, sky);
    fragColor = vec4(background, 1.0);
}
