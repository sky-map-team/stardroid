// Stars and fixed points: one buffer, one draw call per layer. Transcribed from GLES3's
// point.vert/point.frag. Layout matches PointVertices (:render:api).

struct PointVertex {
    packed_float3 pos;
    packed_float4 color;
    float sizeDp;
    float magnitude;
};

// StellarRamps.MIN_POINT_SIZE_PX: the faintest stars stay one pixel rather than vanishing.
constant float MIN_POINT_SIZE_PX = 1.0;

struct PointOut {
    float4 position [[position]];
    float pointSize [[point_size]];
    float4 color;
    float haloAlpha;
    float discRadius;
    float4 ring;
    float ringInner;
};

vertex PointOut point_vertex(
    uint vid [[vertex_id]],
    const device PointVertex* vertices [[buffer(0)]],
    constant FrameUniforms& u [[buffer(1)]]
) {
    PointVertex p = vertices[vid];
    float4 color = float4(p.color);
    PointOut out;
    out.position = toMetalClip(u.viewProj * float4(float3(p.pos), 1.0));
    out.pointSize = max(p.sizeDp * u.viewport.z, MIN_POINT_SIZE_PX);
    float3 pos = float3(p.pos);
    float limit = u.params.x - u.horizon.w * horizonPenalty(pos, u.horizon.xyz);
    float alpha = color.a * magnitudeAlpha(p.magnitude, limit);
    out.color = applyNightMode(float4(color.rgb, alpha), u.viewport.w);

    // HiddenOutlines: a ring-point (the sentinel magnitude) always has one; a star only past the
    // limit while the setting is on (params.z). A ringed sprite has no chart halo.
    bool fixedRing = p.magnitude < HIDDEN_OUTLINE_RING_MAGNITUDE_MAX;
    float ringAlpha = fixedRing
        ? HIDDEN_OUTLINE_ALPHA
        : u.params.z * hiddenOutlineAlpha(p.magnitude, limit);
    float spritePx;
    float haloPx = 0.0;
    if (ringAlpha > 0.0) {
        spritePx = hiddenOutlineSpritePx(out.pointSize, u.viewport.z);
    } else {
        // ChartHalo: grow the sprite so the fragment shader has room for the ring. params.y fades
        // the ring out on a lit sky without moving the disc.
        haloPx = chartHaloWidthDp(p.magnitude) * u.viewport.z;
        spritePx = out.pointSize + 2.0 * haloPx;
    }
    out.discRadius = out.pointSize / spritePx;
    out.haloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * u.params.y : 0.0;
    out.ring = applyNightMode(float4(1.0, 1.0, 1.0, ringAlpha), u.viewport.w);
    out.ringInner = hiddenOutlineInnerRadius(spritePx, u.viewport.z);
    out.pointSize = spritePx;
    return out;
}

// An analytic anti-aliased disc: the same shape on every device because we draw it ourselves.
fragment float4 point_fragment(PointOut in [[stage_in]], float2 pointCoord [[point_coord]]) {
    // 0 at the centre of the point sprite, 1 at the inscribed circle's edge.
    float d = length(pointCoord - float2(0.5)) * 2.0;
    // One pixel of feathering, in the same units as d so it holds at any point size.
    float aa = max(fwidth(d), 1e-4);
    float4 base = chartHalo(in.color, in.haloAlpha, d, in.discRadius, aa);
    float4 color = hiddenOutline(base, in.ring, d, in.ringInner, aa);
    if (color.a <= 0.0) discard_fragment();
    return color;
}
