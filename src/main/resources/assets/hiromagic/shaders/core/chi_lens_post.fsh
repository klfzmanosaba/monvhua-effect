#version 150

// 茈的紫色黑洞后处理：
// 1) 从当前帧主帧缓冲的副本里采样真实场景，做径向压缩 + 旋扭，形成引力透镜；
// 2) 在透镜中心绘制黑色阴影、紫色光子环/透镜环、紫色吸积盘和紫色外晕。

uniform sampler2D SceneSampler;

in vec2 lensCenter;
in vec4 lensColor;

out vec4 fragColor;

const float CORE = 0.30;
const float TAU = 6.28318530718;

vec2 rotate2(vec2 p, float a) {
    float s = sin(a);
    float c = cos(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

void main() {
    vec2 texSize = vec2(textureSize(SceneSampler, 0));
    // Color.r / Color.g 打包 16 位半径（屏幕高度比例），Color.b 为 0..1 动画相位。
    float radiusBits = floor(lensColor.r * 255.0 + 0.5) * 256.0
        + floor(lensColor.g * 255.0 + 0.5);
    float radiusFrac = radiusBits / 65535.0;
    float radiusPx = max(radiusFrac * texSize.y, 1.0);
    float phase = lensColor.b;
    float lensStrength = lensColor.a;

    vec2 centerPx = lensCenter * texSize;
    vec2 offset = gl_FragCoord.xy - centerPx;
    float dist = length(offset);
    float r = dist / radiusPx;
    if (r > 1.0) {
        discard;
    }

    // —— 真实背景的引力透镜形变 ——
    float t = clamp((r - CORE) / (1.0 - CORE), 0.0, 1.0);
    float sourceR = pow(max(r, 0.001), 0.55);
    float twist = 0.38 * pow(1.0 - t, 1.7);
    vec2 dir = offset / max(dist, 0.0001);
    vec2 sourceDir = rotate2(dir, twist);
    vec2 sourceUV = (centerPx + sourceDir * sourceR * radiusPx) / texSize;
    vec3 color = texture(SceneSampler, sourceUV).rgb;

    // 透镜内的轻微紫色倾向，让背景也带一点黑洞的紫色。
    float lensHalo = 1.0 - smoothstep(CORE, 1.0, r);
    color = mix(color, color * vec3(1.18, 0.70, 1.45), 0.30 * lensHalo);

    // —— 中心阴影 ——
    float shadow = smoothstep(CORE * 1.10, CORE * 0.86, r);
    color = mix(color, vec3(0.0), shadow);

    // —— 紫色光子环、透镜环与外围辉光 ——
    float photon = exp(-abs(r - CORE * 1.14) * 58.0);
    float lensRing = exp(-abs(r - CORE * 1.58) * 20.0);
    float outerGlow = exp(-abs(r - 0.72) * 4.0) * (1.0 - smoothstep(0.84, 1.0, r));
    color += vec3(0.82, 0.48, 1.0) * photon * 1.2;
    color += vec3(0.50, 0.10, 1.0) * lensRing * 0.85;
    color += vec3(0.32, 0.06, 0.80) * outerGlow * 0.50;

    // —— 紫色吸积盘（略向前倾的细环） ——
    vec2 cp = offset / radiusPx;
    vec2 dp = rotate2(cp, 0.28);
    float diskR = length(vec2(dp.x, dp.y * 3.0));
    float diskBand = smoothstep(0.74, 0.38, diskR) * smoothstep(CORE * 1.25, CORE * 1.65, diskR);
    float diskSplit = smoothstep(0.045, 0.0, abs(dp.y));
    float turbulence = 0.70 + 0.30 * sin(
        atan(dp.y * 3.0, dp.x) * 9.0 - phase * TAU * 3.0 + diskR * 20.0);
    vec3 diskHot = mix(vec3(0.33, 0.04, 0.85), vec3(0.92, 0.36, 1.0),
        smoothstep(-0.25, 0.25, dp.x));
    color += diskHot * diskBand * diskSplit * turbulence * 1.15;

    float alpha = lensStrength * (1.0 - smoothstep(0.94, 1.0, r));
    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
