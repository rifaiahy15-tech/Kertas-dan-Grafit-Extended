package com.kertasgrafit.gl

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils

object GlTextureUtils {
    fun uploadBitmap(
        bitmap: Bitmap,
        repeat: Boolean = false,
        recycleBitmap: Boolean = true,
        nearest: Boolean = false
    ): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        val minFilter = when {
            nearest -> GLES30.GL_NEAREST
            repeat -> GLES30.GL_LINEAR_MIPMAP_LINEAR
            else -> GLES30.GL_LINEAR
        }
        val magFilter = if (nearest) GLES30.GL_NEAREST else GLES30.GL_LINEAR
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, minFilter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, magFilter)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        if (repeat && !nearest) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        if (recycleBitmap) bitmap.recycle()
        return texId
    }

    fun deleteTexture(texId: Int) {
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
        }
    }
}

private fun compileShaderProgram(vsSource: String, fsSource: String): Int {
    fun compile(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }
    val vs = compile(GLES30.GL_VERTEX_SHADER, vsSource)
    val fs = compile(GLES30.GL_FRAGMENT_SHADER, fsSource)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    val status = IntArray(1)
    GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    if (status[0] == 0) {
        val log = GLES30.glGetProgramInfoLog(prog)
        GLES30.glDeleteProgram(prog)
        throw RuntimeException("Program link error: $log")
    }
    return prog
}

class ShadowShader {
    val programId = compileShaderProgram(VS, FS)
    val uModel = GLES30.glGetUniformLocation(programId, "uModel")
    val uLightViewProj = GLES30.glGetUniformLocation(programId, "uLightViewProj")

    fun release() {
        GLES30.glDeleteProgram(programId)
    }

    companion object {
        private const val VS = """#version 300 es
            precision highp float;
            precision highp int;
            layout(location = 0) in vec3 aPos;
            uniform mat4 uModel;
            uniform mat4 uLightViewProj;
            void main() {
                gl_Position = uLightViewProj * uModel * vec4(aPos, 1.0);
            }
        """
        private const val FS = """#version 300 es
            precision mediump float;
            precision highp int;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(1.0);
            }
        """
    }
}

class BeamShader {
    val programId = compileShaderProgram(VS, FS)
    val uModel = GLES30.glGetUniformLocation(programId, "uModel")
    val uNormalMat = GLES30.glGetUniformLocation(programId, "uNormalMat")
    val uViewProj = GLES30.glGetUniformLocation(programId, "uViewProj")
    val uCamPos = GLES30.glGetUniformLocation(programId, "uCamPos")
    val uColor = GLES30.glGetUniformLocation(programId, "uColor")
    val uOpacity = GLES30.glGetUniformLocation(programId, "uOpacity")
    val uInnerMode = GLES30.glGetUniformLocation(programId, "uInnerMode")

    fun release() {
        GLES30.glDeleteProgram(programId)
    }

    companion object {
        private const val VS = """#version 300 es
            precision highp float;
            precision highp int;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uModel;
            uniform mat3 uNormalMat;
            uniform mat4 uViewProj;
            uniform vec3 uCamPos;
            out float vAxial;
            out float vFresnel;
            void main() {
                vAxial = aUv.y;
                vec4 wp = uModel * vec4(aPos, 1.0);
                vec3 wn = normalize(uNormalMat * aNormal);
                vec3 vw = normalize(uCamPos - wp.xyz);
                vFresnel = clamp(abs(dot(wn, vw)), 0.0, 1.0);
                gl_Position = uViewProj * wp;
            }
        """
        private const val FS = """#version 300 es
            precision mediump float;
            precision mediump int;
            uniform vec3 uColor;
            uniform float uOpacity;
            uniform int uInnerMode;
            in float vAxial;
            in float vFresnel;
            out vec4 fragColor;
            void main() {
                float f = max(vFresnel, 1e-4);
                float t = clamp(vAxial, 1e-4, 1.0);
                float alpha;
                if (uInnerMode == 1) {
                    float edgeFade = f * sqrt(f);
                    float radialDrop = mix(1.0, 0.42, t);
                    float bulbSoft = smoothstep(0.0, 0.12, t);
                    alpha = uOpacity * edgeFade * radialDrop * bulbSoft;
                } else {
                    float edgeFade = f * f;
                    float d = 1.0 + t * 2.1;
                    float invSq = 1.0 / (d * d);
                    float endFade = 1.0 - smoothstep(0.68, 1.0, t);
                    float mouthRamp = smoothstep(0.0, 0.04, t);
                    alpha = uOpacity * edgeFade * invSq * endFade * mouthRamp;
                }
                if (alpha > 0.001) {
                    highp float dither = (fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5) * (0.9 / 255.0);
                    alpha = max(alpha + dither, 0.0);
                }
                fragColor = vec4(uColor, alpha);
            }
        """
    }
}

