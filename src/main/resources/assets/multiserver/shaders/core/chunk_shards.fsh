#version 150
uniform sampler2D SceneSampler;
uniform sampler2D AtlasSampler;
layout(std140) uniform Materials { vec4 MaterialRects[8]; };
#moj_import <multiserver:transition.glsl>
in vec2 sourceUv;
in vec3 worldPosition;
flat in float corruption;
flat in float chunkSeed;
flat in float visibility;
out vec4 fragColor;
float hash(float p) { return fract(sin(p * 127.1) * 43758.5453); }
float hash3(vec3 p) { return hash(dot(p, vec3(19.1, 71.7, 113.3))); }
void main() {
    if (hash(dot(floor(gl_FragCoord.xy), vec2(7.1, 23.7))) > visibility) discard;
    float beat = floor(Phase.z * 24.0 + chunkSeed * 9.0);
    float noise = hash(chunkSeed * 91.0 + beat);
    vec2 split = vec2((6.0 + noise * 14.0) * corruption / Screen.x, 0.0);
    vec3 rgb = vec3(texture(SceneSampler, clamp(sourceUv + split, 0.0, 1.0)).r,
                    texture(SceneSampler, sourceUv).g,
                    texture(SceneSampler, clamp(sourceUv - split, 0.0, 1.0)).b);
    vec3 block = floor(worldPosition + 0.005);
    float blockNoise = hash3(block + beat * 0.17);
    vec3 facing = abs(Camera.xyz - worldPosition);
    vec2 uv = worldPosition.xz;
    if (facing.x > facing.y && facing.x > facing.z) uv = worldPosition.zy;
    else if (facing.z > facing.y) uv = worldPosition.xy;
    vec4 rectangle = MaterialRects[int(floor(blockNoise * 8.0))];
    vec2 texel = (floor(fract(uv) * 16.0) + 0.5) / 16.0;
    vec3 material = texture(AtlasSampler, mix(rectangle.xy, rectangle.zw, texel)).rgb;
    float hue = fract(noise * 0.6 + blockNoise * 0.4);
    vec3 neon = 0.55 + 0.45 * cos(6.2831853 * (hue + vec3(0.0, 0.33, 0.67)));
    neon = mix(neon, vec3(0.95, 0.75, 1.0), step(0.85, blockNoise));
    vec3 corrupted = mix(material.brg, 1.0 - material.gbr, step(0.5, noise));
    corrupted = mix(corrupted, neon * (0.3 + dot(material, vec3(0.6, 0.9, 0.5))), 0.72);
    float dataNoise = hash3(floor(worldPosition * 16.0) + beat);
    corrupted += neon * step(0.8, dataNoise) * 0.35;
    vec3 color = mix(rgb, corrupted, corruption * (0.7 + noise * 0.3));
    vec3 edge = abs(fract(worldPosition / 4.0) - 0.5);
    float rim = smoothstep(0.45, 0.5, max(edge.x, max(edge.y, edge.z)));
    color += neon * rim * (corruption * 0.45 + Effects.x * 0.35);
    fragColor = vec4(color, 1.0);
}
