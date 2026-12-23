package com.example.engine3d

import android.opengl.GLES30
import android.util.Log

/**
 * Dedicated OpenGL ES 3.0 PBR + 2-Pass Anisotropic Hair-Card Shader Suite for Next-Gen Climbers.
 * Features:
 * - Linear lighting pipeline with ACES filmic tone mapping (no chalky 90s plastic highlights!)
 * - Cook-Torrance GGX microfacet specular BRDF + hemispheric Ardèche canyon sky IBL
 * - Cotangent-frame tangent-space normal mapping from real derived PBR normal maps
 * - Pre-integrated skin Subsurface Scattering (SSS) + micro-pore relief + fingertip chalk dust
 * - Knitwear & stretch-leggings microfiber grazing sheen + contact AO + bend folds
 * - Photorealistic cornea Fresnel gloss for recessed eye geometry
 * - Marschner / Kajiya-Kay dual-lobe anisotropic hair shader with alpha-cutout & soft backlit wisps
 */
object PbrCharacterShaders {
    private const val TAG = "PbrCharacterShaders"

    const val PBR_CHAR_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec3 vLocalPos;
        out vec2 vUv;

        void main() {
            vec4 world = uModel * vec4(aPos, 1.0);
            vWorldPos = world.xyz;
            vLocalPos = aPos;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val PBR_CHAR_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec3 vLocalPos;
        in vec2 vUv;

        uniform vec3 uColor;            // linear-ish tint albedo
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform float uRoughness;
        uniform float uMetallic;
        uniform float uAlpha;
        uniform sampler2D uAlbedoTex;
        uniform sampler2D uNormalTex;
        uniform float uUseAlbedoTex;    // 0 = solid, 1 = photo-tinted, 2 = direct photo (eyes/fabric)
        uniform float uUseNormalTex;
        uniform float uTexScale;
        uniform float uNormalStrength;
        uniform float uMaterialMode;    // 0=std/metal/rubber, 1=skin, 2=knitwear, 3=leggings/softshell, 4=eye, 5=scalp, 6=solid_hair
        uniform float uFoldAmount;
        uniform float uChalkAmount;     // fingertip magnesium dust (0..1)
        uniform float uContactAO;       // extra darkening under seams/belt/neck (0..1)
        uniform vec3 uSkyColor;
        uniform vec3 uGroundColor;

        out vec4 fragColor;

        const float PI = 3.14159265359;

        vec3 toLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 acesToneMap(vec3 x) {
            const float a = 2.51;
            const float b = 0.03;
            const float c = 2.43;
            const float d = 0.59;
            const float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        vec3 toSrgb(vec3 c) {
            return pow(clamp(c, vec3(0.0), vec3(1.0)), vec3(1.0 / 2.2));
        }

        // Cotangent-frame normal perturbation (seam-safe on smooth sculpted UV meshes)
        vec3 perturbNormal(vec3 N, vec3 pos, vec2 uv, vec3 mapN, float strength) {
            vec3 dp1 = dFdx(pos);
            vec3 dp2 = dFdy(pos);
            vec2 duv1 = dFdx(uv);
            vec2 duv2 = dFdy(uv);
            vec3 dp2perp = cross(dp2, N);
            vec3 dp1perp = cross(N, dp1);
            vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
            vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
            float invmax = inversesqrt(max(max(dot(T, T), dot(B, B)), 1e-6));
            vec3 nMap = mapN * 2.0 - 1.0;
            nMap.xy *= strength;
            return normalize(T * (nMap.x * invmax) + B * (nMap.y * invmax) + N * nMap.z);
        }

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a = roughness * roughness;
            float a2 = a * a;
            float NdotH = max(dot(N, H), 0.0);
            float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
            return a2 / max(PI * denom * denom, 1e-5);
        }

        float geometrySchlickGGX(float NdotV, float roughness) {
            float r = (roughness + 1.0);
            float k = (r * r) * 0.125;
            return NdotV / max(NdotV * (1.0 - k) + k, 1e-5);
        }

        float geometrySmith(float NdotV, float NdotL, float roughness) {
            return geometrySchlickGGX(NdotV, roughness) * geometrySchlickGGX(NdotL, roughness);
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
        }

        void main() {
            vec3 geomN = normalize(vWorldNormal);
            vec3 N = geomN;
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(L + V);

            vec2 uv = vUv * uTexScale;
            vec3 baseColor = toLinear(uColor);

            if (uUseAlbedoTex > 0.5) {
                vec3 texSample = toLinear(texture(uAlbedoTex, uv).rgb);
                if (uUseAlbedoTex > 1.5) {
                    // Direct photorealistic texture (iris/eye, knitwear, leggings) tinted subtly
                    baseColor = texSample * mix(vec3(1.0), toLinear(uColor) * 1.18, 0.25);
                    if (uMaterialMode > 3.5 && uMaterialMode < 4.5) {
                        baseColor = texSample; // Exact eye iris & sclera color
                    }
                } else {
                    // Skin / webbing photo normalized around neutral brightness so character tint stays accurate
                    vec3 normPhoto = texSample / max(dot(texSample, vec3(0.3, 0.5, 0.2)), 0.15);
                    baseColor = baseColor * mix(vec3(1.0), clamp(normPhoto, 0.65, 1.32), 0.72);
                }
            }

            if (uUseNormalTex > 0.5) {
                vec3 nTex = texture(uNormalTex, uv).rgb;
                N = perturbNormal(N, vWorldPos, uv, nTex, uNormalStrength);
            }

            // Dynamic textile micro-creases & seam contact AO
            float rough = clamp(uRoughness, 0.04, 0.99);
            float metal = clamp(uMetallic, 0.0, 1.0);
            float ao = 1.0 - clamp(uContactAO, 0.0, 0.65);

            if (uMaterialMode > 1.5 && uMaterialMode < 3.5) {
                float foldWave = sin(vLocalPos.y * 54.0 + sin(vLocalPos.x * 22.0) * 1.6);
                float crease = sin(vLocalPos.y * 105.0 - vLocalPos.z * 38.0);
                float w = (foldWave * 0.65 + crease * 0.35) * 0.5 + 0.5;
                float fAmp = clamp(uFoldAmount + 0.18, 0.0, 1.0);
                ao *= mix(1.0, 0.76 + w * 0.28, fAmp * 0.52);
                N = normalize(N + vec3(0.0, cos(vLocalPos.y * 54.0) * fAmp * 0.09, 0.0));
                // Slight knee/shoulder stretch brightening on leggings
                if (uMaterialMode > 2.5) {
                    rough = mix(rough, rough - 0.12, pow(1.0 - max(dot(N, V), 0.0), 2.5) * 0.55);
                }
            }

            // Subtle magnesium chalk dust on climber fingertips & palms
            if (uChalkAmount > 0.01) {
                float chalkMask = smoothstep(0.32, 0.85, vUv.y) * uChalkAmount;
                baseColor = mix(baseColor, toLinear(vec3(0.93, 0.92, 0.90)), chalkMask * 0.52);
                rough = mix(rough, 0.94, chalkMask * 0.6);
            }

            // Scalp cap soft root gradient (zero bald-spot sheen!)
            if (uMaterialMode > 4.5 && uMaterialMode < 5.5) {
                float fiber = sin(vLocalPos.x * 260.0 + vLocalPos.z * 160.0) * 0.5 + 0.5;
                baseColor *= 0.72 + fiber * 0.26;
                rough = 0.84;
            }
            // Watertight sculpted solid hair hood & ponytail: fine silky strand relief & root depth
            if (uMaterialMode > 5.5 && uMaterialMode < 6.5) {
                float fineStrands = sin(vUv.x * 165.0 + sin(vUv.y * 14.0) * 2.2) * 0.5 + 0.5;
                float broadLocks = sin(vUv.x * 44.0 + sin(vUv.y * 8.0) * 1.1) * 0.5 + 0.5;
                float depthAO = mix(0.68, 1.08, fineStrands * 0.45 + broadLocks * 0.55);
                float tipWarm = smoothstep(0.35, 0.96, vUv.y);
                baseColor = baseColor * depthAO * mix(vec3(0.86, 0.82, 0.78), vec3(1.18, 1.06, 0.94), tipWarm);
                N = normalize(N + vec3(cos(vUv.x * 165.0) * 0.14, 0.0, sin(vUv.x * 44.0) * 0.10));
                rough = mix(0.46, 0.34, broadLocks);
            }

            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float rawNdotL = dot(N, L);

            // Key sun + soft warm fill + cool Ardèche canyon rim light
            vec3 sunRadiance = vec3(3.15, 2.86, 2.50);
            vec3 fillDir = normalize(vec3(-L.x * 0.75, 0.35, -L.z * 0.75));
            vec3 fillRadiance = toLinear(uSkyColor) * 0.62;
            float rimNdotL = max(dot(N, fillDir), 0.0);
            float fresnelRim = pow(1.0 - NdotV, 4.0);

            vec3 F0 = mix(vec3(0.04), baseColor, metal);
            float D = distributionGGX(N, H, rough);
            float G = geometrySmith(NdotV, NdotL, rough);
            vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
            vec3 spec = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metal);

            // Hemispheric sky/ground ambient IBL
            float upFrac = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
            vec3 envIrr = mix(toLinear(uGroundColor) * 0.68, toLinear(uSkyColor) * 0.92, upFrac);
            vec3 diffuse = kD * baseColor / PI;
            vec3 direct = (diffuse + spec) * sunRadiance * NdotL;
            vec3 ambient = baseColor * envIrr * ao;

            // Mode-specific photorealistic shading overrides
            if (uMaterialMode > 0.5 && uMaterialMode < 1.5) {
                // Human skin: pre-integrated soft wrap diffuse + warm amber-red SSS terminator
                float wrap = clamp((rawNdotL + 0.28) / 1.28, 0.0, 1.0);
                float sssBand = smoothstep(-0.32, 0.16, rawNdotL) * (1.0 - smoothstep(0.16, 0.72, rawNdotL));
                float backSSS = pow(clamp(dot(V, -L), 0.0, 1.0), 3.0) * (1.0 - NdotV) * 0.42;
                vec3 sssColor = vec3(0.92, 0.24, 0.14) * (sssBand * 0.34 + backSSS);
                direct = (kD * baseColor / PI * mix(NdotL, wrap, 0.48) + spec * 0.85 * NdotL) * sunRadiance
                       + sssColor * baseColor * 1.45;
                // Natural subtle warm rim bounce
                ambient += baseColor * fillRadiance * rimNdotL * 0.35;
            } else if (uMaterialMode > 1.5 && uMaterialMode < 3.5) {
                // Fabric microfiber velvet grazing sheen (cotton knit & elastane leggings)
                float sheenStrength = (uMaterialMode > 2.5) ? 0.18 : 0.26;
                vec3 sheenCol = mix(baseColor, vec3(1.0), 0.35);
                float velvet = pow(1.0 - NdotV, 3.0) * (0.4 + 0.6 * NdotL);
                direct += sheenCol * velvet * sheenStrength;
                ambient += baseColor * fillRadiance * fresnelRim * 0.24;
            } else if (uMaterialMode > 3.5 && uMaterialMode < 4.5) {
                // Living eye cornea: crisp glossy clearcoat specular + soft upper-lid socket shadow
                float lidAO = smoothstep(0.26, 0.62, vUv.y) * 0.34 + 0.66;
                float eyeSpec = distributionGGX(N, H, 0.05) * 0.055 * NdotL;
                vec3 corneaSky = toLinear(uSkyColor) * pow(1.0 - NdotV, 3.6) * 0.85;
                direct = (baseColor / PI) * sunRadiance * (0.35 + 0.65 * NdotL) * lidAO
                       + vec3(eyeSpec) * sunRadiance + corneaSky;
                ambient = baseColor * envIrr * 1.25 * lidAO;
            } else if (uMaterialMode > 5.5 && uMaterialMode < 6.5) {
                // Angle-consistent rich espresso hair: restrained silk sheen tinted to hair color
                // (never flashes white/blonde on backlit/top angles, never crushes to pure black in shadow!)
                vec3 tBase = normalize(vec3(0.0, 0.94, -0.34));
                vec3 t1 = normalize(tBase + N * 0.14);
                vec3 t2 = normalize(tBase - N * 0.18);
                float sinTH1 = sqrt(max(1.0 - dot(t1, H) * dot(t1, H), 0.0));
                float sinTH2 = sqrt(max(1.0 - dot(t2, H) * dot(t2, H), 0.0));
                float specR = pow(sinTH1, 86.0) * 0.075;
                float specTRT = pow(sinTH2, 34.0) * 0.105;
                float wrap = clamp((rawNdotL + 0.58) / 1.58, 0.0, 1.0);
                // Hair-colored sheen (warm chestnut-espresso, NOT pure white!) clamped safely
                vec3 sheenTone = mix(baseColor * 1.9, vec3(0.24, 0.14, 0.09), 0.42);
                vec3 hairSpec = min(sheenTone * (specR + specTRT), vec3(0.16));
                direct = (baseColor / PI * wrap * 1.15 + hairSpec * (0.30 + 0.70 * NdotL)) * sunRadiance * 0.78;
                // Gentle balanced hemispherical fill keeps dark brown clearly legible from every angle
                vec3 minHairFill = vec3(0.045, 0.036, 0.030);
                ambient = baseColor * max(envIrr * 1.35, minHairFill * 2.2) * ao + baseColor * fillRadiance * fresnelRim * 0.18;
            }

            // Slight sky Fresnel reflection on metallic buckles / hardware
            if (metal > 0.5) {
                vec3 reflSky = mix(toLinear(uGroundColor), toLinear(uSkyColor), clamp(reflect(-V, N).y * 0.5 + 0.5, 0.0, 1.0));
                ambient += reflSky * fresnelSchlick(NdotV, F0) * 0.65;
            }

            vec3 linearColor = direct + ambient;
            vec3 mapped = toSrgb(acesToneMap(linearColor * 1.08));
            fragColor = vec4(mapped, uAlpha);
        }
    """

    // --- 2-Pass Anisotropic Alpha-Cutout / Alpha-Blended Hair-Card Shader ---
    const val HAIR_CARD_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform vec3 uHairSway;     // (swayX, swayY, bounce) driven by physics spring-damper!
        uniform float uTime;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec2 vUv;
        out float vTipFactor;

        void main() {
            // Root of each hair card sits at v = 0, free swaying tip at v = 1
            float tipWeight = clamp(aUv.y, 0.0, 1.0);
            // Smooth quadratic bend so roots stay locked tight to the scalp with zero gaps!
            float bend = tipWeight * tipWeight;
            vec3 pos = aPos;
            float strandPhase = aPos.x * 38.0 + aPos.z * 29.0;
            float breeze = sin(uTime * 2.1 + strandPhase) * 0.0085 + sin(uTime * 3.7 + strandPhase * 1.4) * 0.003;
            pos.x += (uHairSway.x * 0.14 + breeze) * bend;
            pos.y += (uHairSway.y * 0.08 - abs(uHairSway.z) * 0.015) * bend;
            pos.z += (uHairSway.z * 0.07 + cos(uTime * 1.8 + strandPhase) * 0.004) * bend;

            vec4 world = uModel * vec4(pos, 1.0);
            vWorldPos = world.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            vTipFactor = tipWeight;
            gl_Position = uMVP * vec4(pos, 1.0);
        }
    """

