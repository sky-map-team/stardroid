// Stars and fixed points. One VBO, one draw call for a whole layer.
//
// The GLES1 backend sorts points into runs of equal size and issues one draw call per run,
// because glPointSize is per-draw-call state there. Here size is a per-vertex output, so the
// runs disappear. Colour and size are baked at build time (they depend only on the scene, per
// the build/draw rule); the magnitude limit and night mode are uniforms, so changing either
// re-filters the sky without touching a buffer — which is exactly what invalidates GLES1's.
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in float aSizeDp;
layout(location = 3) in float aMagnitude;

uniform mat4 uViewProj;
uniform float uDensity;
uniform float uMagnitudeLimit;
uniform bool uNightMode;
// ChartHalo.strength: the ring fades out on a lit sky, the disc does not move.
uniform float uHaloStrength;
// FirstMagnitudeGlow.strength: 0 or 1.
uniform float uGlowStrength;
// HorizonDimming.activeZenith, and 1 while it is set (0 leaves the limit alone).
uniform vec3 uZenith;
uniform float uHorizonDimming;

// StellarRamps.MIN_POINT_SIZE_PX: the faintest stars stay one pixel rather than vanishing.
const float MIN_POINT_SIZE_PX = 1.0;

out vec4 vColor;
out float vHaloAlpha;
out float vDiscRadius;
out float vRingRadius;
out float vGlowAlpha;

void main() {
    gl_Position = uViewProj * vec4(aPos, 1.0);
    float discPx = max(aSizeDp * uDensity, MIN_POINT_SIZE_PX);
    float limit = uMagnitudeLimit - uHorizonDimming * horizonPenalty(aPos, uZenith);
    float fade = magnitudeAlpha(aMagnitude, limit);
    float alpha = aColor.a * fade;
    vColor = applyNightMode(vec4(aColor.rgb, alpha), uNightMode);

    // ChartHalo: grow the sprite so the fragment shader has room for the ring.
    float haloPx = chartHaloWidthDp(aMagnitude) * uDensity;
    float ringPx = discPx + 2.0 * haloPx;
    vHaloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * uHaloStrength : 0.0;
    // FirstMagnitudeGlow: grow it again for the glow. Not from alpha: a Glow point's is 0.
    vGlowAlpha = firstMagnitudeGlowAlpha(aMagnitude, fade, uGlowStrength);
    gl_PointSize = firstMagnitudeGlowSpritePx(discPx, ringPx, vGlowAlpha);
    vDiscRadius = discPx / gl_PointSize;
    vRingRadius = ringPx / gl_PointSize;
}
