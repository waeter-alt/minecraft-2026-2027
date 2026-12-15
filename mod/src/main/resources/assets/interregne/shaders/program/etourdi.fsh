#version 150

// Stunned victim's view (docs/oneshot/arenes-geant-conception.md 4.6): dull colours and a black halo closing in from
// the edges. The blur is the two vanilla box_blur passes after this one.

uniform sampler2D DiffuseSampler;
uniform float Intensity;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec3 color = texture(DiffuseSampler, texCoord).rgb;
    float strength = clamp(Intensity, 0.0, 1.0);

    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma), strength * 0.75);

    // Normalized coordinates (0 at the centre, 1 at the middle of each edge): the halo is the same on every window size.
    float dist = length((texCoord - 0.5) * 2.0);
    float inner = mix(1.45, 0.35, strength);
    float halo = smoothstep(inner, inner + 0.75, dist) * strength;
    color *= 1.0 - halo;

    fragColor = vec4(color, 1.0);
}
