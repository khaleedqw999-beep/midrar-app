package com.midrar.app.cinema;

/**
 * Precision-safe OpenGL ES 2.0 (GLSL ES 1.00) shaders for Midrar's AAA Cinema Engine.
 * Compatible across Adreno, Mali, and PowerVR mobile GPUs.
 *
 * Texture Channel Contract for uMaskStageA / uMaskStageB:
 *   R = Depth / Sky mask (0.0 = sky, 0.25 = distant mountains, 0.55 = dunes, 0.85 = trees, 1.0 = foreground)
 *   G = Foliage / Wind sway mask (0.0 = rigid terrain/sky, 1.0 = palms, canopy, grass, flowers)
 *   B = Water pond / stream reflection mask (0.0 = land, 1.0 = reflective oasis water)
 *   A = Emissive mask (0.3-0.6 = wildflower glow, 0.75-1.0 = warm Arabian glass lanterns)
 */
public final class ShaderSources {

    private ShaderSources() {}

    public static final String VERTEX_SHADER =
            "attribute vec2 aPosition;\n" +
            "attribute vec2 aTexCoord;\n" +
            "varying highp vec2 vUv;\n" +
            "void main() {\n" +
            "    vUv = aTexCoord;\n" +
            "    gl_Position = vec4(aPosition, 0.0, 1.0);\n" +
            "}\n";

