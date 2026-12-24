#version 100
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying mediump vec2 uv;
uniform sampler2D wall;
uniform sampler2D artwork;
uniform vec4 tint;
uniform vec3 lower;
uniform vec4 crop;
uniform vec4 layer;
uniform vec4 panel;

// Lite build: flat translucent dock, no refraction.
void main() {
    vec2 p = crop.xy + uv * crop.zw;
    vec2 coord = (p - 0.5) / layer.x + 0.5;
    vec3 rgb;
    if (layer.y >= 0.0) {
        rgb = texture2D(wall, coord).rgb * layer.y;
    } else {
        rgb = mix(tint.rgb, lower, clamp(0.60 * p.x + 0.68 * p.y, 0.0, 1.0));
    }
    if (tint.a > 0.0) rgb = mix(rgb, texture2D(artwork, coord).rgb, tint.a);
    rgb = mix(rgb * 0.45, vec3(.07, .09, .11), .55);
    gl_FragColor = vec4(rgb, .88);
}
