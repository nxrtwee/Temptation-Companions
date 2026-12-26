#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec2 UV3;

layout(location = 0) out vec4 vColor;
layout(location = 1) out vec2 vTexCoord;
layout(location = 2) out vec2 vLocalPos;
layout(location = 3) out vec2 vHalfSize;
layout(location = 4) out vec2 vParams; // x = radius, y = vignetteStrength

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vColor = Color;
    vTexCoord = UV0;
    vLocalPos = UV3;
    vHalfSize = vec2(float(UV1.x) / 16.0, float(UV1.y) / 16.0);
    vParams = vec2(float(UV2.x) / 16.0, float(UV2.y) / 255.0);
}
