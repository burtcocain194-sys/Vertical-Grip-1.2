package com.example.engine3d

import android.opengl.GLES30
import android.util.Log

object ClimbingShaders {
    private const val TAG = "ClimbingShaders"

    // --- 1. Fast Photorealistic 3D Rock Cliff Shader (3-4 texture fetches per pixel!) ---
    // Uses smooth macro vertex normals (physics polygons stay hidden) + real route rock photos
    // (Bilder 2-6) + zero-cost hardware dFdx/dFdy luminance relief bump + coastal wet splash zone.
    const val ROCK_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec2 vUv;

        void main() {
            vec4 world = uModel * vec4(aPos, 1.0);
            vWorldPos = world.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val ROCK_FRAGMENT = """#version 300 es
        precision mediump float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec2 vUv;

        uniform sampler2D uRockTex;       // Primary seamless rock texture
        uniform sampler2D uRockMixTex;    // Secondary rock texture (wet base / mineral blend)
        uniform sampler2D uGripTex;       // R=grip, G=chalk, B=edge curvature, A=cast shadow
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uClimberTorso;
        uniform vec3 uClimberLH;
        uniform vec3 uClimberRH;
        uniform float uHeatmapAlpha;
        uniform float uBrushActive;
        uniform vec3 uBrushPos;
        uniform float uBrushRadius;
        uniform vec3 uBrushColor;
        uniform float uAimActive;
        uniform vec3 uAimPos;
        uniform float uAimGrip;
        uniform float uTexTileScale;
        uniform float uWetBaseHeight;
        uniform float uWetness;
        uniform float uBumpStrength;
        uniform vec3 uRockTint;
        uniform vec3 uFogColor;

        out vec4 fragColor;

        float luma(vec3 c) {
            return dot(c, vec3(0.299, 0.587, 0.114));
        }

        // Fast smooth hash/noise for macro mineral variation & anti-tiling masks
        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float vnoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        // Dual-scale rotated anti-tiling sample eliminates repeating patterns & keeps close-ups razor sharp!
        vec3 sampleAntiTiled(sampler2D tex, vec2 uv) {
            // Layer A: primary close-up limestone photo scale
            vec3 cA = texture(tex, uv).rgb;
            // Layer B: rotated 37 deg, offset & irrational scale (eliminates repeating grid across 26m cliffs)
            mat2 rot = mat2(0.7986, -0.6018, 0.6018, 0.7986);
            vec2 uvB = (rot * uv) * 0.67 + vec2(0.41, 0.67);
            vec3 cB = texture(tex, uvB).rgb;
            // Layer C: low-frequency organic blend mask
            float m = smoothstep(0.26, 0.74, vnoise(uv * 0.80 + vec2(1.7, -2.3)));
            vec3 mixed = mix(cA, cB, m * 0.68);
            // Layer D: high-frequency crisp mineral grain & micro-fissure overlay for close-up realism
            vec2 uvD = uv * 2.85 + vec2(0.19, 0.53);
            float dLum = luma(texture(tex, uvD).rgb);
            float detailBoost = clamp(0.84 + (dLum - 0.5) * 0.52, 0.64, 1.24);
            return mixed * detailBoost;
        }

        void main() {
            vec3 geomN = normalize(vWorldNormal);
            // True 3-axis triplanar weights eliminate UV stretching on vertical piers, arch corners, dihedrals & ledges!
            vec3 triW = pow(abs(geomN) + vec3(0.0001), vec3(4.0));
            triW /= (triW.x + triW.y + triW.z);

            vec2 uvXY = vWorldPos.xy * uTexTileScale;
            vec2 uvXZ = vWorldPos.xz * (uTexTileScale * 0.94);
            vec2 uvZY = vWorldPos.zy * (uTexTileScale * 0.98);

            vec3 primaryPhoto =
                sampleAntiTiled(uRockTex, uvXY) * triW.z +
                sampleAntiTiled(uRockTex, uvXZ) * triW.y +
                sampleAntiTiled(uRockTex, uvZY) * triW.x;

            // Blend warm ochre karst relief photo lightly into overhangs & arch transition lips for authentic depth
            float overhangMix = smoothstep(0.05, -0.55, geomN.y) * 0.55 +
                smoothstep(0.55, 0.95, abs(geomN.x)) * 0.28;
            if (overhangMix > 0.02) {
                vec3 karstDetail =
                    sampleAntiTiled(uRockMixTex, uvXY * 1.12 + vec2(0.27, 0.14)) * triW.z +
                    sampleAntiTiled(uRockMixTex, uvXZ * 1.08 + vec2(0.19, 0.31)) * triW.y +
                    sampleAntiTiled(uRockMixTex, uvZY * 1.12 + vec2(0.11, 0.23)) * triW.x;
                primaryPhoto = mix(primaryPhoto, karstDetail, clamp(overhangMix, 0.0, 0.58));
            }

            // Coastal splash-zone / wet mineral band blend
            float wetZone = 0.0;
            vec3 baseRock = primaryPhoto;
            if (uWetBaseHeight > 0.01) {
                float waveNoise = (vnoise(vWorldPos.xz * 0.9) - 0.5) * 0.55;
                wetZone = 1.0 - smoothstep(uWetBaseHeight * 0.42 + waveNoise, uWetBaseHeight + waveNoise, vWorldPos.y);
                if (wetZone > 0.01) {
                    vec3 wetPhoto = sampleAntiTiled(uRockMixTex, uvXY * 1.08 + vec2(0.3, 0.1));
                    baseRock = mix(primaryPhoto, wetPhoto, wetZone * 0.76);
                }
            }

            // Macro geological strata, lichen & iron-oxide variation (breaks uniformity across 26 m!)
            float nMacro1 = vnoise(vWorldPos.xy * 0.16 + vec2(3.1, 1.4));
            float nMacro2 = vnoise(vec2(vWorldPos.x * 0.09, vWorldPos.y * 0.42) + vec2(-2.2, 5.7));
            float strata = smoothstep(0.25, 0.78, nMacro2);
            vec3 warmOxide = vec3(1.07, 0.98, 0.89);
            vec3 coolMineral = vec3(0.92, 0.95, 1.02);
            vec3 lichenTint = vec3(0.88, 0.93, 0.78);
            vec3 macroTint = mix(coolMineral, warmOxide, strata);
            float lichenMask = smoothstep(0.68, 0.88, nMacro1) * smoothstep(0.05, 0.55, geomN.y + 0.32);
            macroTint = mix(macroTint, lichenTint, lichenMask * 0.35);
            // Large-scale brightness undulation so cliffs feel natural, never wallpapered
            float macroShade = 0.85 + nMacro1 * 0.25;
            baseRock = baseRock * uRockTint * macroTint * macroShade;

            float rockLum = luma(baseRock);
            float localWet = clamp(max(uWetness, wetZone * 0.90), 0.0, 1.0);
            if (localWet > 0.02) {
                baseRock = mix(vec3(rockLum), baseRock, 1.18) * mix(1.0, 0.62, localWet);
            }

            // Crisp screen-space micro-relief bump from luminance derivatives
            float bScale = uBumpStrength * 0.21;
            vec3 dPosX = dFdx(vWorldPos);
            vec3 dPosY = dFdy(vWorldPos);
            float dLumX = dFdx(rockLum);
            float dLumY = dFdy(rockLum);
            vec3 bumpGrad = (dPosX * dLumX + dPosY * dLumY);
            float gLen = length(bumpGrad);
            vec3 N = gLen > 1e-5
                ? normalize(geomN - (bumpGrad / max(gLen, 0.012)) * clamp(gLen * bScale * 22.0, 0.0, 0.62))
                : geomN;

            // Live grip / chalk / edge curvature / baked directional cast shadow map
            vec4 gSample = texture(uGripTex, clamp(vUv, 0.0, 1.0));
            float grip = gSample.r;
            float chalk = gSample.g;
            float curv = (gSample.b - 0.5) * 2.0;
            float castShadow = gSample.a;

            vec3 L = normalize(uSunDir);
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 H = normalize(L + V);

            float pocketAO = smoothstep(0.06, 0.58, rockLum) * 0.38 + 0.62;
            float overhangAO = smoothstep(-0.78, 0.42, geomN.y) * 0.44 + 0.56;
            float crackAO = clamp(0.88 + curv * 0.25, 0.64, 1.16);
            float ao = pocketAO * overhangAO * crackAO;

            float chalkAmt = clamp(chalk * 0.58, 0.0, 0.50) * (1.0 - localWet * 0.65);
            vec3 albedo = mix(baseRock, vec3(0.94, 0.93, 0.90), chalkAmt);

            if (uHeatmapAlpha > 0.005) {
                vec3 lowCol = vec3(0.72, 0.20, 0.18);
                vec3 midCol = vec3(0.88, 0.66, 0.22);
                vec3 highCol = vec3(0.16, 0.74, 0.46);
                vec3 heat = grip < 0.55
                    ? mix(lowCol, midCol, clamp((grip - 0.18) / 0.37, 0.0, 1.0))
                    : mix(midCol, highCol, clamp((grip - 0.55) / 0.35, 0.0, 1.0));
                albedo = mix(albedo, heat, uHeatmapAlpha * 0.58);
            }

            float dTorso = length((vWorldPos.xy - (uClimberTorso.xy + vec2(0.18, -0.16))) * vec2(1.0, 0.72));
            float dLH = length(vWorldPos.xy - (uClimberLH.xy + vec2(0.08, -0.07)));
            float dRH = length(vWorldPos.xy - (uClimberRH.xy + vec2(0.08, -0.07)));
            float shadow = smoothstep(0.18, 0.76, dTorso) * smoothstep(0.06, 0.28, dLH) * smoothstep(0.06, 0.28, dRH);
            float climberShadow = mix(0.54, 1.0, shadow);

            float totalSunShadow = climberShadow * castShadow;
            float NdotL = max(dot(N, L), 0.0);
            float wrapDiff = clamp((dot(N, L) + 0.12) / 1.12, 0.0, 1.0);
            vec3 sunColor = vec3(1.28, 1.18, 0.98);
            vec3 hemiAmb = mix(vec3(0.20, 0.25, 0.33), vec3(0.42, 0.55, 0.72), geomN.y * 0.5 + 0.5);

            float ledgeMask = smoothstep(0.06, 0.42, geomN.y) * smoothstep(0.04, 0.36, curv + 0.18);
            vec3 edgeCatch = vec3(1.12, 0.99, 0.80) * ledgeMask * 0.24 * totalSunShadow;

            float specPow = mix(18.0, 68.0, localWet);
            float specStr = mix(0.04, 0.38, localWet);
            float spec = pow(max(dot(N, H), 1e-4), specPow) * specStr * NdotL * totalSunShadow;

            vec3 lit = albedo * (hemiAmb * ao + sunColor * mix(NdotL, wrapDiff, 0.22) * 0.96 * totalSunShadow * ao + edgeCatch) + sunColor * spec;

            if (uBrushActive > 0.5) {
                float dB = length(vWorldPos.xy - uBrushPos.xy);
                float ring = smoothstep(uBrushRadius - 0.045, uBrushRadius - 0.01, dB) *
                             (1.0 - smoothstep(uBrushRadius - 0.005, uBrushRadius + 0.025, dB));
                lit = mix(lit, uBrushColor, clamp(ring * 0.95 + (1.0 - smoothstep(0.0, uBrushRadius, dB)) * 0.15, 0.0, 0.92));
            }

            if (uAimActive > 0.5) {
                float dA = length(vWorldPos.xy - uAimPos.xy);
                float ring = smoothstep(0.13, 0.155, dA) * (1.0 - smoothstep(0.155, 0.185, dA));
                float dotC = 1.0 - smoothstep(0.02, 0.04, dA);
                vec3 aimCol = uAimGrip >= 0.72
                    ? vec3(0.22, 0.88, 0.54)
                    : (uAimGrip >= 0.48 ? vec3(0.96, 0.76, 0.24) : vec3(0.94, 0.32, 0.28));
                lit = mix(lit, aimCol, clamp(ring * 0.95 + dotC * 0.85, 0.0, 1.0));
            }

            float dist = length(uCamPos - vWorldPos);
            float fog = smoothstep(22.0, 58.0, dist);
            vec3 fogCol = (dot(uFogColor, vec3(1.0)) > 0.05) ? uFogColor : vec3(0.62, 0.79, 0.94);
            vec3 finalColor = mix(lit, fogCol, fog * 0.46);
            finalColor = (finalColor * (2.51 * finalColor + 0.03)) / (finalColor * (2.43 * finalColor + 0.59) + 0.14);
            fragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
        }
    """

    // --- 2. Lifelike Lit Mesh Shader (Subsurface Skin, Textile Mechanics, Foliage & Water) ---
    const val SOLID_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uVP;
        uniform mediump float uMaterialMode;
        uniform highp float uTime;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec3 vLocalPos;
        out vec2 vUv;

        void main() {
            vec4 w = uModel * vec4(aPos, 1.0);
            if (uMaterialMode > 3.5 && uMaterialMode < 4.5) {
                // Gentle multi-directional Ardèche river surface waves along vertices
                float w1 = sin(w.x * 1.15 + w.z * 0.72 + uTime * 1.65) * 0.032;
                float w2 = cos(w.x * 0.84 - w.z * 1.48 + uTime * 2.15) * 0.022;
                float w3 = sin((w.x - w.z) * 2.35 - uTime * 2.75) * 0.011;
                w.y += w1 + w2 + w3;
            } else if (uMaterialMode > 4.5) {
                // Organic breeze sway on foliage crowns, shrubs & riverside reeds (roots stay anchored!)
                float swayWeight = clamp((aPos.y + 0.35) * 0.85, 0.0, 1.0);
                float phase = w.x * 0.55 + w.z * 0.42;
                float gust = sin(uTime * 1.45 + phase) * 0.048 + sin(uTime * 2.85 + phase * 1.7) * 0.016;
                w.x += gust * swayWeight;
                w.z += cos(uTime * 1.25 + phase * 0.9) * 0.028 * swayWeight;
            }
            vWorldPos = w.xyz;
            vLocalPos = aPos;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            gl_Position = (uMaterialMode > 3.5) ? (uVP * w) : (uMVP * vec4(aPos, 1.0));
        }
    """

    const val SOLID_FRAGMENT = """#version 300 es
        precision mediump float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec3 vLocalPos;
        in vec2 vUv;

        uniform vec3 uColor;
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform float uRoughness;
        uniform float uAlpha;
        uniform sampler2D uTex;
        uniform float uUseTex;      // 0 = untextured, 1 = triplanar world-space, 2 = mesh UV
        uniform float uTexScale;
        uniform float uTexStrength;
        uniform mediump float uMaterialMode; // 0 = standard, 1 = skin (SSS), 2 = fabric (folds/sheen), 3 = hair (anisotropic sheen), 4 = water (Ardeche emerald river)
        uniform float uFoldAmount;   // 0..1 joint-bend wrinkle intensity for textile mechanics
        uniform vec3 uFogColor;
        uniform highp float uTime;

        out vec4 fragColor;

        void main() {
            vec3 geomN = normalize(vWorldNormal);
            vec3 N = geomN;
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(L + V);

            vec3 albedo = uColor;
            float texLum = 0.5;
            if (uUseTex > 0.5 && uMaterialMode < 3.5) {
                vec3 texCol;
                if (uUseTex > 1.5) {
                    texCol = texture(uTex, vUv * uTexScale).rgb;
                    texLum = dot(texCol, vec3(0.299, 0.587, 0.114));
                    if (uMaterialMode > 0.5 && uMaterialMode < 2.5) {
                        // Tint neutral skin/fabric texture cleanly by character color!
                        albedo = mix(uColor, uColor * (0.68 + texCol * 0.62), uTexStrength);
                    } else {
                        // Multiply preserves both crisp dark details (dogbone stitches/mortar) & uColor tint!
                        albedo = mix(uColor, uColor * texCol, uTexStrength);
                    }
                } else {
                    vec3 an = abs(geomN);
                    vec2 uvProj = an.y > 0.65
                        ? vWorldPos.xz
                        : (an.x > 0.65 ? vWorldPos.zy : vWorldPos.xy);
                    texCol = texture(uTex, uvProj * uTexScale).rgb;
                    texLum = dot(texCol, vec3(0.299, 0.587, 0.114));
                    albedo = mix(uColor, uColor * (0.50 + texCol * 0.88), uTexStrength);
                }

                // Subtle micro-bump from texture luminance for crisp fabric weave & skin pores
                if (uMaterialMode > 0.5 && uMaterialMode < 2.5) {
                    vec3 dpx = dFdx(vWorldPos);
                    vec3 dpy = dFdy(vWorldPos);
                    vec3 bGrad = dpx * dFdx(texLum) + dpy * dFdy(texLum);
                    float bl = length(bGrad);
                    if (bl > 1e-5) {
                        float bAmp = (uMaterialMode > 1.5) ? 0.24 : 0.08;
                        N = normalize(N - (bGrad / max(bl, 0.02)) * clamp(bl * 8.0 * bAmp, 0.0, 0.22));
                    }
                }
            }

            // Textile Mechanics: dynamic joint-bend compression folds & contact AO shadows
            if (uMaterialMode > 1.5 && uMaterialMode < 2.5) {
                float foldWave = sin(vLocalPos.y * 42.0 + sin(vLocalPos.x * 26.0) * 1.4) * 0.5 + 0.5;
                float fineCrease = sin(vLocalPos.y * 85.0 - vLocalPos.z * 32.0) * 0.5 + 0.5;
                float wrinkle = mix(foldWave, fineCrease, 0.35);
                float foldAmt = clamp(uFoldAmount + 0.22, 0.0, 1.0);
                // Darken concave fabric creases subtly for realistic draped clothing depth
                float creaseAO = mix(1.0, 0.72 + wrinkle * 0.34, foldAmt * 0.58);
                // Soft vertical seam/hem contact darkening near edges
                float waistShadow = smoothstep(-0.24, -0.06, vLocalPos.y) * 0.12 + 0.88;
                albedo *= creaseAO * waistShadow;
                // Tilt normal subtly along textile folds
                float fSlope = cos(vLocalPos.y * 42.0 + sin(vLocalPos.x * 26.0) * 1.4) * foldAmt * 0.20;
                N = normalize(N + vec3(0.0, fSlope, fSlope * 0.5));
            }

            float rawNdotL = dot(N, L);
            float NdotL = max(rawNdotL, 0.0);
            float wrapDiff = clamp((rawNdotL + 0.20) / 1.20, 0.0, 1.0);
            vec3 hemi = mix(vec3(0.30, 0.28, 0.26), vec3(0.46, 0.56, 0.68), N.y * 0.5 + 0.5);
            vec3 sun = vec3(1.16, 1.07, 0.96);

            vec3 diffuseLight;
            vec3 extraSpec = vec3(0.0);
            float outAlpha = uAlpha;

            if (uMaterialMode > 0.5 && uMaterialMode < 1.5) {
                // Warm Subsurface Scattering (SSS) terminator for lifelike human skin!
                float sssBand = smoothstep(-0.35, 0.18, rawNdotL) * (1.0 - smoothstep(0.18, 0.65, rawNdotL));
                vec3 sssTint = vec3(0.95, 0.34, 0.22) * sssBand * 0.22;
                diffuseLight = hemi * 0.96 + sun * mix(NdotL, wrapDiff, 0.42) * 0.86 + sssTint;
                // Soft natural skin oil sheen
                float skinSpec = pow(max(dot(N, H), 1e-4), 22.0) * 0.14 * NdotL;
                extraSpec = sun * skinSpec;
            } else if (uMaterialMode > 1.5 && uMaterialMode < 2.5) {
                // Fabric Sheen (Velvet/Cotton/Stretch-Leggings grazing rim reflection)
                float grazing = pow(max(1.0 - max(dot(N, V), 0.0), 1e-4), 2.8);
                float sheenStrength = mix(0.28, 0.14, clamp(uRoughness, 0.0, 1.0));
                diffuseLight = hemi * 0.95 + sun * mix(NdotL, wrapDiff, 0.34) * 0.86;
                extraSpec = mix(albedo, vec3(1.0), 0.38) * grazing * sheenStrength;
            } else if (uMaterialMode > 2.5 && uMaterialMode < 3.5) {
                // Fine fibrous hair strands + softer silky anisotropic sheen (avoids glossy helmet look)
                float strandA = sin(vLocalPos.x * 185.0 + vLocalPos.z * 95.0 + sin(vLocalPos.y * 48.0) * 1.6);
                float strandB = sin(vLocalPos.z * 210.0 - vLocalPos.x * 120.0 + vLocalPos.y * 36.0);
                float strandGrain = (strandA * 0.6 + strandB * 0.4) * 0.5 + 0.5;
                albedo *= (0.80 + strandGrain * 0.34);
                vec3 T = normalize(cross(N, vec3(1.0, 0.0, 0.0)) + vec3(0.0, 0.001, 0.0));
                float TdotH = dot(T, H);
                float aniso = pow(max(sqrt(max(1.0 - TdotH * TdotH, 0.0)), 1e-4), 34.0);
                float roughScale = clamp(1.15 - uRoughness, 0.15, 0.9);
                diffuseLight = hemi * 0.90 + sun * mix(NdotL, wrapDiff, 0.32) * 0.84;
                extraSpec = mix(albedo * 1.5, vec3(1.0, 0.95, 0.86), 0.25) * aniso * (0.14 + 0.16 * strandGrain) * roughScale * (0.35 + 0.65 * NdotL);
            } else if (uMaterialMode > 3.5 && uMaterialMode < 4.5) {
                // Emerald-turquoise Ardèche river driven by dual-layer scrolling waterSurface UV map!
                float t = uTime;
                vec2 wp = vWorldPos.xz;
                // Counter-scrolling rotated UV layers prevent any visible grid tiling
                mat2 rotW = mat2(0.866, -0.5, 0.5, 0.866);
                vec2 uvA = vUv * vec2(5.2, 11.5) + vec2(t * 0.018, -t * 0.068);
                vec2 uvB = (rotW * (vUv * vec2(6.8, 14.0))) + vec2(-t * 0.024, -t * 0.044);
                vec4 wA = (uUseTex > 0.5) ? texture(uTex, uvA) : vec4(0.5, 0.5, 0.15, 0.0);
                vec4 wB = (uUseTex > 0.5) ? texture(uTex, uvB) : vec4(0.5, 0.5, 0.12, 0.0);

                // Unpack tangent-space ripple slopes from R/G channels
                vec2 slope = (wA.rg - 0.5) * 0.42 + (wB.rg - 0.5) * 0.36;
                float microR = sin(wp.x * 3.1 + wp.y * 1.4 + t * 1.9) * 0.022 + cos(wp.x * 2.2 - wp.y * 3.7 + t * 2.3) * 0.018;
                vec3 rippleN = normalize(vec3(slope.x + microR, 1.0, slope.y - microR * 0.8));
                N = normalize(mix(N, rippleN, 0.84));
                float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 1e-4), 3.0);

                // Depth gradient directly from mesh UV across river width (works on Pont d'Arc AND Balazuc!)
                float bankDist = abs(vUv.x - 0.5) * 2.0; // 0 = center deep channel, 1 = bank edge
                float shallowMask = smoothstep(0.32, 0.86, bankDist);
                vec3 deepEmerald = vec3(0.04, 0.30, 0.28);
                vec3 midTurquoise = vec3(0.09, 0.46, 0.40);
                vec3 shallowPebble = vec3(0.34, 0.46, 0.29);
                vec3 baseWater = mix(deepEmerald, midTurquoise, smoothstep(0.10, 0.55, bankDist));
                baseWater = mix(baseWater, shallowPebble, shallowMask * 0.62);
                albedo = mix(baseWater, uColor, 0.18);

                // Crisp Voronoi underwater caustic web (B channel) strongest in sunlit shallows!
                float caustics = pow(clamp((wA.b + wB.b) * 0.68, 0.0, 1.0), 1.65);
                albedo += vec3(0.24, 0.34, 0.22) * caustics * (0.42 + 0.58 * shallowMask);

                // Delicate white current foam streaks (A channel) + gentle animated shoreline edge foam
                float currentFoam = clamp((wA.a * 0.65 + wB.a * 0.55) - 0.48, 0.0, 1.0) * 0.55;
                float edgeWave = sin(wp.y * 1.9 + t * 2.2) * 0.045;
                float shoreFoam = smoothstep(0.62 + edgeWave, 0.78 + edgeWave, bankDist) *
                    (0.55 + 0.45 * sin(wp.y * 3.4 - t * 1.6)) * 0.65;
                float totalFoam = clamp(currentFoam + shoreFoam, 0.0, 0.82);

                // Cool cast shadows under Pont d'Arc tunnel (z≈-3.2, x≈12.6) & Pont de Balazuc (z≈-7.8, x>19.5)
                float underPontDarc = (1.0 - smoothstep(2.2, 6.2, abs(wp.y + 3.2))) *
                    (1.0 - smoothstep(5.5, 11.0, abs(wp.x - 12.6)));
                float underBalazuc = (1.0 - smoothstep(0.9, 2.8, abs(wp.y + 7.8))) *
                    smoothstep(19.5, 22.0, wp.x);
                float archShade = mix(1.0, 0.42, clamp(max(underPontDarc, underBalazuc), 0.0, 1.0));

                albedo = mix(albedo, vec3(0.90, 0.96, 0.95), totalFoam * 0.68);
                vec3 skyRefl = mix(vec3(0.28, 0.56, 0.70), vec3(0.68, 0.86, 0.99), fresnel);
                float specGlint = pow(max(dot(N, H), 1e-4), 120.0) * 1.15 * archShade;
                float broadGlint = pow(max(dot(N, H), 1e-4), 24.0) * 0.22 * archShade;
                diffuseLight = (hemi * 0.84 + sun * max(dot(N, L), 0.0) * 0.78) * archShade;
                extraSpec = (skyRefl * fresnel * 0.72 + sun * (specGlint + broadGlint)) * (1.0 - totalFoam * 0.65);
            } else if (uMaterialMode > 5.5) {
                // Soft semi-transparent rock/chalk smoke dust wisps (ZERO hard cartoon sphere edges!)
                float centerFade = pow(clamp(abs(dot(geomN, V)), 0.0, 1.0), 2.15);
                float wisp = 0.58 + 0.42 * sin(vLocalPos.x * 4.8 + vLocalPos.y * 3.9 + uTime * 2.1) *
                    cos(vLocalPos.z * 5.2 - vLocalPos.y * 4.3);
                diffuseLight = hemi * 0.88 + sun * wrapDiff * 0.62;
                outAlpha = clamp(uAlpha * centerFade * wisp, 0.0, 0.55);
            } else if (uMaterialMode > 4.5) {
                // Lush Mediterranean foliage (leaf cluster UV bump, canopy AO, sunlit SSS translucency!)
                vec3 leafTex = (uUseTex > 0.5) ? texture(uTex, vUv * uTexScale).rgb : vec3(0.75);
                texLum = dot(leafTex, vec3(0.299, 0.587, 0.114));
                albedo = mix(uColor, uColor * (0.42 + leafTex * 1.08), uTexStrength);

                // Crisp leaf-cluster screen-space bump so crowns read as thousands of individual leaves!
                vec3 dpx = dFdx(vWorldPos);
                vec3 dpy = dFdy(vWorldPos);
                vec3 bGrad = dpx * dFdx(texLum) + dpy * dFdy(texLum);
                float bl = length(bGrad);
                if (bl > 1e-5) {
                    N = normalize(N - (bGrad / max(bl, 0.02)) * clamp(bl * 26.0, 0.0, 0.56));
                }

                // Soft interior crown AO (darker cool olive underneath, warm bright canopy top)
                float crownAO = clamp(0.62 + (vLocalPos.y + 0.55) * 0.34 + texLum * 0.30, 0.44, 1.18);
                float leafNdotL = clamp((dot(N, L) + 0.32) / 1.32, 0.0, 1.0);
                // Warm golden-green backlit subsurface translucency when sun hits leaves!
                float backLit = pow(clamp(dot(V, -L), 0.0, 1.0), 2.2) * 0.45 +
                    smoothstep(-0.25, 0.55, dot(N, L)) * 0.16;
                vec3 sssLeaf = vec3(0.58, 0.86, 0.24) * backLit * (0.35 + 0.65 * texLum);
                diffuseLight = (hemi * 0.92 + sun * leafNdotL * 0.95) * crownAO + sssLeaf;
                float leafSheen = pow(max(dot(N, H), 1e-4), 18.0) * 0.10 * max(dot(N, L), 0.0);
                extraSpec = sun * leafSheen;
            } else {
                diffuseLight = hemi * 0.94 + sun * mix(NdotL, wrapDiff, 0.28) * 0.88;
            }