class SceneShader {
    val programId = compileShaderProgram(VS, FS)
    val uModel = GLES30.glGetUniformLocation(programId, "uModel")
    val uNormalMat = GLES30.glGetUniformLocation(programId, "uNormalMat")
    val uViewProj = GLES30.glGetUniformLocation(programId, "uViewProj")
    val uLightViewProj = GLES30.glGetUniformLocation(programId, "uLightViewProj")

    val uCamPos = GLES30.glGetUniformLocation(programId, "uCamPos")
    val uBaseColor = GLES30.glGetUniformLocation(programId, "uBaseColor")
    val uEmissive = GLES30.glGetUniformLocation(programId, "uEmissive")
    val uRoughness = GLES30.glGetUniformLocation(programId, "uRoughness")
    val uMetalness = GLES30.glGetUniformLocation(programId, "uMetalness")
    val uSpecular = GLES30.glGetUniformLocation(programId, "uSpecular")
    val uAlpha = GLES30.glGetUniformLocation(programId, "uAlpha")

    val uHasTex = GLES30.glGetUniformLocation(programId, "uHasTex")
    val uTex = GLES30.glGetUniformLocation(programId, "uTex")
    val uTexRepeat = GLES30.glGetUniformLocation(programId, "uTexRepeat")
    val uTexRot180 = GLES30.glGetUniformLocation(programId, "uTexRot180")
    val uTexFlipU = GLES30.glGetUniformLocation(programId, "uTexFlipU")

    val uUnlit = GLES30.glGetUniformLocation(programId, "uUnlit")
    val uDisableFog = GLES30.glGetUniformLocation(programId, "uDisableFog")
    val uExcludeSpotLight = GLES30.glGetUniformLocation(programId, "uExcludeSpotLight")
    val uReceiveShadow = GLES30.glGetUniformLocation(programId, "uReceiveShadow")
    val uShadowsEnabled = GLES30.glGetUniformLocation(programId, "uShadowsEnabled")
    val uShadowMap = GLES30.glGetUniformLocation(programId, "uShadowMap")
    val uShadowTexel = GLES30.glGetUniformLocation(programId, "uShadowTexel")

    val uExposure = GLES30.glGetUniformLocation(programId, "uExposure")
    val uEnvIntensity = GLES30.glGetUniformLocation(programId, "uEnvIntensity")
    val uFogColor = GLES30.glGetUniformLocation(programId, "uFogColor")
    val uFogDensity = GLES30.glGetUniformLocation(programId, "uFogDensity")

    val uHemiSky = GLES30.glGetUniformLocation(programId, "uHemiSky")
    val uHemiGround = GLES30.glGetUniformLocation(programId, "uHemiGround")
    val uHemiIntensity = GLES30.glGetUniformLocation(programId, "uHemiIntensity")

    val uKeyDir = GLES30.glGetUniformLocation(programId, "uKeyDir")
    val uKeyColor = GLES30.glGetUniformLocation(programId, "uKeyColor")
    val uKeyIntensity = GLES30.glGetUniformLocation(programId, "uKeyIntensity")

    val uRimDir = GLES30.glGetUniformLocation(programId, "uRimDir")
    val uRimColor = GLES30.glGetUniformLocation(programId, "uRimColor")
    val uRimIntensity = GLES30.glGetUniformLocation(programId, "uRimIntensity")

