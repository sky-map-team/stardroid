// A textured mesh on the celestial sphere (SkyPatchPrimitive), for images too large for skyquad's
// flat quad.

// Unit direction on the celestial sphere, in the scene's frame (SceneFrame).
layout(location = 0) in vec3 aPos;
// Texture coordinates: (0, 0) is the first texel of the image's first row, and v runs down the
// image. The mesh decides which way that is on the sky; the Milky Way band has galactic north at
// v = 0.
layout(location = 1) in vec2 aUv;

// The scene's frame to clip space.
uniform mat4 uViewProj;

out vec2 vUv;

void main() {
    gl_Position = uViewProj * vec4(aPos, 1.0);
    vUv = aUv;
}