            float specPow = mix(84.0, 8.0, clamp(uRoughness, 0.0, 1.0));
            float specStr = (uMaterialMode > 0.5 && uMaterialMode < 3.5 || uMaterialMode > 4.5)
                ? 0.04
                : mix(0.72, 0.02, clamp(uRoughness, 0.0, 1.0));
            float spec = (uMaterialMode > 5.5) ? 0.0 : pow(max(dot(N, H), 1e-4), specPow) * specStr * NdotL;
            float rim = (uMaterialMode > 5.5) ? 0.0 : pow(max(1.0 - max(dot(N, V), 0.0), 1e-4), 3.4) * mix(0.24, 0.05, clamp(uRoughness, 0.0, 1.0));

            vec3 col = albedo * diffuseLight + extraSpec + sun * spec + vec3(0.84, 0.91, 0.98) * rim;

            float dist = length(uCamPos - vWorldPos);
            float fog = smoothstep(24.0, 62.0, dist);
            vec3 fogCol = (dot(uFogColor, vec3(1.0)) > 0.05) ? uFogColor : vec3(0.62, 0.79, 0.94);
            col = mix(col, fogCol, fog * 0.48);

            col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
            fragColor = vec4(clamp(col, 0.0, 1.0), outAlpha);
        }
    """

    // --- 3. Atmospheric Per-Crag Daylight Sky Dome ---
    const val SKY_VERTEX = """#version 300 es
        const vec2 VERTS[3] = vec2[3](
            vec2(-1.0, -1.0),
            vec2( 3.0, -1.0),
            vec2(-1.0,  3.0)
        );
        out vec2 vScreen;
        void main() {
            vec2 p = VERTS[gl_VertexID];
            vScreen = p * 0.5 + 0.5;
            gl_Position = vec4(p, 0.999, 1.0);
        }
    """

    const val SKY_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec2 vScreen;
        uniform vec3 uSkyZenith;
        uniform vec3 uSkyHorizon;
        uniform vec2 uSunScreenPos;
        out vec4 fragColor;

        void main() {
            vec3 zenith = (dot(uSkyZenith, vec3(1.0)) > 0.05) ? uSkyZenith : vec3(0.11, 0.38, 0.78);
            vec3 horizon = (dot(uSkyHorizon, vec3(1.0)) > 0.05) ? uSkyHorizon : vec3(0.84, 0.92, 0.98);
            vec3 upper = mix(horizon, zenith, 0.70);
            vec3 mid = mix(horizon, zenith, 0.36);
            float y = clamp(vScreen.y, 0.0, 1.0);
            float x = vScreen.x;

            vec3 sky;
            if (y > 0.68) {
                sky = mix(upper, zenith, (y - 0.68) / 0.32);
            } else if (y > 0.42) {
                sky = mix(mid, upper, (y - 0.42) / 0.26);
            } else {
                sky = mix(horizon, mid, y / 0.42);
            }

            vec2 sunPos = (uSunScreenPos.x > 0.01 || uSunScreenPos.y > 0.01) ? uSunScreenPos : vec2(0.80, 0.83);
            float sunDist = length(vScreen - sunPos);
            float horizonWarmth = exp(-(y - 0.24) * (y - 0.24) * 16.0) * (0.35 + 0.65 * x);
            sky += vec3(0.12, 0.07, 0.02) * horizonWarmth;

            // High wispy cirrus streaks
            float c1 = sin(x * 8.2 + sin(y * 16.0) * 0.65) * sin((y - 0.56) * 10.5);
            float c2 = sin(x * 15.0 - 1.7 + y * 5.0) * sin((y - 0.72) * 15.0);
            float cirrus = smoothstep(0.32, 0.88, c1 * 0.62 + c2 * 0.44) * smoothstep(0.46, 0.64, y);
            sky = mix(sky, vec3(0.96, 0.97, 0.99), cirrus * 0.26);

            // Soft sunlit alpine cumulus puffs
            float puffA = exp(-dot((vScreen - vec2(0.19, 0.70)) * vec2(3.6, 8.8), (vScreen - vec2(0.19, 0.70)) * vec2(3.6, 8.8)))
                + 0.78 * exp(-dot((vScreen - vec2(0.28, 0.72)) * vec2(4.4, 9.6), (vScreen - vec2(0.28, 0.72)) * vec2(4.4, 9.6)))
                + 0.55 * exp(-dot((vScreen - vec2(0.11, 0.68)) * vec2(5.2, 11.2), (vScreen - vec2(0.11, 0.68)) * vec2(5.2, 11.2)));
            float puffB = exp(-dot((vScreen - vec2(0.56, 0.79)) * vec2(3.8, 9.8), (vScreen - vec2(0.56, 0.79)) * vec2(3.8, 9.8)))
                + 0.68 * exp(-dot((vScreen - vec2(0.65, 0.77)) * vec2(4.8, 11.0), (vScreen - vec2(0.65, 0.77)) * vec2(4.8, 11.0)));
            float puffC = exp(-dot((vScreen - vec2(0.87, 0.58)) * vec2(3.5, 9.2), (vScreen - vec2(0.87, 0.58)) * vec2(3.5, 9.2)));
            float cloudAlpha = clamp(smoothstep(0.45, 0.96, max(max(puffA, puffB), puffC)), 0.0, 1.0);
            float cloudShade = smoothstep(0.64, 0.80, y + 0.06 * sin(x * 12.0));
            vec3 cloudCol = mix(vec3(0.79, 0.86, 0.94), vec3(0.99, 0.98, 0.95), cloudShade);
            sky = mix(sky, cloudCol, cloudAlpha * 0.54);

            sky += vec3(1.0, 0.94, 0.80) * exp(-sunDist * sunDist * 14.0) * 0.40;
            sky += vec3(1.0, 0.99, 0.92) * smoothstep(0.068, 0.012, sunDist) * 0.58;
            fragColor = vec4(clamp(sky, 0.0, 1.0), 1.0);
        }
    """

    fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(s)}")
        }
        return s
    }
}