    val uPointPos = GLES30.glGetUniformLocation(programId, "uPointPos")
    val uPointColor = GLES30.glGetUniformLocation(programId, "uPointColor")
    val uPointIntensity = GLES30.glGetUniformLocation(programId, "uPointIntensity")
    val uPointDist = GLES30.glGetUniformLocation(programId, "uPointDist")

    val uSpotPos = GLES30.glGetUniformLocation(programId, "uSpotPos")
    val uSpotDir = GLES30.glGetUniformLocation(programId, "uSpotDir")
    val uSpotColor = GLES30.glGetUniformLocation(programId, "uSpotColor")
    val uSpotIntensity = GLES30.glGetUniformLocation(programId, "uSpotIntensity")
    val uSpotCosOuter = GLES30.glGetUniformLocation(programId, "uSpotCosOuter")
    val uSpotCosInner = GLES30.glGetUniformLocation(programId, "uSpotCosInner")
    val uSpotCoreIntensity = GLES30.glGetUniformLocation(programId, "uSpotCoreIntensity")
    val uSpotCoreCosOuter = GLES30.glGetUniformLocation(programId, "uSpotCoreCosOuter")
    val uSpotDist = GLES30.glGetUniformLocation(programId, "uSpotDist")
    val uSpotDecay = GLES30.glGetUniformLocation(programId, "uSpotDecay")

    fun release() {
        GLES30.glDeleteProgram(programId)
    }

