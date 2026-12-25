// A textured mesh on the celestial sphere (SkyPatchPrimitive), for images too large for skyquad's
// flat quad.
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;

uniform mat4 uViewProj;

out vec2 vUv;

void main() {
    gl_Position = uViewProj * vec4(aPos, 1.0);
    vUv = aUv;
}
