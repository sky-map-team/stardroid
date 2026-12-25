// Stays at the prelude's highp: mediump UVs cannot address every texel of a band texture
// thousands of texels wide.
in vec2 vUv;

// Coverage in the red channel; the texture is R8, so there is no other.
uniform sampler2D uTexture;
// Straight (not premultiplied) RGBA, before the night-mode shift.
uniform vec4 uTint;
// SkyPatch.drawnOpacity: clamped to [0, 1] and already halved in night mode, on the CPU.
uniform float uOpacity;
// Night mode: applyNightMode's red shift. Opacity is already halved on the CPU.
uniform bool uNightMode;

out vec4 fragColor;

void main() {
    float coverage = texture(uTexture, vUv).r;
    fragColor = applyNightMode(vec4(uTint.rgb, coverage * uTint.a * uOpacity), uNightMode);
}
