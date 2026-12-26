#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 texel = 1.0 / vec2(textureSize(Sampler0, 0));
    float offset = max(ColorModulator.r, 0.5);
    vec2 o = texel * offset;

    // 5-tap Kawase / tent blur kernel (ultra smooth, GPU-cheap, zero banding)
    vec4 sum = texture(Sampler0, texCoord) * 4.0;
    sum += texture(Sampler0, texCoord + vec2( o.x,  o.y));
    sum += texture(Sampler0, texCoord + vec2(-o.x,  o.y));
    sum += texture(Sampler0, texCoord + vec2( o.x, -o.y));
    sum += texture(Sampler0, texCoord + vec2(-o.x, -o.y));
    sum += texture(Sampler0, texCoord + vec2( o.x * 2.0, 0.0)) * 0.5;
    sum += texture(Sampler0, texCoord + vec2(-o.x * 2.0, 0.0)) * 0.5;
    sum += texture(Sampler0, texCoord + vec2(0.0,  o.y * 2.0)) * 0.5;
    sum += texture(Sampler0, texCoord + vec2(0.0, -o.y * 2.0)) * 0.5;

    fragColor = vec4(sum.rgb / 10.0, 1.0);
}
