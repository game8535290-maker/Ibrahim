package com.example.engine.render

import android.opengl.GLES30
import android.util.Log

object Shaders {

    val MAIN_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;
        layout(location = 3) in vec3 aColor;

        uniform mat4 uMvpMatrix;
        uniform mat4 uModelMatrix;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vUv;
        out vec3 vColor;

        void main() {
            vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModelMatrix) * aNormal);
            vUv = aUv;
            vColor = aColor;
            gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
        }
    """.trimIndent()

    val MAIN_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vUv;
        in vec3 vColor;

        uniform vec3 uCameraPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uAmbientSky;
        uniform vec3 uAmbientGround;
        uniform vec3 uFogColor;
        uniform float uFogDensity;

        uniform vec3 uTintColor;
        uniform float uUseTint;
        uniform float uMetallic;
        uniform float uRoughness;
        uniform float uEmissive;
        uniform float uRainWetness;
        uniform float uTime;

        // Pattern mode: 0=solid, 1=asphalt, 2=building_windows, 3=terrain_grass, 4=truck_art, 5=checker_flag
        uniform int uPatternMode;

        // Player headlight spotlight
        uniform vec3 uHeadlightPos;
        uniform vec3 uHeadlightDir;
        uniform float uHeadlightOn;

        // Optional shadow disc under player car
        uniform vec3 uShadowPos;
        uniform float uShadowRadius;

        // Neon underglow light pool
        uniform vec3 uNeonPos;
        uniform vec3 uNeonColor;

        out vec4 fragColor;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        void main() {
            vec3 baseColor = mix(vColor, uTintColor, uUseTint);
            float roughness = uRoughness;
            float emissive = uEmissive;

            if (uPatternMode == 1) {
                // Detailed asphalt micro-grain & wet sheen
                float grain = hash21(floor(vWorldPos.xz * 7.0)) * 0.08 - 0.04;
                baseColor += grain;
                roughness = mix(0.85, 0.16, uRainWetness);
                // Puddle reflection patches during rain
                float puddle = smoothstep(0.58, 0.78, sin(vWorldPos.x * 0.14) * cos(vWorldPos.z * 0.12));
                roughness = mix(roughness, 0.08, puddle * uRainWetness);
            } else if (uPatternMode == 2) {
                // Building glass facade with glowing night windows
                vec2 grid = fract(vec2(vWorldPos.x + vWorldPos.z, vWorldPos.y) * 0.35);
                float isWindow = step(0.18, grid.x) * step(grid.x, 0.82) * step(0.22, grid.y) * step(grid.y, 0.78);
                float cellRand = hash21(floor(vec2(vWorldPos.x + vWorldPos.z, vWorldPos.y) * 0.35));
                float nightFactor = clamp(1.0 - uSunDir.y * 2.2, 0.0, 1.0);
                vec3 winColor = mix(vec3(0.22, 0.34, 0.48), vec3(1.0, 0.86, 0.56), step(0.38, cellRand) * nightFactor);
                baseColor = mix(baseColor, winColor, isWindow * 0.78);
                emissive += isWindow * step(0.38, cellRand) * nightFactor * 0.95;
                roughness = mix(roughness, 0.12, isWindow);
            } else if (uPatternMode == 3) {
                // Procedural grass / dirt / mountain rock blend
                float n = hash21(floor(vWorldPos.xz * 1.5)) * 0.08;
                float heightRock = smoothstep(7.0, 24.0, vWorldPos.y);
                vec3 rockCol = vec3(0.36, 0.35, 0.34);
                baseColor = mix(baseColor + n, rockCol + n, heightRock);
                roughness = mix(0.92, 0.55, uRainWetness);
            } else if (uPatternMode == 4) {
                // Vibrant Pakistani Truck Art motifs (geometric floral bands)
                float stripe = sin(vWorldPos.y * 14.0 + vWorldPos.x * 8.0) * 0.5 + 0.5;
                float diamond = abs(fract(vUv.x * 6.0) - 0.5) + abs(fract(vUv.y * 4.0) - 0.5);
                vec3 gold = vec3(1.0, 0.78, 0.12);
                vec3 magenta = vec3(0.92, 0.12, 0.52);
                vec3 emerald = vec3(0.08, 0.78, 0.44);
                vec3 motif = mix(magenta, gold, step(0.42, diamond));
                motif = mix(motif, emerald, step(0.75, stripe));
                baseColor = mix(baseColor, motif, 0.65);
            }

            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);
            vec3 L = normalize(uSunDir);

            // Hemisphere ambient
            float hemi = N.y * 0.5 + 0.5;
            vec3 ambient = mix(uAmbientGround, uAmbientSky, hemi) * baseColor;

            // Sun diffuse & Blinn-Phong / Fresnel specular
            float nDotL = max(dot(N, L), 0.0);
            vec3 diffuse = uSunColor * baseColor * nDotL;

            vec3 H = normalize(L + V);
            float shininess = mix(128.0, 8.0, clamp(roughness, 0.02, 1.0));
            float specPow = pow(max(dot(N, H), 0.0), shininess);
            float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.0);
            vec3 specColor = mix(vec3(0.06), baseColor, uMetallic);
            vec3 specular = uSunColor * (specColor + fresnel * 0.45) * specPow * mix(1.4, 0.2, roughness);

            // Sky reflection approximation on glossy paint & wet roads
            vec3 R = reflect(-V, N);
            float skyRefl = smoothstep(-0.1, 0.8, R.y);
            vec3 envRefl = mix(uAmbientGround, uAmbientSky * 1.35, skyRefl) * (1.0 - roughness) * (0.25 + 0.65 * fresnel + uMetallic * 0.4);

            // Player headlights spotlight cone
            vec3 headLightContrib = vec3(0.0);
            if (uHeadlightOn > 0.5) {
                vec3 toFrag = vWorldPos - uHeadlightPos;
                float dist = length(toFrag);
                if (dist < 85.0 && dist > 0.4) {
                    vec3 dirToFrag = toFrag / dist;
                    float spotCos = dot(dirToFrag, normalize(uHeadlightDir));
                    float spot = smoothstep(0.76, 0.94, spotCos);
                    float atten = 1.0 / (1.0 + 0.028 * dist + 0.0022 * dist * dist);
                    float lightNL = max(dot(N, -dirToFrag), 0.15);
                    headLightContrib = vec3(1.0, 0.95, 0.84) * baseColor * spot * atten * lightNL * 3.4;
                }
            }

            // Ground shadow projection under hero car
            float shadowFactor = 1.0;
            if (uShadowRadius > 0.1 && vWorldPos.y < uShadowPos.y + 0.45) {
                float d = length(vWorldPos.xz - uShadowPos.xz);
                shadowFactor = mix(0.32, 1.0, smoothstep(uShadowRadius * 0.55, uShadowRadius * 1.15, d));
            }

            // Neon underglow light pool on ground around chassis
            vec3 neonContrib = vec3(0.0);
            if (length(uNeonColor) > 0.01 && vWorldPos.y < uNeonPos.y + 0.55) {
                float nd = length(vWorldPos.xz - uNeonPos.xz);
                float glow = exp(-nd * 0.65) * 1.45;
                neonContrib = uNeonColor * glow * (0.45 + 0.55 * max(N.y, 0.0));
            }

            vec3 lit = (ambient + (diffuse + specular) * shadowFactor + envRefl + headLightContrib + neonContrib) + baseColor * emissive;

            // Distance atmospheric fog
            float camDist = length(uCameraPos - vWorldPos);
            float fogAmount = 1.0 - exp(-camDist * uFogDensity);
            vec3 finalColor = mix(lit, uFogColor, clamp(fogAmount, 0.0, 1.0));

            fragColor = vec4(finalColor, 1.0);
        }
    """.trimIndent()

    val WATER_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        uniform mat4 uMvpMatrix;
        uniform mat4 uModelMatrix;
        out vec3 vWorldPos;
        void main() {
            vec4 wp = uModelMatrix * vec4(aPosition, 1.0);
            vWorldPos = wp.xyz;
            gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
        }
    """.trimIndent()

    val WATER_FRAGMENT = """#version 300 es
        precision highp float;
        in vec3 vWorldPos;
        uniform float uTime;
        uniform vec3 uCameraPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uAmbientSky;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        out vec4 fragColor;

        void main() {
            float w1 = sin(vWorldPos.x * 0.35 + uTime * 2.1) * cos(vWorldPos.z * 0.28 - uTime * 1.7);
            float w2 = sin(vWorldPos.x * 0.72 - uTime * 2.9 + vWorldPos.z * 0.4);
            vec3 N = normalize(vec3((w1 + w2) * 0.08, 1.0, (w1 - w2) * 0.08));
            vec3 V = normalize(uCameraPos - vWorldPos);
            float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);

            vec3 deepColor = vec3(0.03, 0.16, 0.28);
            vec3 skyRefl = mix(deepColor, uAmbientSky * 1.4, clamp(fresnel * 1.2 + 0.25, 0.0, 1.0));

            vec3 H = normalize(normalize(uSunDir) + V);
            float sunSparkle = pow(max(dot(N, H), 0.0), 96.0);
            vec3 color = skyRefl + uSunColor * sunSparkle * 1.6;

            float camDist = length(uCameraPos - vWorldPos);
            float fogAmount = 1.0 - exp(-camDist * uFogDensity);
            color = mix(color, uFogColor, clamp(fogAmount, 0.0, 1.0));
            fragColor = vec4(color, 0.86);
        }
    """.trimIndent()

    val PARTICLE_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec4 aColor;
        layout(location = 2) in float aSize;
        uniform mat4 uViewProjMatrix;
        out vec4 vColor;
        void main() {
            vColor = aColor;
            gl_Position = uViewProjMatrix * vec4(aPosition, 1.0);
            gl_PointSize = aSize;
        }
    """.trimIndent()

    val PARTICLE_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec4 vColor;
        out vec4 fragColor;
        void main() {
            vec2 p = gl_PointCoord - vec2(0.5);
            if (dot(p, p) > 0.25) discard;
            fragColor = vColor;
        }
    """.trimIndent()

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("Shaders", "Link error: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return 0
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("Shaders", "Compile error: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}
