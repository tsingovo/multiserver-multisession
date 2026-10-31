#version 150
uniform sampler2D DepthSampler;
#moj_import <multiserver:transition.glsl>
out vec2 sourceUv;
out vec3 worldPosition;
flat out float corruption;
flat out float chunkSeed;
flat out float visibility;
float hash(vec3 p) { return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453); }
vec3 unproject(vec2 uv, float depth) {
    vec4 point = InverseViewProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return point.xyz / point.w;
}
void main() {
    int columns = int(ceil(Screen.x / Screen.z));
    int tileIndex = gl_VertexID / 6;
    int cornerIndex = gl_VertexID % 6;
    vec2 corners[6] = vec2[6](vec2(0,0), vec2(1,0), vec2(0,1), vec2(0,1), vec2(1,0), vec2(1,1));
    vec2 origin = vec2(tileIndex % columns, tileIndex / columns) * Screen.z;
    vec2 centerUv = min(origin + Screen.z * 0.5, Screen.xy - 0.5) / Screen.xy;
    sourceUv = min(origin + corners[cornerIndex] * Screen.z, Screen.xy) / Screen.xy;
    float depth = texture(DepthSampler, centerUv).r;
    vec3 center = unproject(centerUv, depth) + Camera.xyz;
    vec3 position = unproject(sourceUv, depth) + Camera.xyz;
    vec3 inward = normalize(center - Camera.xyz) * 0.012;
    vec2 chunk = floor((center.xz + inward.xz) / 16.0);
    float seed = hash(vec3(chunk, 2.0));
    float reach = clamp(length((chunk + 0.5) * 16.0 - Camera.xz) / 96.0, 0.0, 1.0);
    bool incoming = Phase.y > 0.5;
    float beat = floor(Phase.z * 24.0 + seed * 9.0);
    float jump = hash(vec3(chunk, beat));
    float local;
    float destruction;
    float landed = 0.0;
    if (incoming) {
        float landing = 0.40 + 0.16 * (1.0 - reach) + 0.04 * seed;
        local = clamp((Phase.x - landing + 0.38) / 0.38, 0.0, 1.0);
        destruction = 1.0 - local * local * local;
        visibility = smoothstep(0.0, 0.3, local);
        landed = max(0.0, Phase.x - landing);
    } else {
        local = clamp((Phase.x - 0.36 - reach * 0.2 - seed * 0.06) / 0.38, 0.0, 1.0);
        destruction = 1.0 - pow(1.0 - local, 3.0);
        visibility = 1.0 - smoothstep(0.7, 1.0, local);
    }
    if (depth >= 0.999999 || visibility < 0.002) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        worldPosition = center;
        corruption = 0.0;
        chunkSeed = seed;
        return;
    }
    float flicker = incoming ? 0.0 : step(1.0 - 0.55 * Effects.x, jump) * step(0.001, Effects.z) * (1.0 - step(0.001, local));
    vec3 cell = floor((center + inward) / 4.0);
    vec3 pivot = (cell + 0.5) * 4.0;
    float shardSeed = hash(cell);
    float spread = destruction;
    float angle = (shardSeed - 0.5) * 7.0 * spread;
    vec3 offset = position - pivot;
    float c = cos(angle), s = sin(angle);
    offset.xy = mat2(c, -s, s, c) * offset.xy;
    offset.xz = mat2(c, s, -s, c) * offset.xz;
    offset *= 1.0 - 0.7 * spread;
    vec2 radial = normalize((chunk + 0.5) * 16.0 - Camera.xz + vec2(0.01));
    vec3 flight = vec3(radial.x * (16.0 + seed * 30.0), 6.0 + shardSeed * 22.0, radial.y * (16.0 + seed * 30.0));
    flight += vec3(hash(cell + 31.0) - 0.5, hash(cell + 71.0) - 0.5, hash(cell + 97.0) - 0.5) * 28.0;
    if (incoming) flight *= 1.5;
    float bounce = landed > 0.0 ? -exp(-landed * 22.0) * sin(landed * 90.0) * 0.06 : 0.0;
    vec3 jolt = vec3(jump - 0.5, (hash(vec3(chunk, beat + 3.0)) - 0.5) * 0.6, hash(vec3(chunk, beat + 5.0)) - 0.5)
            * flicker * (0.4 + 2.0 * Effects.z);
    position = pivot + offset + flight * (spread + bounce) + jolt;
    gl_Position = ViewProjection * vec4(position - Camera.xyz, 1.0);
    float tear = step(0.68, jump) * (jump - 0.5) * 0.12 * sin(local * 3.14159265);
    gl_Position.x += tear * gl_Position.w * Camera.w;
    worldPosition = unproject(sourceUv, depth) + Camera.xyz;
    if (incoming) corruption = landed > 0.0 ? max(exp(-landed * 14.0), step(0.9, jump) * exp(-landed * 5.0)) : 1.0;
    else corruption = max(destruction, flicker * Effects.x);
    chunkSeed = seed;
}
