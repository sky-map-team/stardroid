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
    float ringRadius;
    float glowAlpha;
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
    float discPx = max(p.sizeDp * u.viewport.z, MIN_POINT_SIZE_PX);
    float3 pos = float3(p.pos);
    float limit = u.params.x - u.horizon.w * horizonPenalty(pos, u.horizon.xyz);
    float fade = magnitudeAlpha(p.magnitude, limit);
    float alpha = color.a * fade;
    out.color = applyNightMode(float4(color.rgb, alpha), u.viewport.w);

    // ChartHalo: grow the sprite so the fragment shader has room for the ring. params.y fades the
    // ring out on a lit sky without moving the disc.
    float haloPx = chartHaloWidthDp(p.magnitude) * u.viewport.z;
    float ringPx = discPx + 2.0 * haloPx;
    out.haloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * u.params.y : 0.0;
    // FirstMagnitudeGlow: grow it again for the glow. Not from alpha: a Glow point's is 0.
    out.glowAlpha = firstMagnitudeGlowAlpha(p.magnitude, fade, u.params.z);
    out.pointSize = firstMagnitudeGlowSpritePx(discPx, ringPx, out.glowAlpha);
    out.discRadius = discPx / out.pointSize;
    out.ringRadius = ringPx / out.pointSize;
    return out;
}

// An analytic anti-aliased disc: the same shape on every device because we draw it ourselves.
fragment float4 point_fragment(PointOut in [[stage_in]], float2 pointCoord [[point_coord]]) {
    // 0 at the centre of the point sprite, 1 at the inscribed circle's edge.
    float d = length(pointCoord - float2(0.5)) * 2.0;
    // One pixel of feathering, in the same units as d so it holds at any point size.
    float aa = max(fwidth(d), 1e-4);
    float4 color =
        pointSprite(in.color, in.haloAlpha, in.glowAlpha, d, in.discRadius, in.ringRadius, aa);
    if (color.a <= 0.0) discard_fragment();
    return color;
}
