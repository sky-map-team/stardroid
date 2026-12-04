// Shared by every program. The embed task concatenates this file first and the others after it
// into one library source, compiled at runtime — as :render:gles3 compiles its GLSL (D128).
//
// Transcribed from :render:gles3's common.glsl; the Kotlin in :render:api is the golden reference
// for the functions that have one (StellarRamps.magnitudeAlpha). Hand-kept in sync: change a GLSL
// shader and its .metal counterpart together (see AGENTS.md).

#include <metal_stdlib>
using namespace metal;

// Per-frame uniforms for the sky-anchored programs. Every member is float4-aligned, so Kotlin
// writes this as a flat float array (MetalUniforms) with no padding rules to get wrong.
struct FrameUniforms {
    // perspective × view, column-major, exactly Matrix4.toFloatArray(). GL clip convention.
    float4x4 viewProj;
    // x: viewport width px, y: viewport height px, z: density (dp → px), w: night mode (0 or 1).
    float4 viewport;
    // x: magnitude limit (a huge value when there is none). y: ChartHalo.strength. z: 1 while
    // RenderState.hiddenOutlines is set, else 0. w: unused.
    float4 params;
    // xyz: HorizonDimming.activeZenith, unit length. w: 1 while it is set, else 0.
    float4 horizon;
};

// :render:api builds GL-convention matrices, whose clip volume is -w <= z <= w; Metal's is
// 0 <= z <= w. Remapping z this way makes the two volumes identical, so Metal clips exactly the
// geometry GL clips rather than roughly the same geometry.
inline float4 toMetalClip(float4 glClip) {
    return float4(glClip.xy, (glClip.z + glClip.w) * 0.5, glClip.w);
}

// Night mode (D12): one luminance-to-red transform for every colour, as in GLES3.
inline float4 applyNightMode(float4 color, float nightMode) {
    if (nightMode < 0.5) return color;
    float luminance = dot(color.rgb, float3(0.299, 0.587, 0.114));
    return float4(luminance, 0.0, 0.0, color.a);
}

// StellarRamps.magnitudeAlpha, transcribed.
inline float magnitudeAlpha(float magnitude, float magnitudeLimit) {
    const float fadeRange = 0.5;
    const float faintAlphaFloor = 0.15;
    float overshoot = magnitude - magnitudeLimit;
    if (overshoot <= 0.0) return 1.0;
    if (overshoot >= fadeRange) return 0.0;
    float t = 1.0 - overshoot / fadeRange;
    return faintAlphaFloor + (1.0 - faintAlphaFloor) * t;
}

// HorizonDimming.penalty, transcribed. `dir` need not be unit length but is never zero (no point
// sits at the origin); `zenith` must be unit.
constant float HORIZON_DIMMING_MAX_PENALTY_MAGNITUDES = 1.5;
constant float HORIZON_DIMMING_ONSET_ALTITUDE_DEG = 15.0;

inline float horizonPenalty(float3 dir, float3 zenith) {
    float sinAltitude = clamp(dot(normalize(dir), zenith), -1.0, 1.0);
    float altitudeDeg = asin(sinAltitude) * (180.0 / M_PI_F);
    float t = clamp(1.0 - altitudeDeg / HORIZON_DIMMING_ONSET_ALTITUDE_DEG, 0.0, 1.0);
    return HORIZON_DIMMING_MAX_PENALTY_MAGNITUDES * t * t;
}

// ChartHalo, transcribed.
constant float CHART_HALO_WIDTH_DP = 1.25;
constant float CHART_HALO_ALPHA = 0.7;
constant float CHART_HALO_MIN_MAGNITUDE = -1e6;

inline float chartHaloWidthDp(float magnitude) {
    return magnitude > CHART_HALO_MIN_MAGNITUDE ? CHART_HALO_WIDTH_DP : 0.0;
}

