#version 150

// The dark of the Blackout: each pixel's distance from the eyes, read back from the depth, decides how black it gets.

uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
uniform vec2 Reach;      // seen up to x blocks, black from y on
uniform float Strength;  // how black, 0 to 1
uniform float Glow;      // the eyes are in the Flame's light: what stays seen is warm
uniform vec4 Warm;       // rgb of that light, a = how much of it
uniform vec4 Flame;      // where the Flame burns, from the camera, and the radius of its bubble (0: none)

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float depth = texture(DepthSampler, texCoord).r;
    vec4 point = InvViewProj * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
    vec3 at = point.xyz / point.w;

    float dark = smoothstep(Reach.x, Reach.y, length(at));
    float bubble = 0.0;
    if (Flame.w > 0.0) {
        bubble = 1.0 - smoothstep(Flame.w * 0.6, Flame.w, distance(at, Flame.xyz));
        dark *= 1.0 - bubble;
    }
    float black = dark * Strength;
    float warm = Warm.a * max(Glow, bubble) * (1.0 - dark);

    float alpha = 1.0 - (1.0 - black) * (1.0 - warm);
    if (alpha <= 0.0) {
        discard;
    }
    fragColor = vec4(Warm.rgb * (warm * (1.0 - black) / alpha), alpha);
}