    const val HAIR_CARD_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec2 vUv;
        in float vTipFactor;

        uniform sampler2D uHairTex;       // RGB = photorealistic wavy brown fibers, A = strand cutout mask
        uniform sampler2D uHairNormalTex; // Directional strand normal map
        uniform vec3 uHairTint;
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uSkyColor;
        uniform vec3 uGroundColor;
        uniform float uAlphaCutoff;       // 0.36 for core cutout pass, 0.04 for soft alpha-blend fringe pass
        uniform float uAlphaPass;         // 0.0 = opaque core cutout, 1.0 = wispy alpha-blended tips
        uniform float uOpacityScale;

        out vec4 fragColor;

        vec3 toLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 acesToneMap(vec3 x) {
            const float a = 2.51;
            const float b = 0.03;
            const float c = 2.43;
            const float d = 0.59;
            const float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        vec3 toSrgb(vec3 c) {
            return pow(clamp(c, vec3(0.0), vec3(1.0)), vec3(1.0 / 2.2));
        }

        float kajiyaSpec(vec3 T, vec3 H, float exponent) {
            float TdotH = dot(T, H);
            float sinTH = sqrt(max(1.0 - TdotH * TdotH, 0.0));
            return pow(sinTH, exponent);
        }

        void main() {
            vec4 hTex = texture(uHairTex, vUv);
            float alpha = hTex.a * uOpacityScale;

            // Core pass: crisp alpha-cutout depth writing prevents sorting glitches
            if (uAlphaPass < 0.5) {
                if (alpha < uAlphaCutoff) discard;
            } else {
                // Fringe pass: only delicate semi-transparent edges & wispy tips
                if (alpha < 0.03) discard;
            }

            vec3 N = normalize(vWorldNormal);
            // Double-sided normal flip for thin curved hair ribbons
            if (!gl_FrontFacing) N = -N;

            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(L + V);

            // Hair tangent runs along the strand vertically; perturb gently with strand normal map
            vec3 strandN = texture(uHairNormalTex, vUv).rgb * 2.0 - 1.0;
            vec3 worldT = normalize(vec3(strandN.x * 0.28, -0.96, strandN.y * 0.28));
            // Shift primary & secondary tangent lobes (Marschner R & TRT simulation!)
            vec3 tShift1 = normalize(worldT + N * 0.16);
            vec3 tShift2 = normalize(worldT - N * 0.22);

            float NdotL = dot(N, L);
            float wrapDiff = clamp((NdotL + 0.52) / 1.52, 0.0, 1.0);

            // Natural root-to-tip depth gradient: richer dark roots on scalp, sun-warmed tips!
            float rootAO = mix(0.56, 1.08, smoothstep(0.0, 0.85, vTipFactor));
            vec3 albedo = toLinear(hTex.rgb) * mix(vec3(1.0), toLinear(uHairTint) * 1.45, 0.35) * rootAO;

            // Primary glossy white-gold hair band (R lobe) + warm chestnut internal bounce (TRT lobe)
            float specR = kajiyaSpec(tShift1, H, 78.0) * 0.52;
            float specTRT = kajiyaSpec(tShift2, H, 26.0) * 0.36;
            vec3 specCol = vec3(1.0, 0.94, 0.85) * specR + (albedo * 2.4 + vec3(0.28, 0.12, 0.05)) * specTRT;

            // Gorgeous warm backlight translucency when sun hits behind Julia's curls!
            float backLight = pow(clamp(dot(V, -L), 0.0, 1.0), 3.4);
            float edgeTrans = mix(0.32, 1.15, vTipFactor);
            vec3 transmission = albedo * vec3(1.85, 0.82, 0.38) * backLight * edgeTrans * 1.35;

            vec3 sunRadiance = vec3(2.85, 2.58, 2.25);
            vec3 envIrr = mix(toLinear(uGroundColor) * 0.72, toLinear(uSkyColor) * 0.95, clamp(N.y * 0.5 + 0.5, 0.0, 1.0));

            vec3 linearColor = albedo * envIrr * 0.92
                             + albedo * sunRadiance * wrapDiff * 0.58
                             + specCol * sunRadiance * (0.28 + 0.72 * wrapDiff) * 0.42
                             + transmission;

            vec3 mapped = toSrgb(acesToneMap(linearColor * 1.06));
            float outAlpha = (uAlphaPass < 0.5) ? 1.0 : clamp(alpha * 1.25, 0.0, 0.94);
            fragColor = vec4(mapped, outAlpha);
        }
    """

    fun createProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            Log.e(TAG, "Program link failed: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compile(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}

internal class PbrCharUniforms(val prog: Int) {
    val uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
    val uModel = GLES30.glGetUniformLocation(prog, "uModel")
    val uColor = GLES30.glGetUniformLocation(prog, "uColor")
    val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
    val uRoughness = GLES30.glGetUniformLocation(prog, "uRoughness")
    val uMetallic = GLES30.glGetUniformLocation(prog, "uMetallic")
    val uAlpha = GLES30.glGetUniformLocation(prog, "uAlpha")
    val uAlbedoTex = GLES30.glGetUniformLocation(prog, "uAlbedoTex")
    val uNormalTex = GLES30.glGetUniformLocation(prog, "uNormalTex")
    val uUseAlbedoTex = GLES30.glGetUniformLocation(prog, "uUseAlbedoTex")
    val uUseNormalTex = GLES30.glGetUniformLocation(prog, "uUseNormalTex")
    val uTexScale = GLES30.glGetUniformLocation(prog, "uTexScale")
    val uNormalStrength = GLES30.glGetUniformLocation(prog, "uNormalStrength")
    val uMaterialMode = GLES30.glGetUniformLocation(prog, "uMaterialMode")
    val uFoldAmount = GLES30.glGetUniformLocation(prog, "uFoldAmount")
    val uChalkAmount = GLES30.glGetUniformLocation(prog, "uChalkAmount")
    val uContactAO = GLES30.glGetUniformLocation(prog, "uContactAO")
    val uSkyColor = GLES30.glGetUniformLocation(prog, "uSkyColor")
    val uGroundColor = GLES30.glGetUniformLocation(prog, "uGroundColor")
}

internal class HairCardUniforms(val prog: Int) {
    val uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
    val uModel = GLES30.glGetUniformLocation(prog, "uModel")
    val uHairSway = GLES30.glGetUniformLocation(prog, "uHairSway")
    val uTime = GLES30.glGetUniformLocation(prog, "uTime")
    val uHairTex = GLES30.glGetUniformLocation(prog, "uHairTex")
    val uHairNormalTex = GLES30.glGetUniformLocation(prog, "uHairNormalTex")
    val uHairTint = GLES30.glGetUniformLocation(prog, "uHairTint")
    val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
    val uSkyColor = GLES30.glGetUniformLocation(prog, "uSkyColor")
    val uGroundColor = GLES30.glGetUniformLocation(prog, "uGroundColor")
    val uAlphaCutoff = GLES30.glGetUniformLocation(prog, "uAlphaCutoff")
    val uAlphaPass = GLES30.glGetUniformLocation(prog, "uAlphaPass")
    val uOpacityScale = GLES30.glGetUniformLocation(prog, "uOpacityScale")
}