    companion object {
        private const val VS = """#version 300 es
            precision highp float;
            precision highp int;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uModel;
            uniform mat3 uNormalMat;
            uniform mat4 uViewProj;
            uniform mat4 uLightViewProj;
            uniform vec3 uKeyDir;
            uniform vec2 uTexRepeat;
            uniform int uTexRot180;
            uniform int uTexFlipU;
            out vec3 vWorldPos;
            out vec3 vNormal;
            out vec2 vUv;
            out vec4 vShadowPos;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vec3 n = normalize(uNormalMat * aNormal);
                vWorldPos = wp.xyz;
                vNormal = n;
                vec2 uv = aUv * uTexRepeat;
                if (uTexFlipU == 1) uv.x = 1.0 - uv.x;
                if (uTexRot180 == 1) uv = vec2(1.0) - uv;
                vUv = uv;
                // Tight normal-offset bias eliminates acne without detaching or shrinking shadows
                float cosT = clamp(dot(n, uKeyDir), 0.0, 1.0);
                float normalOff = mix(0.012, 0.003, cosT);
                vShadowPos = uLightViewProj * vec4(wp.xyz + n * normalOff, 1.0);
                gl_Position = uViewProj * wp;
            }
        """

        private const val FS = """#version 300 es
            precision mediump float;
            precision mediump int;
            uniform highp vec3 uCamPos;
            uniform vec3 uBaseColor;
            uniform vec3 uEmissive;
            uniform float uRoughness;
            uniform float uMetalness;
            uniform float uSpecular;
            uniform float uAlpha;

            uniform int uHasTex;
            uniform sampler2D uTex;
            uniform int uUnlit;
            uniform int uDisableFog;
            uniform int uExcludeSpotLight;
            uniform int uReceiveShadow;
            uniform int uShadowsEnabled;
            uniform highp sampler2D uShadowMap;
            uniform highp float uShadowTexel;

            uniform float uExposure;
            uniform float uEnvIntensity;
            uniform vec3 uFogColor;
            uniform float uFogDensity;

            uniform vec3 uHemiSky;
            uniform vec3 uHemiGround;
            uniform float uHemiIntensity;

            uniform highp vec3 uKeyDir;
            uniform vec3 uKeyColor;
            uniform float uKeyIntensity;

            uniform vec3 uRimDir;
            uniform vec3 uRimColor;
            uniform float uRimIntensity;

            uniform highp vec3 uPointPos;
            uniform vec3 uPointColor;
            uniform float uPointIntensity;
            uniform float uPointDist;

            uniform highp vec3 uSpotPos;
            uniform highp vec3 uSpotDir;
            uniform vec3 uSpotColor;
            uniform float uSpotIntensity;
            uniform highp float uSpotCosOuter;
            uniform highp float uSpotCosInner;
            uniform float uSpotCoreIntensity;
            uniform highp float uSpotCoreCosOuter;
            uniform highp float uSpotDist;
            uniform highp float uSpotDecay;

            in highp vec3 vWorldPos;
            in vec3 vNormal;
            in highp vec2 vUv;
            in highp vec4 vShadowPos;
            out vec4 fragColor;

            vec3 acesFilmic(vec3 x) {
                return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
            }

            float sampleShadow(highp vec4 sp, vec3 n, vec3 lDir) {
                if (uShadowsEnabled == 0 || uReceiveShadow == 0) return 1.0;
                highp vec3 proj = sp.xyz / max(sp.w, 1e-5);
                proj = proj * 0.5 + 0.5;
                if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z < 0.0 || proj.z > 1.0) return 1.0;
                highp float bias = mix(0.0012, 0.00035, max(0.0, dot(n, lDir)));
                highp float zRef = proj.z - bias;
                highp float t = uShadowTexel * 1.15;
                // 4-tap rotated Poisson PCF: 2.25x faster than 3x3 grid and softer edges
                float shadow = 0.0;
                shadow += (zRef > texture(uShadowMap, proj.xy + vec2(-0.326, -0.406) * t).r) ? 0.0 : 1.0;
                shadow += (zRef > texture(uShadowMap, proj.xy + vec2(-0.840, -0.074) * t).r) ? 0.0 : 1.0;
                shadow += (zRef > texture(uShadowMap, proj.xy + vec2( 0.696,  0.457) * t).r) ? 0.0 : 1.0;
                shadow += (zRef > texture(uShadowMap, proj.xy + vec2( 0.507, -0.473) * t).r) ? 0.0 : 1.0;
                return shadow * 0.25;
            }

            vec3 evalLight(vec3 N, vec3 V, vec3 L, vec3 lCol, float intensity, vec3 diffCol, vec3 specCol, float shininess, float metalness) {
                float ndotl = max(dot(N, L), 0.0);
                if (ndotl <= 0.0 || intensity <= 0.0) return vec3(0.0);
                if (uSpecular <= 0.001) {
                    return diffCol * (0.3183099 * intensity * ndotl) * lCol;
                }
                vec3 H = normalize(L + V);
                float spec = pow(max(dot(N, H), 0.0), shininess) * ((shininess + 8.0) * 0.0397887);
                float directSpecScale = mix(0.12, 0.36, metalness);
                return (diffCol * 0.3183099 + specCol * spec * directSpecScale) * lCol * (intensity * ndotl);
            }

            void main() {
                vec4 texel = (uHasTex == 1) ? texture(uTex, vUv) : vec4(1.0);
                if (uUnlit == 1) {
                    vec3 c = uBaseColor * texel.rgb;
                    float a = uAlpha * texel.a;
                    if (a < 0.002) discard;
                    fragColor = vec4(c, a);
                    return;
                }

                // Fast sRGB->Linear approximation (avoids 3 expensive pow() calls per pixel on mobile GPUs)
                vec3 albedo = uBaseColor * (texel.rgb * texel.rgb);
                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) N = -N;
                vec3 V = normalize(uCamPos - vWorldPos);

                vec3 diffCol = albedo * (1.0 - uMetalness);
                vec3 specCol = mix(vec3(0.022), albedo, uMetalness) * uSpecular;
                float r = clamp(uRoughness, 0.05, 1.0);
                float shininess = mix(220.0, 6.0, r * r);

                // Hemisphere + studio ambient environment approximation (minimal reflections on non-metals)
                float hemiW = N.y * 0.5 + 0.5;
                vec3 hemiAmb = mix(uHemiGround, uHemiSky, hemiW) * uHemiIntensity;
                vec3 studioEnv = mix(uHemiGround * 0.65, vec3(0.86, 0.89, 0.95), hemiW) * (0.28 * uEnvIntensity);
                vec3 R = reflect(-V, N);
                float reflW = R.y * 0.5 + 0.5;
                vec3 reflEnv = mix(uHemiGround * 0.55, vec3(0.95, 0.96, 0.99), reflW) * (0.14 * uEnvIntensity);
                float om = max(1.0 - max(dot(N, V), 0.0), 0.0);
                float om2 = om * om;
                float fres = om2 * om2;
                float metalBoost = mix(0.08, 0.55, uMetalness);
                float fresScale = mix(0.16, 0.50, uMetalness);
                vec3 color = diffCol * (hemiAmb + studioEnv) + specCol * reflEnv * (metalBoost + fres * (1.0 - r) * fresScale);

                // Key Directional + 4-tap Rotated Poisson PCF Shadow
                float keyShadow = sampleShadow(vShadowPos, N, uKeyDir);
                color += evalLight(N, V, uKeyDir, uKeyColor, uKeyIntensity, diffCol, specCol, shininess, uMetalness) * keyShadow;

                // Rim Directional
                color += evalLight(N, V, uRimDir, uRimColor, uRimIntensity, diffCol, specCol, shininess, uMetalness);

                // Desk Lamp Point + Conic Spot (early-outs on squared distance and outer cone angle for low-end mobile GPUs)
                if (uExcludeSpotLight == 0) {
                    if (uPointIntensity > 0.001) {
                        vec3 pVec = uPointPos - vWorldPos;
                        float pDistSq = dot(pVec, pVec);
                        if (pDistSq < uPointDist * uPointDist) {
                            float pDist = sqrt(pDistSq);
                            vec3 pL = pVec / max(pDist, 1e-4);
                            float ndotlP = max(dot(N, pL), 0.0);
                            if (ndotlP > 0.0) {
                                float pLin = clamp(1.0 - pDist / uPointDist, 0.0, 1.0);
                                float att = pLin * pLin;
                                color += diffCol * (0.3183099 * uPointIntensity * att * ndotlP) * uPointColor;
                            }
                        }
                    }
                    if (uSpotIntensity > 0.001) {
                        // Quantize spotlight hit position to the shadow-map texel grid (~0.032 units) for cohesive pixelated spotlight edges
                        highp vec3 qPos = floor(vWorldPos * 31.25 + 0.5) * 0.032;
                        highp vec3 sVec = uSpotPos - qPos;
                        highp float sDistSq = dot(sVec, sVec);
                        if (sDistSq < uSpotDist * uSpotDist) {
                            highp float sDist = sqrt(sDistSq);
                            highp vec3 sL = sVec / max(sDist, 1e-4);
                            highp float theta = dot(-sL, uSpotDir);
                            if (theta > uSpotCosOuter) {
                                highp float att = 1.0 / (1.0 + 0.08 * sqrt(max(sDist, 1e-4)));
                                highp float ratio = clamp(sDist / max(uSpotDist, 1e-4), 0.0, 1.0);
                                highp float r2 = ratio * ratio;
                                highp float rf = clamp(1.0 - r2 * r2, 0.0, 1.0);
                                float rangeFade = rf * rf;
                                highp float outerCone = smoothstep(uSpotCosOuter, uSpotCosInner, theta);
                                highp float coreCone = step(uSpotCoreCosOuter, theta);
                                float totalSpot = uSpotIntensity * outerCone + uSpotCoreIntensity * coreCone;
                                color += evalLight(N, V, sL, uSpotColor, totalSpot * att * rangeFade, diffCol, specCol, shininess, uMetalness);
                            }
                        }
                    }
                }

                color += uEmissive;
                color = acesFilmic(color * uExposure);
                // Fast Linear->sRGB approximation (avoids 3 expensive pow() calls per pixel)
                color = sqrt(max(color, vec3(0.0)));

                if (uDisableFog == 0 && uFogDensity > 0.0) {
                    float dCam = length(uCamPos - vWorldPos);
                    float fd = uFogDensity * dCam;
                    float fogFactor = 1.0 - exp(-fd * fd);
                    color = mix(color, uFogColor, clamp(fogFactor, 0.0, 1.0));
                }
                // Lightweight screen-space IGN dither (highp for 1080p+ gl_FragCoord) eliminates 8-bit gradient banding
                highp float dither = (fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5) * (1.0 / 255.0);
                color = clamp(color + vec3(dither), 0.0, 1.0);
                fragColor = vec4(color, uAlpha * texel.a);
            }
        """
    }
}
