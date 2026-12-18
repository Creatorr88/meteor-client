#version 330
#extension GL_ARB_separate_shader_objects : require

layout (location = 0) in vec2 v_TexCoord;
layout (location = 1) in vec2 v_OneTexel;

uniform sampler2D u_Texture;

layout (std140) uniform OutlineData {
    int width;
    float fillOpacity;
    int shapeMode;
    float glowMultiplier;
    float softness;
    float gradient;
} u_Outline;

layout (location = 0) out vec4 color;

void main() {
    vec4 center = texture(u_Texture, v_TexCoord);

    if (center.a != 0.0) {
        if (u_Outline.shapeMode == 0) discard;

        // Gradient fill: brighter toward the top of the screen, darker
        // toward the bottom, scaled by the central gradient-strength setting.
        float grad = mix(1.0 - 0.35 * u_Outline.gradient, 1.0 + 0.35 * u_Outline.gradient, v_TexCoord.y);
        center = vec4(center.rgb * grad, center.a * u_Outline.fillOpacity);
    }
    else {
        if (u_Outline.shapeMode == 1) discard;

        float maxDist = float(u_Outline.width * u_Outline.width);
        float dist = maxDist * 4.0;

        // Distance-weighted colour accumulation: nearby silhouette pixels
        // contribute most, so overlapping outlines blend smoothly instead
        // of the last sampled colour winning.
        vec3 accum = vec3(0.0);
        float weightSum = 0.0;

        for (int x = -u_Outline.width; x <= u_Outline.width; x++) {
            for (int y = -u_Outline.width; y <= u_Outline.width; y++) {
                vec4 offset = texture(u_Texture, v_TexCoord + v_OneTexel * vec2(x, y));

                if (offset.a != 0) {
                    float ndist = float(x * x + y * y) - 1.0;
                    dist = min(ndist, dist);
                    float w = 1.0 / (1.0 + max(ndist, 0.0));
                    accum += offset.rgb * w;
                    weightSum += w;
                }
            }
        }

        if (dist > maxDist || weightSum == 0.0) {
            center = vec4(0.0);
        } else {
            float t = clamp(1.0 - (dist / maxDist), 0.0, 1.0);
            // Soft glow falloff: softness 0 keeps the stock linear falloff,
            // higher values ease the edge out for a smoother halo.
            float falloff = mix(t, t * t * (3.0 - 2.0 * t), u_Outline.softness);
            center = vec4(accum / weightSum, min(falloff * u_Outline.glowMultiplier, 1.0));
        }
    }

    color = center;
}
