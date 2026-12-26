#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec4 vColor;
layout(location = 1) in vec2 vTexCoord;
layout(location = 2) in vec2 vLocalPos;
layout(location = 3) in vec2 vHalfSize;
layout(location = 4) in vec2 vParams;

layout(location = 0) out vec4 fragColor;

float sdRoundedBox(vec2 p, vec2 b, float r) {
    float cr = min(r, min(b.x, b.y));
    vec2 q = abs(p) - b + cr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
}

void main() {
    float d = sdRoundedBox(vLocalPos, vHalfSize, vParams.x);
    float aa = max(fwidth(d), 0.65);
    float mask = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
    if (mask < 0.003) discard;

    vec4 tex = texture(Sampler0, vTexCoord);
    vec4 col = tex * vColor * ColorModulator;

    #ifdef PREMULTIPLIED_ALPHA
    // Bottom dark vignette overlay (keeps text crisp on preview cards)
    float vFrac = clamp((vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
    float vig = smoothstep(0.35, 1.0, vFrac) * vParams.y;
    col.rgb *= (1.0 - vig);
    col *= mask;
    if (col.a < 0.003) discard;
    fragColor = col;
    #else
    float vFrac = clamp((vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
    float vig = smoothstep(0.35, 1.0, vFrac) * vParams.y;
    col.rgb = mix(col.rgb, vec3(0.06, 0.04, 0.10), vig);
    col.a *= mask;
    if (col.a < 0.003) discard;
    fragColor = col;
    #endif
}