    public static final String FRAGMENT_SHADER =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "\n" +
            "varying highp vec2 vUv;\n" +
            "\n" +
            "uniform sampler2D uTexStageA;\n" +
            "uniform sampler2D uTexStageB;\n" +
            "uniform sampler2D uMaskStageA;\n" +
            "uniform sampler2D uMaskStageB;\n" +
            "\n" +
            "uniform float uStageBlend;\n" +
            "uniform float uTime;\n" +
            "uniform vec2  uResolution;\n" +
            "uniform float uTimeOfDay;\n" +
            "uniform vec2  uParallax;\n" +
            "uniform float uRainIntensity;\n" +
            "uniform float uTapImpulse;\n" +
            "uniform vec2  uTapPos;\n" +
            "uniform float uTapTime;\n" +
            "uniform float uVitality;\n" +
            "uniform float uReviveWave;\n" +
            "uniform float uMicroZoom;\n" +
            "uniform float uDhikrEffectType;\n" +
            "uniform float uRainScale;\n" +
            "uniform float uStageSubProgress;\n" +
            "uniform float uFridayBoost;\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// Fast Precision-Safe Hash & Value Noise\n" +
            "// -----------------------------------------------------------------\n" +
            "float hash12(vec2 p) {\n" +
            "    vec3 p3 = fract(vec3(p.xyx) * 0.1031);\n" +
            "    p3 += dot(p3, p3.yzx + 33.33);\n" +
            "    return fract((p3.x + p3.y) * p3.z);\n" +
            "}\n" +
            "\n" +
            "vec2 hash22(vec2 p) {\n" +
            "    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));\n" +
            "    p3 += dot(p3, p3.yzx + 33.33);\n" +
            "    return fract((p3.xx + p3.yz) * p3.zy);\n" +
            "}\n" +
            "\n" +
            "float vnoise(vec2 p) {\n" +
            "    vec2 i = floor(p);\n" +
            "    vec2 f = fract(p);\n" +
            "    vec2 u = f * f * (3.0 - 2.0 * f);\n" +
            "    float a = hash12(i);\n" +
            "    float b = hash12(i + vec2(1.0, 0.0));\n" +
            "    float c = hash12(i + vec2(0.0, 1.0));\n" +
            "    float d = hash12(i + vec2(1.0, 1.0));\n" +
            "    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);\n" +
            "}\n" +
            "\n" +
            "float fbm(vec2 p) {\n" +
            "    float v = 0.0;\n" +
            "    float a = 0.5;\n" +
            "    for (int i = 0; i < 3; i++) {\n" +
            "        v += a * vnoise(p);\n" +
            "        p = p * 2.03 + vec2(17.1, 31.7);\n" +
            "        a *= 0.5;\n" +
            "    }\n" +
            "    return v;\n" +
            "}\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// ACES Filmic Tone Mapping\n" +
            "// -----------------------------------------------------------------\n" +
            "vec3 acesFilmic(vec3 x) {\n" +
            "    float a = 2.51;\n" +
            "    float b = 0.03;\n" +
            "    float c = 2.43;\n" +
            "    float d = 0.59;\n" +
            "    float e = 0.14;\n" +
            "    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);\n" +
            "}\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// 24-Hour Astronomical Sky Palette\n" +
            "// -----------------------------------------------------------------\n" +
            "void getAstronomicalPalette(float h,\n" +
            "                            out vec3 skyTop,\n" +
            "                            out vec3 skyMid,\n" +
            "                            out vec3 skyHorizon,\n" +
            "                            out vec3 sunColor,\n" +
            "                            out vec3 ambientTint,\n" +
            "                            out float nightFactor,\n" +
            "                            out float goldenFactor,\n" +
            "                            out float dayFactor) {\n" +
            "    // Keyframe colors\n" +
            "    vec3 nightTop = vec3(0.015, 0.028, 0.075);\n" +
            "    vec3 nightMid = vec3(0.030, 0.062, 0.135);\n" +
            "    vec3 nightHor = vec3(0.055, 0.105, 0.185);\n" +
            "\n" +
            "    vec3 fajrTop  = vec3(0.075, 0.065, 0.210);\n" +
            "    vec3 fajrMid  = vec3(0.260, 0.175, 0.365);\n" +
            "    vec3 fajrHor  = vec3(0.840, 0.540, 0.560);\n" +
            "\n" +
            "    vec3 riseTop  = vec3(0.180, 0.340, 0.580);\n" +
            "    vec3 riseMid  = vec3(0.680, 0.460, 0.430);\n" +
            "    vec3 riseHor  = vec3(1.000, 0.740, 0.470);\n" +
            "\n" +
            "    vec3 noonTop  = vec3(0.110, 0.420, 0.780);\n" +
            "    vec3 noonMid  = vec3(0.320, 0.650, 0.900);\n" +
            "    vec3 noonHor  = vec3(0.760, 0.890, 0.950);\n" +
            "\n" +
            "    vec3 goldTop  = vec3(0.200, 0.360, 0.620);\n" +
            "    vec3 goldMid  = vec3(0.740, 0.520, 0.340);\n" +
            "    vec3 goldHor  = vec3(1.000, 0.730, 0.360);\n" +
            "\n" +
            "    vec3 setTop   = vec3(0.160, 0.100, 0.280);\n" +
            "    vec3 setMid   = vec3(0.620, 0.220, 0.260);\n" +
            "    vec3 setHor   = vec3(0.950, 0.420, 0.210);\n" +
            "\n" +
            "    // Piecewise smooth blend across 24 hours\n" +
            "    if (h < 4.0) {\n" +
            "        skyTop = nightTop; skyMid = nightMid; skyHorizon = nightHor;\n" +
            "    } else if (h < 5.2) {\n" +
            "        float t = smoothstep(4.0, 5.2, h);\n" +
            "        skyTop = mix(nightTop, fajrTop, t);\n" +
            "        skyMid = mix(nightMid, fajrMid, t);\n" +
            "        skyHorizon = mix(nightHor, fajrHor, t);\n" +
            "    } else if (h < 6.6) {\n" +
            "        float t = smoothstep(5.2, 6.6, h);\n" +
            "        skyTop = mix(fajrTop, riseTop, t);\n" +
            "        skyMid = mix(fajrMid, riseMid, t);\n" +
            "        skyHorizon = mix(fajrHor, riseHor, t);\n" +
            "    } else if (h < 10.5) {\n" +
            "        float t = smoothstep(6.6, 10.5, h);\n" +
            "        skyTop = mix(riseTop, noonTop, t);\n" +
            "        skyMid = mix(riseMid, noonMid, t);\n" +
            "        skyHorizon = mix(riseHor, noonHor, t);\n" +
            "    } else if (h < 15.5) {\n" +
            "        skyTop = noonTop; skyMid = noonMid; skyHorizon = noonHor;\n" +
            "    } else if (h < 17.2) {\n" +
            "        float t = smoothstep(15.5, 17.2, h);\n" +
            "        skyTop = mix(noonTop, goldTop, t);\n" +
            "        skyMid = mix(noonMid, goldMid, t);\n" +
            "        skyHorizon = mix(noonHor, goldHor, t);\n" +
            "    } else if (h < 18.6) {\n" +
            "        float t = smoothstep(17.2, 18.6, h);\n" +
            "        skyTop = mix(goldTop, setTop, t);\n" +
            "        skyMid = mix(goldMid, setMid, t);\n" +
            "        skyHorizon = mix(goldHor, setHor, t);\n" +
            "    } else if (h < 20.2) {\n" +
            "        float t = smoothstep(18.6, 20.2, h);\n" +
            "        skyTop = mix(setTop, nightTop, t);\n" +
            "        skyMid = mix(setMid, nightMid, t);\n" +
            "        skyHorizon = mix(setHor, nightHor, t);\n" +
            "    } else {\n" +
            "        skyTop = nightTop; skyMid = nightMid; skyHorizon = nightHor;\n" +
            "    }\n" +
            "\n" +
            "    float dawnRamp = smoothstep(4.5, 6.3, h);\n" +
            "    float duskRamp = 1.0 - smoothstep(17.6, 19.2, h);\n" +
            "    dayFactor = clamp(dawnRamp * duskRamp, 0.0, 1.0);\n" +
            "    nightFactor = 1.0 - dayFactor;\n" +
            "\n" +
            "    float riseGold = exp(-pow((h - 6.2) / 1.25, 2.0));\n" +
            "    float setGold  = exp(-pow((h - 17.3) / 1.45, 2.0));\n" +
            "    goldenFactor = clamp(riseGold + setGold, 0.0, 1.0);\n" +
            "\n" +
            "    sunColor = mix(vec3(1.0, 0.96, 0.88), vec3(1.0, 0.66, 0.30), goldenFactor);\n" +
            "    sunColor = mix(sunColor, vec3(0.62, 0.78, 1.0), nightFactor);\n" +
            "\n" +
            "    // Scene ambient tinting for terrain/foliage relighting\n" +
            "    vec3 dayTint   = vec3(1.03, 1.02, 0.99);\n" +
            "    vec3 goldTint  = vec3(1.14, 0.86, 0.66);\n" +
            "    vec3 nightTint = vec3(0.24, 0.31, 0.52);\n" +
            "    ambientTint = mix(dayTint, goldTint, goldenFactor * 0.82);\n" +
            "    ambientTint = mix(ambientTint, nightTint, nightFactor * 0.86);\n" +
            "}\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// GTA 5 Rain-on-Camera-Lens Refraction (Sliding Drops + Trails)\n" +
            "// Returns vec3(refractOffset.x, refractOffset.y, specularMask)\n" +
            "// -----------------------------------------------------------------\n" +
            "vec3 rainDropLayer(vec2 uv, float t, float scale, float density) {\n" +
            "    vec2 aspect = vec2(2.0, 1.0);\n" +
            "    vec2 st = uv * scale * aspect;\n" +
            "    st.y -= t * 0.24;\n" +
            "    vec2 gv = fract(st) - 0.5;\n" +
            "    vec2 id = floor(st);\n" +
            "\n" +
            "    float n = hash12(id);\n" +
            "    if (n > density) return vec3(0.0);\n" +
            "\n" +
            "    float phase = t + n * 6.2831;\n" +
            "    float w = uv.y * 10.0;\n" +
            "    float x = (n - 0.5) * 0.72;\n" +
            "    x += (0.35 - abs(x)) * sin(3.0 * w) * pow(sin(w), 4.0) * 0.42;\n" +
            "    float y = -sin(phase + sin(phase + sin(phase) * 0.45)) * 0.42;\n" +
            "    y -= (gv.x - x) * (gv.x - x);\n" +
            "\n" +
            "    vec2 dropPos = (gv - vec2(x, y)) / aspect;\n" +
            "    float drop = smoothstep(0.055, 0.025, length(dropPos));\n" +
            "\n" +
            "    // Trailing micro-droplets left behind sliding drop\n" +
            "    vec2 trailPos = (gv - vec2(x, -t * 0.24)) / aspect;\n" +
            "    trailPos.y = (fract(trailPos.y * 7.5) - 0.5) / 7.5;\n" +
            "    float trail = smoothstep(0.028, 0.010, length(trailPos));\n" +
            "    float fogTrail = smoothstep(-0.04, 0.04, dropPos.y);\n" +
            "    fogTrail *= smoothstep(0.48, y, gv.y);\n" +
            "    trail *= fogTrail;\n" +
            "\n" +
            "    vec2 offset = drop * dropPos * 1.45 + trail * trailPos * 0.75;\n" +
            "    float spec = drop * smoothstep(0.02, 0.052, length(dropPos)) + trail * 0.45;\n" +
            "    return vec3(offset, spec);\n" +
            "}\n" +
            "\n" +
            "vec3 staticMistDrops(vec2 uv, float t, float amount) {\n" +
            "    vec2 st = uv * vec2(18.0, 32.0);\n" +
            "    vec2 id = floor(st);\n" +
            "    vec2 gv = fract(st) - 0.5;\n" +
            "    vec2 rnd = hash22(id);\n" +
            "    float pulse = fract(rnd.x + t * 0.06);\n" +
            "    float fade = smoothstep(0.0, 0.15, pulse) * (1.0 - smoothstep(0.65, 1.0, pulse));\n" +
            "    vec2 p = gv - (rnd - 0.5) * 0.55;\n" +
            "    float d = length(p);\n" +
            "    float r = 0.14 + rnd.y * 0.12;\n" +
            "    float drop = smoothstep(r, r * 0.45, d) * fade * amount;\n" +
            "    return vec3(p * drop * 0.08, drop * 0.4);\n" +
            "}\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// Falling Atmospheric Rain Streaks (Motion-Blurred)\n" +
            "// -----------------------------------------------------------------\n" +
            "float rainStreaks(vec2 uv, float t, float intensity) {\n" +
            "    if (intensity <= 0.01) return 0.0;\n" +
            "    float accum = 0.0;\n" +
            "    // Layer 1: foreground fast streaks\n" +
            "    vec2 p1 = uv * vec2(26.0, 3.8) + vec2(uv.y * 2.4, -t * 7.8);\n" +
            "    vec2 id1 = floor(p1);\n" +
            "    vec2 f1 = fract(p1);\n" +
            "    float r1 = hash12(id1);\n" +
            "    if (r1 > 1.0 - intensity * 0.62) {\n" +
            "        float xLine = smoothstep(0.11, 0.0, abs(f1.x - 0.5));\n" +
            "        float yTail = smoothstep(0.0, 0.35, f1.y) * (1.0 - smoothstep(0.55, 1.0, f1.y));\n" +
            "        accum += xLine * yTail * 0.65;\n" +
            "    }\n" +
            "    // Layer 2: mid-distance finer rain\n" +
            "    vec2 p2 = uv * vec2(44.0, 6.2) + vec2(uv.y * 3.1, -t * 5.6);\n" +
            "    vec2 id2 = floor(p2 + 19.3);\n" +
            "    vec2 f2 = fract(p2);\n" +
            "    float r2 = hash12(id2);\n" +
            "    if (r2 > 1.0 - intensity * 0.58) {\n" +
            "        float xLine = smoothstep(0.14, 0.0, abs(f2.x - 0.5));\n" +
            "        float yTail = smoothstep(0.0, 0.4, f2.y) * (1.0 - smoothstep(0.5, 1.0, f2.y));\n" +
            "        accum += xLine * yTail * 0.42;\n" +
            "    }\n" +
            "    return accum * intensity;\n" +
            "}\n" +
            "\n" +
            "// -----------------------------------------------------------------\n" +
            "// Main Fragment Shader\n" +
            "// -----------------------------------------------------------------\n" +
            "void main() {\n" +
            "    float aspect = uResolution.x / max(uResolution.y, 1.0);\n" +
            "    vec2 uv = vUv;\n" +
            "\n" +
            "    // Subtle continuous micro-zoom breathing (centered slightly above horizon)\n" +
            "    vec2 zoomCenter = vec2(0.5, 0.46);\n" +
            "    float zoomScale = 1.0 - clamp(uMicroZoom, 0.0, 0.05);\n" +
            "    vec2 baseUv = (uv - zoomCenter) * zoomScale + zoomCenter;\n" +
            "    baseUv.y = clamp(baseUv.y + 0.085, 0.002, 0.998);\n" +
            "\n" +
            "    // Organic Radial + FBM Noise Growth Reveal (Zero Ghost Transparency)\n" +
            "    float stageReveal = 0.0;\n" +
            "    float growthEdge  = 0.0;\n" +
            "    if (uStageBlend > 0.001) {\n" +
            "        vec2 oasisHeart = vec2(0.50, 0.58);\n" +
            "        float dHeart = length((baseUv - oasisHeart) * vec2(aspect, 1.0));\n" +
            "        float organic = fbm(baseUv * 5.2 + vec2(0.0, uTime * 0.14)) * 0.26;\n" +
            "        float front = uStageBlend * 1.55 - 0.14;\n" +
            "        float metric = dHeart + organic;\n" +
            "        stageReveal = smoothstep(front + 0.10, front - 0.08, metric);\n" +
            "        growthEdge = exp(-pow((metric - front) / 0.065, 2.0)) * sin(clamp(uStageBlend, 0.0, 1.0) * 3.14159);\n" +
            "    }\n" +
            "\n" +
            "    // Preliminary depth sample for 2.5D gyroscope parallax\n" +
            "    vec4 rawMaskA = texture2D(uMaskStageA, clamp(baseUv, 0.002, 0.998));\n" +
            "    vec4 rawMaskB = texture2D(uMaskStageB, clamp(baseUv, 0.002, 0.998));\n" +
            "    vec4 rawMask  = mix(rawMaskA, rawMaskB, stageReveal);\n" +
            "    float depth   = rawMask.r;\n" +
            "\n" +
            "    // True 2.5D depth-weighted parallax (foreground shifts more than sky)\n" +
            "    vec2 parallaxOffset = uParallax * (0.005 + depth * 0.024);\n" +
            "    vec2 sceneUv = baseUv + parallaxOffset;\n" +
            "\n" +
            "    // Re-sample material mask at parallax-shifted coordinate\n" +
            "    vec4 maskA = texture2D(uMaskStageA, clamp(sceneUv, 0.002, 0.998));\n" +
            "    vec4 maskB = texture2D(uMaskStageB, clamp(sceneUv, 0.002, 0.998));\n" +
            "    vec4 mask  = mix(maskA, maskB, stageReveal);\n" +
            "    float skyMask     = (1.0 - smoothstep(0.34, 0.58, baseUv.y)) * (1.0 - clamp(mask.g * 1.4, 0.0, 1.0));\n" +
            "    float foliageMask = mask.g;\n" +
            "    float waterMask   = mask.b;\n" +
            "    float emissiveMask = mask.a;\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 1. GTA 5 Rain-on-Camera-Lens Refraction\n" +
            "    // -------------------------------------------------------------\n" +
            "    float istighfarBoost = (uDhikrEffectType < 0.5) ? 1.25 : 0.08;\n" +
            "    float lensRain = clamp((uRainIntensity * 0.35 + uTapImpulse * 0.20 * istighfarBoost) * uRainScale, 0.0, 0.50);\n" +
            "    vec3 drop1 = vec3(0.0);\n" +
            "    vec3 drop2 = vec3(0.0);\n" +
            "    vec3 mist  = vec3(0.0);\n" +
            "    if (lensRain > 0.03) {\n" +
            "        drop1 = rainDropLayer(uv, uTime * 0.95, 5.2, 0.10 + lensRain * 0.26);\n" +
            "        mist  = staticMistDrops(uv, uTime, lensRain * 0.40);\n" +
            "    }\n" +
            "    vec2 lensRefract = (drop1.xy + mist.xy) * (0.011 * lensRain);\n" +
            "    float lensSpec   = clamp(drop1.z + mist.z, 0.0, 0.6) * lensRain * 0.45;\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 2. Organic Wind Physics on Foliage & Water Caustic UV Ripples\n" +
            "    // -------------------------------------------------------------\n" +
            "    float windGust = 1.0 + uRainIntensity * 0.85 + uTapImpulse * 0.6;\n" +
            "    float swayX = (sin(uTime * 1.75 + sceneUv.y * 10.5 + sceneUv.x * 4.0)\n" +
            "                 + 0.45 * sin(uTime * 3.25 + sceneUv.x * 16.0)) * 0.0048 * windGust;\n" +
            "    float swayY = cos(uTime * 2.1 + sceneUv.x * 11.0) * 0.0018 * windGust;\n" +
            "    vec2 windOffset = vec2(swayX, swayY) * foliageMask;\n" +
            "\n" +
            "    // Animated horizontal water shimmer + expanding tap ripple\n" +
            "    vec2 waterOffset = vec2(0.0);\n" +
            "    float tapRippleRing = 0.0;\n" +
            "    if (waterMask > 0.02 || uTapTime < 2.2) {\n" +
            "        float wShimmer = sin(sceneUv.y * 85.0 - uTime * 4.2 + sin(sceneUv.x * 26.0 + uTime * 1.9)) * 0.0032;\n" +
            "        waterOffset = vec2(wShimmer, wShimmer * 0.35) * waterMask;\n" +
            "\n" +
            "        // Radial shockwave from exact tap coordinates\n" +
            "        vec2 dTap = (uv - uTapPos) * vec2(aspect, 1.0);\n" +
            "        float distTap = length(dTap);\n" +
            "        float waveRadius = uTapTime * 0.42;\n" +
            "        float ringBand = exp(-pow((distTap - waveRadius) / 0.032, 2.0));\n" +
            "        float ringFade = exp(-uTapTime * 3.15) * smoothstep(0.0, 0.06, uTapTime);\n" +
            "        float rippleWave = sin((distTap - waveRadius) * 65.0) * ringBand * ringFade;\n" +
            "        tapRippleRing = ringBand * ringFade;\n" +
            "        vec2 dirTap = dTap / max(distTap, 0.001);\n" +
            "        waterOffset += dirTap * rippleWave * (0.0022 + 0.006 * waterMask);\n" +
            "    }\n" +
            "\n" +
            "    vec2 finalUv = clamp(sceneUv + windOffset + waterOffset + lensRefract, 0.002, 0.998);\n" +
            "\n" +
            "    // Sample Stage A & Stage B plates via organic growth frontier (100% solid at rest)\n" +
            "    vec3 plateA = texture2D(uTexStageA, finalUv).rgb;\n" +
            "    vec3 plateB = (stageReveal > 0.001) ? texture2D(uTexStageB, finalUv).rgb : plateA;\n" +
            "    vec3 sceneCol = mix(plateA, plateB, stageReveal);\n" +
            "    // Live per-tap vitality richness as user approaches the next stage milestone\n" +
            "    float subBoost = clamp(uStageSubProgress, 0.0, 1.0);\n" +
            "    sceneCol.g *= (1.0 + foliageMask * subBoost * 0.14);\n" +
            "    sceneCol *= (1.0 + subBoost * 0.05);\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 3. Real-Time 24-Hour Astronomical Sky & Lighting\n" +
            "    // -------------------------------------------------------------\n" +
            "    vec3 skyTop, skyMid, skyHorizon, sunColor, ambientTint;\n" +
            "    float nightFactor, goldenFactor, dayFactor;\n" +
            "    getAstronomicalPalette(uTimeOfDay, skyTop, skyMid, skyHorizon, sunColor,\n" +
            "                           ambientTint, nightFactor, goldenFactor, dayFactor);\n" +
            "\n" +
            "    // Procedural dynamic sky gradient (y=0 top of screen, y=1 bottom)\n" +
            "    float skyY = clamp(finalUv.y / 0.56, 0.0, 1.0);\n" +
            "    vec3 dynSky = mix(skyTop, skyMid, smoothstep(0.0, 0.62, skyY));\n" +
            "    dynSky = mix(dynSky, skyHorizon, smoothstep(0.42, 1.0, skyY));\n" +
            "\n" +
            "    // Soft drifting atmospheric clouds in the sky\n" +
            "    float cloudNoise = fbm(vec2(finalUv.x * 3.2 + uTime * 0.012, finalUv.y * 5.0));\n" +
            "    float cloudMask = smoothstep(0.46, 0.78, cloudNoise) * (1.0 - smoothstep(0.35, 0.55, finalUv.y));\n" +
            "    vec3 cloudCol = mix(skyHorizon * 1.15, sunColor * 1.1, 0.45 + goldenFactor * 0.35);\n" +
            "    cloudCol *= mix(1.0, 0.32, nightFactor);\n" +
            "    dynSky = mix(dynSky, cloudCol, cloudMask * (0.38 + uRainIntensity * 0.25));\n" +
            "\n" +
            "    // Dynamic Sun / Moon arc across the upper sky\n" +
            "    float sunAngle = clamp((uTimeOfDay - 5.5) / 13.0, 0.0, 1.0);\n" +
            "    vec2 sunPos = vec2(0.16 + sunAngle * 0.68, 0.34 - sin(sunAngle * 3.14159) * 0.21);\n" +
            "    vec2 moonPos = vec2(0.74, 0.19);\n" +
            "    vec2 celPos = mix(sunPos, moonPos, step(0.5, nightFactor));\n" +
            "\n" +
            "    vec2 toSun = (finalUv - sunPos) * vec2(aspect, 1.0);\n" +
            "    float sunDist = length(toSun);\n" +
            "    float sunDisc = smoothstep(0.052, 0.022, sunDist) * dayFactor;\n" +
            "    float noonPeak = exp(-pow((uTimeOfDay - 12.8) / 2.2, 2.0));\n" +
            "    float sunHalo = exp(-sunDist * 4.0) * (0.55 + goldenFactor * 0.45 + noonPeak * 0.45) * dayFactor;\n" +
            "    dynSky += sunColor * (sunDisc * 1.45 + sunHalo * 0.75);\n" +
            "\n" +
            "    // Night & Fajr twinkling multi-scale starfield + stylized crescent moon\n" +
            "    float starVis = clamp(nightFactor * 1.15 + smoothstep(5.8, 4.2, uTimeOfDay) * 0.5, 0.0, 1.0);\n" +
            "    if (starVis > 0.02 && skyMask > 0.05) {\n" +
            "        vec2 starUv = finalUv * vec2(95.0, 165.0);\n" +
            "        vec2 sId = floor(starUv);\n" +
            "        vec2 sGv = fract(starUv) - 0.5;\n" +
            "        float sRnd = hash12(sId);\n" +
            "        if (sRnd > 0.945) {\n" +
            "            float tw = 0.55 + 0.45 * sin(uTime * (2.2 + sRnd * 5.0) + sRnd * 40.0);\n" +
            "            float starDot = smoothstep(0.26, 0.02, length(sGv));\n" +
            "            dynSky += vec3(0.95, 0.97, 1.0) * starDot * tw * starVis * (1.0 - skyY * 0.65) * 1.45;\n" +
            "        }\n" +
            "        // Stylized glowing crescent moon\n" +
            "        vec2 toMoon = (finalUv - moonPos) * vec2(aspect, 1.0);\n" +
            "        float mOuter = smoothstep(0.044, 0.036, length(toMoon));\n" +
            "        float mCut   = smoothstep(0.039, 0.031, length(toMoon - vec2(0.016, -0.008)));\n" +
            "        float crescent = clamp(mOuter - mCut, 0.0, 1.0);\n" +
            "        float moonHalo = exp(-length(toMoon) * 7.5) * 0.42;\n" +
            "        dynSky += vec3(0.82, 0.90, 1.0) * (crescent * 1.5 + moonHalo) * nightFactor;\n" +
            "    }\n" +
            "\n" +
            "    // Relight terrain & foliage plate with astronomical ambient + rim light\n" +
            "    vec3 litTerrain = sceneCol * ambientTint;\n" +
            "    // Warm golden rim-light on dunes & canopy during Sunrise / Golden Hour\n" +
            "    float rimMask = clamp(foliageMask * 0.85 + smoothstep(0.45, 0.75, finalUv.y) * 0.35, 0.0, 1.0);\n" +
            "    litTerrain += sunColor * rimMask * goldenFactor * 0.22 * (0.4 + 0.6 * sceneCol.r);\n" +
            "    // Subtle moonlight silver rim at night\n" +
            "    litTerrain += vec3(0.32, 0.48, 0.78) * foliageMask * nightFactor * 0.14;\n" +
            "\n" +
            "    // Blend dynamic sky with relit terrain\n" +
            "    float skyTintMix = clamp(nightFactor * 0.70 + goldenFactor * 0.40, 0.0, 0.72);\n" +
            "    vec3 blendedSky = mix(sceneCol * ambientTint, dynSky, skyTintMix);\n" +
            "    vec3 col = mix(litTerrain, blendedSky, skyMask);\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 4. Shimmering Reflective Oasis Water + Specular Path\n" +
            "    // -------------------------------------------------------------\n" +
            "    if (waterMask > 0.02) {\n" +
            "        vec3 waterReflect = mix(skyHorizon, skyMid, 0.45) * mix(0.82, 0.48, nightFactor);\n" +
            "        float caustic = sin(finalUv.x * 55.0 + uTime * 2.8) * cos(finalUv.y * 95.0 - uTime * 3.4);\n" +
            "        caustic = smoothstep(0.25, 0.95, caustic * 0.5 + 0.5);\n" +
            "        float specCol = exp(-abs(finalUv.x - celPos.x) * 9.5) * (0.35 + 0.65 * caustic);\n" +
            "        vec3 waterCol = mix(litTerrain * 0.72, waterReflect, 0.52);\n" +
            "        waterCol += sunColor * specCol * mix(0.65, 0.50, nightFactor);\n" +
            "        waterCol += vec3(0.20, 0.78, 0.68) * caustic * 0.10 * dayFactor;\n" +
            "        col = mix(col, waterCol, waterMask * 0.88);\n" +
            "    }\n" +
            "\n" +
            "    // Luminous radial tap shockwave ring (strongest over water & oasis)\n" +
            "    vec3 rippleColor = mix(vec3(0.35, 0.95, 0.78), vec3(1.0, 0.86, 0.48), goldenFactor);\n" +
            "    // Post-tap luminous glow removed for clean visual serenity\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 5. Arabian Glass Lanterns & Drifting Fireflies / Sunlit Pollen\n" +
            "    // -------------------------------------------------------------\n" +
            "    float isTasbih = smoothstep(0.5, 1.0, uDhikrEffectType) * (1.0 - smoothstep(1.0, 1.5, uDhikrEffectType));\n" +
            "    float isSalawat = smoothstep(1.5, 2.0, uDhikrEffectType) * (1.0 - smoothstep(2.0, 2.5, uDhikrEffectType));\n" +
            "    float lanternStrength = clamp(nightFactor * 0.85 + goldenFactor * 0.25, 0.0, 1.0);\n" +
            "    if (emissiveMask > 0.55 && lanternStrength > 0.05) {\n" +
            "        float flicker = 0.88 + 0.12 * sin(uTime * 7.5 + finalUv.x * 35.0);\n" +
            "        float lCore = smoothstep(0.55, 0.95, emissiveMask);\n" +
            "        col += vec3(1.0, 0.68, 0.24) * lCore * lanternStrength * 1.35 * flicker;\n" +
            "    }\n" +
            "    // Drifting golden fireflies at Night rising from foliage/flowers\n" +
            "    // Vivid Dhikr-reactive particles: Golden Fireflies (Salawat=2) & Emerald Leaf-Sparks (Tasbih=1)\n" +
            "    float salawatBurst = uTapImpulse * isSalawat * 1.45;\n" +
            "    float tasbihBurst  = uTapImpulse * isTasbih * 1.35;\n" +
            "    float fireflyVis = max(max(nightFactor, uFridayBoost * 0.65), max(salawatBurst, tasbihBurst));\n" +
            "    if (fireflyVis > 0.12) {\n" +
            "        vec2 fUv = finalUv * vec2(10.0, 18.0);\n" +
            "        fUv.y += uTime * (0.25 + (salawatBurst + tasbihBurst) * 0.45);\n" +
            "        vec2 fId = floor(fUv);\n" +
            "        vec2 fGv = fract(fUv) - 0.5;\n" +
            "        vec2 fRnd = hash22(fId + 7.1);\n" +
            "        if (fRnd.x > 0.78 && finalUv.y > 0.22 && finalUv.y < 0.84) {\n" +
            "            vec2 fPos = (fRnd - 0.5) * 0.22 + vec2(sin(uTime * 1.8 + fRnd.y * 12.0) * 0.09, 0.0);\n" +
            "            float fDist = length(fGv - fPos);\n" +
            "            float fGlow = exp(-fDist * 16.0) * smoothstep(0.36, 0.10, fDist);\n" +
            "            float fPulse = 0.55 + 0.45 * sin(uTime * 3.2 + fRnd.x * 25.0);\n" +
            "            vec3 pCol = mix(vec3(1.0, 0.86, 0.42), vec3(0.35, 0.92, 0.65), step(0.15, tasbihBurst));\n" +
            "            col += pCol * fGlow * fPulse * fireflyVis * 0.52;\n" +
            "        }\n" +
            "        // Warm golden aura around oasis heart during Salawat\n" +
            "        if (salawatBurst > 0.05 || uFridayBoost > 0.5) {\n" +
            "            float dHeartS = length((finalUv - vec2(0.50, 0.56)) * vec2(aspect, 1.0));\n" +
            "            // Tap aura glow removed\n" +
            "        }\n" +
            "    }\n" +
            "    // Sunlit pollen motes during Noon & Golden Hour\n" +
            "    if (dayFactor > 0.25) {\n" +
            "        vec2 pUv = finalUv * vec2(16.0, 24.0) + vec2(-uTime * 0.18, uTime * 0.08);\n" +
            "        vec2 pId = floor(pUv);\n" +
            "        vec2 pGv = fract(pUv) - 0.5;\n" +
            "        float pRnd = hash12(pId + 41.3);\n" +
            "        if (pRnd > 0.86 && finalUv.y > 0.28 && finalUv.y < 0.82) {\n" +
            "            float mote = smoothstep(0.18, 0.02, length(pGv));\n" +
            "            col += sunColor * mote * dayFactor * 0.26;\n" +
            "        }\n" +
            "    }\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 6. Volumetric God-Rays (Diagonal Light Shafts)\n" +
            "    // -------------------------------------------------------------\n" +
            "    float isHawqalah = smoothstep(2.5, 3.0, uDhikrEffectType);\n" +
            "    float godRayStrength = clamp(dayFactor * (0.28 + goldenFactor * 0.35) * (1.0 - uRainIntensity * 0.35), 0.0, 0.65);\n" +
            "    if (godRayStrength > 0.02) {\n" +
            "        vec2 rayVec = finalUv - sunPos;\n" +
            "        float rayAngle = atan(rayVec.y, rayVec.x);\n" +
            "        float rayDist = length(rayVec * vec2(aspect, 1.0));\n" +
            "        float shafts = 0.5 + 0.5 * sin(rayAngle * 14.0 + uTime * 0.18);\n" +
            "        shafts *= 0.5 + 0.5 * sin(rayAngle * 23.0 - uTime * 0.12 + 1.7);\n" +
            "        shafts = pow(shafts, 2.2);\n" +
            "        float rayFade = exp(-rayDist * 1.75) * smoothstep(0.88, 0.18, finalUv.y);\n" +
            "        col += sunColor * shafts * rayFade * godRayStrength * 0.18;\n" +
            "    }\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 7. Falling Rain Streaks & Lens Specular Shimmer\n" +
            "    // -------------------------------------------------------------\n" +
            "    float streakIntensity = clamp((uRainIntensity * 0.42 + uTapImpulse * 0.24 * istighfarBoost) * uRainScale, 0.0, 0.50);\n" +
            "    float streaks = rainStreaks(uv, uTime, streakIntensity);\n" +
            "    vec3 rainTint = mix(vec3(0.80, 0.90, 0.98), vec3(0.74, 0.94, 0.86), uRainIntensity * 0.5);\n" +
            "    col += rainTint * streaks * 0.20;\n" +
            "\n" +
            "    // Specular rim highlight on camera-lens droplets\n" +
            "    vec3 specCol = mix(sunColor, vec3(0.52, 0.96, 0.78), uRainIntensity * 0.45);\n" +
            "    // Lens tap specular glow removed\n" +
            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 8. Gentle Thirst (Dry-Amber Desaturation) & Revival Light Wave\n" +
            "    // -------------------------------------------------------------\n" +
            "    float thirst = 1.0 - clamp(uVitality, 0.0, 1.0);\n" +
            "    if (thirst > 0.01) {\n" +
            "        float luma = dot(col, vec3(0.299, 0.587, 0.114));\n" +
            "        vec3 dryAmber = mix(vec3(luma), vec3(luma * 1.14, luma * 0.96, luma * 0.72), 0.75);\n" +
            "        col = mix(col, dryAmber, thirst * 0.68);\n" +
            "    }\n" +
            "\n" +
            "    // Revive neon wave glow removed completely\n" +

