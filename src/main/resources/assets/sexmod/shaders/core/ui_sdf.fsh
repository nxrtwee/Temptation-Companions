#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

#ifdef USE_BACKDROP
uniform sampler2D Sampler0;
#endif

layout(location = 0) in vec4 vColor;
layout(location = 1) in vec2 vLocalPos;
layout(location = 2) in vec2 vHalfSize;
layout(location = 3) in vec2 vParams; // x = cornerRadius, y = borderWidth
layout(location = 4) in vec2 vMode;   // x = softness, y = mode
layout(location = 5) in float vExtra;

layout(location = 0) out vec4 fragColor;

float sdRoundedBox(vec2 p, vec2 b, float r) {
    float cr = min(r, min(b.x, b.y));
    vec2 q = abs(p) - b + cr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
}

float sdTriangleIsosceles(vec2 p, vec2 q) {
    p.x = abs(p.x);
    vec2 a = p - q * clamp(dot(p, q) / dot(q, q), 0.0, 1.0);
    vec2 b = p - q * vec2(clamp(p.x / q.x, 0.0, 1.0), 1.0);
    float s = -sign(q.y);
    vec2 d = min(vec2(dot(a, a), s * (p.x * q.y - p.y * q.x)),
                 vec2(dot(b, b), s * (p.y - q.y)));
    return -sqrt(d.x) * sign(d.y);
}

float sdSparkle4(vec2 p, float r) {
    p = abs(p);
    float d = pow(p.x, 0.55) + pow(p.y, 0.55) - pow(max(r, 0.001), 0.55);
    return d * r * 1.4;
}

void main() {
    float mode = floor(vMode.y + 0.5);
    float radius = vParams.x;
    float border = vParams.y;
    float softness = max(vMode.x, 0.01);

    // mode 0: filled rounded rect / pill / circle
    if (mode < 0.5) {
        float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
        float aa = max(fwidth(d), 0.65);
        float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
        vec4 col = vec4(vColor.rgb, vColor.a * alpha) * ColorModulator;
        if (col.a < 0.003) discard;
        fragColor = col;
        return;
    }

    // mode 1: rounded border stroke
    if (mode < 1.5) {
        float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
        float halfW = max(border * 0.5, 0.25);
        float ring = abs(d + halfW) - halfW;
        float aa = max(fwidth(d), 0.6);
        float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, ring);
        vec4 col = vec4(vColor.rgb, vColor.a * alpha) * ColorModulator;
        if (col.a < 0.003) discard;
        fragColor = col;
        return;
    }

    // mode 2: soft outer glow / drop shadow (smooth radial falloff without hard inner ring)
    if (mode < 2.5) {
        float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
        float power = vExtra > 0.1 ? vExtra : 2.1;
        float t = clamp(1.0 - max(d, 0.0) / softness, 0.0, 1.0);
        float glowAlpha = pow(t, power);
        // Smooth continuous fill inside so radial glows never show a donut edge
        vec4 col = vec4(vColor.rgb, vColor.a * glowAlpha) * ColorModulator;
        if (col.a < 0.002) discard;
        fragColor = col;
        return;
    }

    // mode 3: selective glassmorphism backdrop fill
    if (mode < 3.5) {
        float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
        float aa = max(fwidth(d), 0.65);
        float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
        if (alpha < 0.003) discard;

        vec3 baseRgb = vColor.rgb;
        float tintAlpha = vColor.a;

        #ifdef USE_BACKDROP
        vec2 screenUv = gl_FragCoord.xy / max(ScreenSize, vec2(1.0));
        vec3 blurred = texture(Sampler0, clamp(screenUv, 0.002, 0.998)).rgb;
        // Subtle frosted saturation boost so pastel sky/sunset tints shine nicely through dark glass
        float luma = dot(blurred, vec3(0.299, 0.587, 0.114));
        blurred = mix(vec3(luma), blurred, 1.12);
        vec3 glassRgb = mix(blurred, baseRgb, clamp(tintAlpha, 0.0, 1.0));
        // Subtle top-edge specular sheen matching glassmorphism cards
        float topGrad = clamp(1.0 - (vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
        float sheen = pow(topGrad, 3.0) * max(vExtra, 0.0);
        glassRgb += vec3(0.95, 0.90, 1.0) * sheen;
        // Output solid glass masked by rounded alpha (backdrop already represents the world behind)
        float outAlpha = alpha * clamp(ColorModulator.a, 0.0, 1.0);
        fragColor = vec4(glassRgb * ColorModulator.rgb, outAlpha);
        #else
        float topGrad = clamp(1.0 - (vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
        float sheen = pow(topGrad, 3.0) * max(vExtra, 0.0);
        vec3 fallbackRgb = baseRgb + vec3(0.95, 0.90, 1.0) * sheen;
        fragColor = vec4(fallbackRgb, min(tintAlpha + 0.18, 0.92) * alpha) * ColorModulator;
        #endif
        return;
    }

    // mode 4: triangle caret (vExtra: 0=up, 1=down, 2=left, 3=right)
    if (mode < 4.5) {
        vec2 p = vLocalPos;
        vec2 q = vHalfSize;
        if (vExtra > 2.5) {
            p = vec2(-vLocalPos.y, -vLocalPos.x);
            q = vec2(vHalfSize.y, vHalfSize.x);
        } else if (vExtra > 1.5) {
            p = vec2(vLocalPos.y, vLocalPos.x);
            q = vec2(vHalfSize.y, vHalfSize.x);
        } else if (vExtra > 0.5) {
            p.y = -p.y;
        }
        // shift so apex sits at -q.y and base at +q.y
        p.y += q.y;
        float d = sdTriangleIsosceles(p, vec2(q.x, q.y * 2.0)) - radius;
        float aa = max(fwidth(d), 0.6);
        float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
        vec4 col = vec4(vColor.rgb, vColor.a * alpha) * ColorModulator;
        if (col.a < 0.003) discard;
        fragColor = col;
        return;
    }

    // mode 5: 4-point sparkle star
    if (mode < 5.5) {
        float r = min(vHalfSize.x, vHalfSize.y);
        float d = sdSparkle4(vLocalPos, r);
        float aa = max(fwidth(d), 0.35);
        float core = 1.0 - smoothstep(-aa, aa, d);
        float halo = clamp(1.0 - length(vLocalPos) / max(r * 1.15, 0.001), 0.0, 1.0);
        float alpha = clamp(core + halo * halo * 0.35, 0.0, 1.0);
        vec4 col = vec4(vColor.rgb, vColor.a * alpha) * ColorModulator;
        if (col.a < 0.003) discard;
        fragColor = col;
        return;
    }

    // Fallback solid fill
    fragColor = vColor * ColorModulator;
}
