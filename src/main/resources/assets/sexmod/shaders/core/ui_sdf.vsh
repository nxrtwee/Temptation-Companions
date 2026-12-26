#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec4 vColor;
layout(location = 1) out vec2 vLocalPos;
layout(location = 2) out vec2 vHalfSize;
layout(location = 3) out vec2 vParams;
layout(location = 4) out vec2 vMode;
layout(location = 5) out float vExtra;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    float pad = float(UV2.y >> 4) / 16.0;
    float mode = float(UV2.y & 15);
    vColor = Color;
    vLocalPos = UV0;
    vHalfSize = max(vec2(0.0), abs(UV0) - vec2(pad));
    vParams = vec2(float(UV1.x) / 16.0, float(UV1.y) / 16.0);
    vMode = vec2(float(UV2.x) / 16.0, mode);
    // Normal.x packs [0..4] extra (glow power, caret dir), Normal.y packs [0..0.25] glass sheen
    vExtra = (mode > 2.5 && mode < 3.5) ? (Normal.y * 0.25) : (Normal.x * 4.0);
}