            "    // Growth edge neon glow removed completely\n" +

            "\n" +
            "    // -------------------------------------------------------------\n" +
            "    // 9. Soft Highlight Bloom, ACES Filmic Grading, Vignette & Grain\n" +
            "    // -------------------------------------------------------------\n" +
            "    // Soft highlight glow preserving crisp pastel storybook brightness\n" +
            "    vec3 bloom = max(col - vec3(0.86), vec3(0.0));\n" +
            "    // Bloom wash removed\n" +
            "    vec3 graded = acesFilmic(col * 1.04);\n" +
            "    col = mix(col, graded, 0.18 + nightFactor * 0.35);\n" +
            "\n" +
            "    // Gentle airy edge framing (stronger at night, ultra-light in day)\n" +
            "    vec2 vigPos = uv - 0.5;\n" +
            "    float vig = 1.0 - dot(vigPos, vigPos) * mix(0.12, 0.42, nightFactor);\n" +
            "    col = clamp(col * clamp(vig, 0.72, 1.0), 0.0, 1.0);\n" +
            "\n" +
            "    gl_FragColor = vec4(col, 1.0);\n" +
            "}\n";

    public static final String FALLBACK_FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "varying highp vec2 vUv;\n" +
            "uniform sampler2D uTexStageA;\n" +
            "void main() {\n" +
            "    gl_FragColor = vec4(texture2D(uTexStageA, clamp(vUv, 0.002, 0.998)).rgb, 1.0);\n" +
            "}\n";
}
