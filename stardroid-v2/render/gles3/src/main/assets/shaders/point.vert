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
// HorizonDimming.activeZenith, and 1 while it is set (0 leaves the limit alone).
uniform vec3 uZenith;
uniform float uHorizonDimming;
// 1 while "Show hidden objects as faint outlines" is on (RenderState.hiddenOutlines).
uniform float uHiddenOutlines;

// StellarRamps.MIN_POINT_SIZE_PX: the faintest stars stay one pixel rather than vanishing.
const float MIN_POINT_SIZE_PX = 1.0;

out vec4 vColor;
out float vHaloAlpha;
out float vDiscRadius;
out vec4 vRing;
out float vRingInner;

void main() {
    gl_Position = uViewProj * vec4(aPos, 1.0);
    gl_PointSize = max(aSizeDp * uDensity, MIN_POINT_SIZE_PX);
    float limit = uMagnitudeLimit - uHorizonDimming * horizonPenalty(aPos, uZenith);
    float alpha = aColor.a * magnitudeAlpha(aMagnitude, limit);
    vColor = applyNightMode(vec4(aColor.rgb, alpha), uNightMode);

    // HiddenOutlines: a ring-point (the sentinel magnitude) always has one; a star only past the
    // limit while the setting is on. A ringed sprite has no chart halo.
    bool fixedRing = aMagnitude < HIDDEN_OUTLINE_RING_MAGNITUDE_MAX;
    float ringAlpha = fixedRing
        ? HIDDEN_OUTLINE_ALPHA
        : uHiddenOutlines * hiddenOutlineAlpha(aMagnitude, limit);
    float spritePx;
    float haloPx = 0.0;
    if (ringAlpha > 0.0) {
        spritePx = hiddenOutlineSpritePx(gl_PointSize, uDensity);
    } else {
        // ChartHalo: grow the sprite so the fragment shader has room for the ring.
        haloPx = chartHaloWidthDp(aMagnitude) * uDensity;
        spritePx = gl_PointSize + 2.0 * haloPx;
    }
    vDiscRadius = gl_PointSize / spritePx;
    vHaloAlpha = haloPx > 0.0 ? CHART_HALO_ALPHA * alpha * uHaloStrength : 0.0;
    vRing = applyNightMode(vec4(1.0, 1.0, 1.0, ringAlpha), uNightMode);
    vRingInner = hiddenOutlineInnerRadius(spritePx, uDensity);
    gl_PointSize = spritePx;
}