// ChartHalo.fragment.
inline float4 chartHalo(float4 star, float haloAlpha, float d, float discRadius, float aa) {
    float disc = 1.0 - smoothstep(discRadius - aa, discRadius, d);
    float ring = (1.0 - smoothstep(1.0 - aa, 1.0, d)) * haloAlpha;
    float starAlpha = star.a * disc;
    float alpha = starAlpha + ring * (1.0 - starAlpha);
    if (alpha <= 0.0) return float4(0.0);
    return float4(star.rgb * (starAlpha / alpha), alpha);
}

// HiddenOutlines, transcribed: faint hollow rings for stars past the limit (W9).
constant float HIDDEN_OUTLINE_ALPHA = 0.3;
constant float HIDDEN_OUTLINE_BAND_MAGNITUDES = 1.5;
constant float HIDDEN_OUTLINE_SIZE_DP = 7.0;
constant float HIDDEN_OUTLINE_STROKE_DP = 1.0;
// Halfway between PointVertices.NO_MAGNITUDE and HiddenOutlines.RING_MAGNITUDE.
constant float HIDDEN_OUTLINE_RING_MAGNITUDE_MAX = -1.5e9;

inline float hiddenOutlineAlpha(float magnitude, float magnitudeLimit) {
    const float fadeRange = 0.5;
    float overshoot = magnitude - magnitudeLimit;
    float rampIn = clamp(overshoot / fadeRange, 0.0, 1.0);
    float rampOut = clamp((fadeRange + HIDDEN_OUTLINE_BAND_MAGNITUDES - overshoot) / fadeRange, 0.0, 1.0);
    return HIDDEN_OUTLINE_ALPHA * min(rampIn, rampOut);
}

inline float hiddenOutlineSpritePx(float pointPx, float density) {
    return max(pointPx, HIDDEN_OUTLINE_SIZE_DP * density);
}

inline float hiddenOutlineInnerRadius(float spritePx, float density) {
    return 1.0 - 2.0 * HIDDEN_OUTLINE_STROKE_DP * density / spritePx;
}

// HiddenOutlines.fragment.
inline float4 hiddenOutline(float4 base, float4 ring, float d, float innerRadius, float aa) {
    float coverage = (1.0 - smoothstep(1.0 - aa, 1.0, d)) * smoothstep(innerRadius - aa, innerRadius, d);
    float ringAlpha = ring.a * coverage;
    float alpha = ringAlpha + base.a * (1.0 - ringAlpha);
    if (alpha <= 0.0) return float4(0.0);
    return float4((ring.rgb * ringAlpha + base.rgb * base.a * (1.0 - ringAlpha)) / alpha, alpha);
}

// The four corners of a unit quad in triangle-strip order (LL, UL, LR, UR), from the vertex id.
inline float2 unitQuadCorner(uint vertexId) {
    return float2(float(vertexId / 2), float(vertexId % 2));
}

// MSL has no degrees()/radians().
constant float RADIANS_TO_DEGREES = 57.29577951308232;

// PhaseGeometry.litOffset, transcribed: how lit the point (x, y) on a unit disc is, in disc radii
// from the terminator — positive lit, negative in shadow. The lit limb faces +x.
inline float litOffset(float x, float y, float fraction) {
    float s = 2.0 * clamp(fraction, 0.0, 1.0) - 1.0;
    float yy = clamp(y, -1.0, 1.0);
    return x + s * sqrt(max(0.0, 1.0 - yy * yy));
}

// EclipseGeometry.tint, transcribed: a per-channel multiplier at point p on the unit disc for a
// shadow centred at `center` with the given umbra and penumbra radii, all in Moon radii. The
// umbra darkens and reddens (Rayleigh-scattered light); the penumbra only dims.
inline float3 eclipseTint(float2 p, float umbra, float penumbra, float2 center) {
    const float3 umbraEdge = float3(0.55, 0.22, 0.16);
    const float3 umbraCore = float3(0.30, 0.06, 0.04);
    const float penumbraMaxDimming = 0.35;
    float dist = distance(p, center);
    if (dist <= umbra) {
        float depth = umbra > 0.0 ? clamp(1.0 - dist / umbra, 0.0, 1.0) : 1.0;
        return mix(umbraEdge, umbraCore, depth);
    }
    if (dist < penumbra) {
        float span = penumbra - umbra;
        float depth = span > 0.0 ? clamp((penumbra - dist) / span, 0.0, 1.0) : 1.0;
        return float3(1.0 - penumbraMaxDimming * depth);
    }
    return float3(1.0);
}

