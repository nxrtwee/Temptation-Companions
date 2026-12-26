#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 vTexCoord;
layout(location = 1) in vec4 vColor;

layout(location = 0) out vec4 fragColor;

void main() {
    float dist = texture(Sampler0, vTexCoord).r;
    // Slight -0.015 contour bias keeps small Cyrillic descenders & thin Inter strokes crisp at guiScale=2
    float w = clamp(fwidth(dist) * 0.62, 0.022, 0.22);
    float alpha = smoothstep(0.485 - w, 0.485 + w, dist);
    if (alpha < 0.004) discard;
    fragColor = vec4(vColor.rgb, vColor.a * alpha) * ColorModulator;
}
