#version 100
precision mediump float;
varying mediump vec2 uv;
uniform sampler2D field;
uniform vec4 rect;
uniform vec4 light;
const vec2 extent = vec2(5.6,6.4);

// Lite build: flat translucent panel, no refraction.
void main() {
    vec2 pos = rect.xy + uv * rect.zw;
    if (light.w < 0.5) {
        float fade = smoothstep(0., 1.62, pos.x) * (1. - smoothstep(4.86, 6.38, pos.y));
        gl_FragColor = vec4(vec3(.05, .07, .09), fade * .55);
        return;
    }
    vec2 halfSize = rect.zw * 0.5;
    float radius = halfSize.y * (light.w > 1.5 ? 0.60 : 1.0);
    vec2 local = (uv - 0.5) * rect.zw;
    vec2 q = abs(local) - (halfSize - radius);
    float dist = length(max(q, 0.)) + min(max(q.x, q.y), 0.);
    float coverage = 1. - smoothstep(-0.01, 0.01, dist);
    if (coverage <= 0.) discard;
    gl_FragColor = vec4(vec3(.10, .12, .15), coverage * .78);
}