// GroundRamp (:render:api), transcribed via GLES3's common.glsl; the Kotlin is the golden
// reference and MetalShaderConstantParityTest compares the constants. Opacity depends on view
// altitude alone, colour on solar altitude alone: the ground is the same substance all the way
// round and must not turn warm in the west at sunset.
constant float GROUND_EDGE_RAMP_DEG = 0.25;
// Far below the per-pixel angle at the tightest field of view, or at high zoom the floor rather
// than the derivative decides the edge and the fat band returns. See GroundRamp.EDGE_RAMP_MIN_DEG.
constant float GROUND_EDGE_RAMP_MIN_DEG = 1e-5;
constant float GROUND_DEPTH_SCALE_DEG = 12.0;
constant float GROUND_NADIR_FRACTION = 0.4;
constant float GROUND_NIGHT_SUN_ALTITUDE_DEG = -18.0;
constant float GROUND_DAY_SUN_ALTITUDE_DEG = 0.0;

// Half-width of the horizon edge in degrees, sized to about one pixel whatever the zoom.
// Fragment functions only: fwidth is a screen derivative. (GLES3 has to fence this off from its
// vertex shaders with a define; in MSL an inline helper only called from fragment functions is
// fine as it is.) The floor keeps smoothstep defined where fwidth returns exactly zero.
inline float groundEdgeRampDeg(float viewAltitudeDeg) {
    return clamp(fwidth(viewAltitudeDeg), GROUND_EDGE_RAMP_MIN_DEG, GROUND_EDGE_RAMP_DEG);
}

// Zero above the horizon, one below, with the ramp straddling altitude zero so the horizon line
// drawn at exactly zero covers the blend.
inline float groundCoverage(float viewAltitudeDeg, float rampDeg) {
    return 1.0 - smoothstep(-rampDeg, rampDeg, viewAltitudeDeg);
}

// The depth cue: 1 at the horizon, decaying to GROUND_NADIR_FRACTION below it.
inline float groundDepthProfile(float viewAltitudeDeg) {
    return GROUND_NADIR_FRACTION
        + (1.0 - GROUND_NADIR_FRACTION) * exp(-abs(viewAltitudeDeg) / GROUND_DEPTH_SCALE_DEG);
}

// The only thing the Sun controls, and it controls only the colour.
inline float groundDaylight(float sunAltitudeDeg) {
    return smoothstep(GROUND_NIGHT_SUN_ALTITUDE_DEG, GROUND_DAY_SUN_ALTITUDE_DEG, sunAltitudeDeg);
}

inline float groundAlpha(float viewAltitudeDeg, float opacity, float rampDeg) {
    return opacity * groundCoverage(viewAltitudeDeg, rampDeg) * groundDepthProfile(viewAltitudeDeg);
}

// The camera basis and half-FOV tangents that let a full-screen quad reconstruct each pixel's
// view direction. The sky and the ground both read this one struct, as GLES3's two passes share
// ViewRayUniforms: they meet along the horizon, and any difference would show there as a seam.
struct ViewRay {
    float4 right;   // xyz
    float4 up;      // xyz
    float4 forward; // xyz
    float4 tanHalfFov; // xy
};

inline float3 viewDirection(constant ViewRay& ray, float2 ndc) {
    return normalize(
        ray.forward.xyz + ray.right.xyz * ndc.x * ray.tanHalfFov.x + ray.up.xyz * ndc.y * ray.tanHalfFov.y
    );
}
