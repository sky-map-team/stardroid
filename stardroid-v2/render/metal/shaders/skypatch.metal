// Sky patches: a single-channel image draped over a triangle mesh on the celestial sphere
// (SkyPatchPrimitive, sky-legibility.md §6.4). The counterpart of GLES3's skypatch.vert/
// skypatch.frag, which must match this. The draw rules (night-mode opacity, clamping, skipping
// over the camera) are SkyPatch's in :render:api and are applied before the uniforms are written.

// Layout matches SkyPatchMesh.vertices.
struct SkyPatchVertex {
    packed_float3 position;
    packed_float2 uv;
};

struct SkyPatchOut {
    float4 position [[position]];
    float2 uv;
};

vertex SkyPatchOut skypatch_vertex(
    uint vid [[vertex_id]],
    const device SkyPatchVertex* vertices [[buffer(0)]],
    constant FrameUniforms& u [[buffer(1)]]
) {
    SkyPatchOut out;
    out.position = toMetalClip(u.viewProj * float4(float3(vertices[vid].position), 1.0));
    out.uv = float2(vertices[vid].uv);
    return out;
}

fragment float4 skypatch_fragment(
    SkyPatchOut in [[stage_in]],
    texture2d<float> image [[texture(0)]],
    constant FrameUniforms& u [[buffer(1)]],
    constant float4& tint [[buffer(2)]] // rgb: the tint, a: its alpha × SkyPatch.drawnOpacity
) {
    constexpr sampler linearClamp(filter::linear, address::clamp_to_edge);
    float coverage = image.sample(linearClamp, in.uv).r;
    return applyNightMode(float4(tint.rgb, tint.a * coverage), u.viewport.w);
}
