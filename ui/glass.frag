// Included by backdrop.frag. Lite build: flat translucent dock, no refraction.
uniform vec4 crop;
uniform vec4 panel;

vec4 dockGlass() {
    vec2 side = min(uv, 1. - uv) * vec2(panel.x, 1.);
    float d = min(side.x, side.y);
    float aa = max(fwidth(d), 0.0001);
    float coverage = smoothstep(-0.5 * aa, 0.5 * aa, d);
    vec2 p = crop.xy + uv * crop.zw;
    vec3 rgb = mix(backgroundAt(p) * 0.45, vec3(.07, .09, .11), .55);
    return vec4(rgb, coverage * .88);
}
