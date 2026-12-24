#version 300 es
precision highp float;
in vec2 uv;
out vec4 color;
uniform sampler2D field;
uniform vec4 box;
uniform float shift;
uniform vec4 material; // mode, focus, light x/y

// Lite build: flat translucent panel. No refraction, no liquid glass.
void main() {
    vec2 pos = box.xy + uv * box.zw;
    if (material.x <= 0.) {
        bool list = material.x == 0.;
        vec2 inset = min(pos - vec2(list ? .32 : 1., .04),
                         vec2(5.56, list ? material.w : 5.16) - pos);
        vec2 fade = smoothstep(vec2(0.), vec2(.72, .68), inset);
        color = vec4(vec3(.05, .07, .09), .55 * fade.x * fade.y);
        return;
    }
    vec2 halfSize = box.zw * 0.5;
    float radius = halfSize.y * (material.x == 2. ? 0.60 : 1.);
    vec2 local = (uv - 0.5) * box.zw;
    vec2 q = abs(local) - (halfSize - radius);
    float dist = length(max(q, 0.)) + min(max(q.x, q.y), 0.);
    float aa = max(fwidth(dist), 0.006);
    float coverage = 1. - smoothstep(-aa, aa, dist);
    if (coverage <= 0.) discard;
    vec3 base = mix(vec3(.10, .12, .15), vec3(.16, .19, .23), material.y);
    if (material.x == 3.) base = mix(base, vec3(.985), material.y * .89);
    float alpha = material.x == 3. ? .92 : .78;
    color = vec4(base, coverage * alpha);
}
