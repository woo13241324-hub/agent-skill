package com.mochicam.app.filters

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.hardware.HardwareBuffer
import android.media.ImageReader

/** "input" is a reserved keyword in AGSL, so the source shader uniform is "uSource". */
const val SOURCE_UNIFORM = "uSource"

/** Normalized (0..1) face geometry from ML Kit, used to drive localized beauty effects. */
data class FaceGeometry(
    val faceCenter: Pair<Float, Float>,
    val faceRadii: Pair<Float, Float>,
    val lipCenter: Pair<Float, Float>,
    val lipRadii: Pair<Float, Float>,
    val eyeL: Pair<Float, Float>,
    val eyeR: Pair<Float, Float>,
    val eyeRadius: Float,
    val cheekL: Pair<Float, Float>,
    val cheekR: Pair<Float, Float>,
) {
    fun mirrored(): FaceGeometry = FaceGeometry(
        (1f - faceCenter.first) to faceCenter.second,
        faceRadii,
        (1f - lipCenter.first) to lipCenter.second,
        lipRadii,
        (1f - eyeR.first) to eyeR.second,
        (1f - eyeL.first) to eyeL.second,
        eyeRadius,
        (1f - cheekR.first) to cheekR.second,
        (1f - cheekL.first) to cheekL.second,
    )

    /** Remaps normalized coords after a center crop. Returns null when the face left the crop. */
    fun remap(ox: Float, oy: Float, sx: Float, sy: Float): FaceGeometry? {
        fun mapN(v: Float, o: Float, s: Float): Float? {
            val nv = (v - o) / s
            return if (nv in 0f..1f) nv else null
        }
        val fx = mapN(faceCenter.first, ox, sx) ?: return null
        val fy = mapN(faceCenter.second, oy, sy) ?: return null
        val lx = mapN(lipCenter.first, ox, sx) ?: return null
        val ly = mapN(lipCenter.second, oy, sy) ?: return null
        val elx = mapN(eyeL.first, ox, sx) ?: return null
        val ely = mapN(eyeL.second, oy, sy) ?: return null
        val erx = mapN(eyeR.first, ox, sx) ?: return null
        val ery = mapN(eyeR.second, oy, sy) ?: return null
        val clx = mapN(cheekL.first, ox, sx) ?: return null
        val cly = mapN(cheekL.second, oy, sy) ?: return null
        val crx = mapN(cheekR.first, ox, sx) ?: return null
        val cry = mapN(cheekR.second, oy, sy) ?: return null
        return FaceGeometry(
            fx to fy,
            (faceRadii.first / sx) to (faceRadii.second / sy),
            lx to ly,
            (lipRadii.first / sx) to (lipRadii.second / sy),
            elx to ely,
            erx to ery,
            eyeRadius / sx,
            clx to cly,
            crx to cry,
        )
    }
}

/** User beauty adjustments (SODA/Ulike-style: 피부 · 얼굴 · 메이크업). */
data class BeautyState(
    val soft: Float = 0f,
    val glow: Float = 0f,
    val warm: Float = 0f,
    val faceShrink: Float = 0f,
    val eyeBig: Float = 0f,
    val lipStrength: Float = 0f,
    val lipColor: Int = 0xFFE86A92.toInt(),
    val blush: Float = 0f,
    val eyeMakeup: Float = 0f,
)

object FilterShader {
    const val SOURCE_UNIFORM = "uSource"

    // A little extra punch so the filters (and the strength slider) read clearly on a phone screen.
    private const val FILTER_GAIN = 1.22f

    val AGSL: String = """
        uniform shader uSource;
        uniform float2 uResolution;
        uniform float uIntensity;
        uniform float uExposure;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uTemperature;
        uniform float uTint;
        uniform float uFade;
        uniform float uVignette;
        uniform float uGrain;
        uniform float uSoft;
        uniform float uGlow;
        uniform float uMono;
        uniform float uSepia;
        uniform float3 uShadowTint;
        uniform float3 uHighlightTint;
        uniform float uSplit;
        uniform float2 uFaceCenter;
        uniform float2 uFaceRadii;
        uniform float2 uLipCenter;
        uniform float2 uLipRadii;
        uniform float2 uEyeL;
        uniform float2 uEyeR;
        uniform float uEyeRadius;
        uniform float2 uCheekL;
        uniform float2 uCheekR;
        uniform float uFaceShrink;
        uniform float uEyeBig;
        uniform float uLipStrength;
        uniform float3 uLipColor;
        uniform float uBlush;
        uniform float uEyeMakeup;

        half4 main(float2 fragCoord) {
            float2 zero = float2(0.0);
            float2 maxC = uResolution - float2(1.0);
            float2 c = clamp(fragCoord, zero, maxC);

            // 얼굴 축소: pull sampling coords outward inside the face ellipse
            if (uFaceShrink > 0.001 && uFaceRadii.x > 1.0) {
                float2 d = (c - uFaceCenter) / uFaceRadii;
                float e = dot(d, d);
                if (e < 1.0) {
                    float k = uFaceShrink * 0.22 * (1.0 - e) * (1.0 - e);
                    c = uFaceCenter + (c - uFaceCenter) * (1.0 + k);
                }
            }
            // 눈 크기: stretch content around each eye outward
            if (uEyeBig > 0.001 && uEyeRadius > 1.0) {
                float2 dl = (c - uEyeL) / float2(uEyeRadius);
                float el = dot(dl, dl);
                if (el < 1.0) {
                    float k = uEyeBig * 0.25 * (1.0 - el) * (1.0 - el);
                    c = uEyeL + (c - uEyeL) * (1.0 + k);
                }
                float2 dr = (c - uEyeR) / float2(uEyeRadius);
                float er = dot(dr, dr);
                if (er < 1.0) {
                    float k = uEyeBig * 0.25 * (1.0 - er) * (1.0 - er);
                    c = uEyeR + (c - uEyeR) * (1.0 + k);
                }
            }

            float4 src = float4(uSource.eval(c));
            float3 col = src.rgb;
            float3 blurred = col;

            if (uSoft > 0.001 || uGlow > 0.001) {
                float amt = max(uSoft, 0.35);
                float r = amt * max(uResolution.x, uResolution.y) * 0.006;
                float3 b = col * 4.0;
                b += float3(uSource.eval(clamp(c + float2(r, 0.0), zero, maxC)).rgb) * 2.0;
                b += float3(uSource.eval(clamp(c - float2(r, 0.0), zero, maxC)).rgb) * 2.0;
                b += float3(uSource.eval(clamp(c + float2(0.0, r), zero, maxC)).rgb) * 2.0;
                b += float3(uSource.eval(clamp(c - float2(0.0, r), zero, maxC)).rgb) * 2.0;
                b += float3(uSource.eval(clamp(c + float2(r, r), zero, maxC)).rgb);
                b += float3(uSource.eval(clamp(c + float2(-r, r), zero, maxC)).rgb);
                b += float3(uSource.eval(clamp(c + float2(r, -r), zero, maxC)).rgb);
                b += float3(uSource.eval(clamp(c + float2(-r, -r), zero, maxC)).rgb);
                blurred = b / 16.0;
            }

            // face mask: smoothing is stronger on skin
            float faceMask = 0.0;
            if (uFaceRadii.x > 1.0) {
                float2 df = (fragCoord - uFaceCenter) / uFaceRadii;
                float ef = dot(df, df);
                faceMask = 1.0 - smoothstep(0.6, 1.15, ef);
            }
            if (uSoft > 0.001) {
                col = mix(col, blurred, clamp(uSoft * (1.0 + 0.7 * faceMask), 0.0, 1.0));
            }

            // white balance + exposure
            col = float3(
                col.r * (1.0 + uTemperature * 0.18),
                col.g * (1.0 + uTint * 0.10),
                col.b * (1.0 - uTemperature * 0.18)
            ) * uExposure;

            // contrast around mid-grey
            col = (col - float3(0.5)) * uContrast + float3(0.5);

            // saturation
            float luma = dot(col, float3(0.2126, 0.7152, 0.0722));
            col = mix(float3(luma), col, uSaturation);

            // split toning: tint shadows and highlights separately
            float shadowW = 1.0 - smoothstep(0.0, 0.55, luma);
            float highW = smoothstep(0.45, 1.0, luma);
            col = col + uShadowTint * (shadowW * uSplit);
            col = col + uHighlightTint * (highW * uSplit);

            // black & white / sepia
            float l2 = dot(col, float3(0.2126, 0.7152, 0.0722));
            col = mix(col, float3(l2), clamp(uMono, 0.0, 1.0));
            float3 sep = float3(l2 * 1.07, l2 * 0.95, l2 * 0.78);
            col = mix(col, sep, clamp(uSepia, 0.0, 1.0));

            // 메이크업: 립 틴트
            if (uLipStrength > 0.001 && uLipRadii.x > 1.0) {
                float2 dl = (fragCoord - uLipCenter) / uLipRadii;
                float le = dot(dl, dl);
                float mask = 1.0 - smoothstep(0.45, 1.0, le);
                float ll = dot(col, float3(0.2126, 0.7152, 0.0722));
                float3 tinted = uLipColor * (0.45 + 0.75 * ll);
                col = mix(col, clamp(tinted, float3(0.0), float3(1.0)), clamp(uLipStrength * mask, 0.0, 1.0));
            }
            // 메이크업: 블러셔
            if (uBlush > 0.001 && uFaceRadii.x > 1.0) {
                float2 cheekRadii = float2(uFaceRadii.x * 0.42, uFaceRadii.y * 0.30);
                float2 dcl = (fragCoord - uCheekL) / cheekRadii;
                float2 dcr = (fragCoord - uCheekR) / cheekRadii;
                float m = max(
                    1.0 - smoothstep(0.25, 1.0, dot(dcl, dcl)),
                    1.0 - smoothstep(0.25, 1.0, dot(dcr, dcr))
                );
                col = col + float3(1.0, 0.42, 0.44) * (uBlush * m * 0.16);
            }
            // 메이크업: 아이섀도
            if (uEyeMakeup > 0.001 && uEyeRadius > 1.0) {
                float2 dL = (fragCoord - uEyeL) / float2(uEyeRadius * 1.35);
                float2 dR = (fragCoord - uEyeR) / float2(uEyeRadius * 1.35);
                float eL = dot(dL, dL);
                float eR = dot(dR, dR);
                float ringL = smoothstep(0.30, 0.85, eL) * (1.0 - smoothstep(1.05, 1.50, eL));
                float ringR = smoothstep(0.30, 0.85, eR) * (1.0 - smoothstep(1.05, 1.50, eR));
                float ring = max(ringL, ringR);
                float ll = dot(col, float3(0.2126, 0.7152, 0.0722));
                float3 shade = float3(ll * 0.55, ll * 0.50, ll * 0.75);
                col = mix(col, shade, clamp(uEyeMakeup * ring, 0.0, 1.0) * 0.45);
            }

            // dreamy glow (screen blend of the blurred image)
            if (uGlow > 0.001) {
                float3 g = clamp(blurred * 1.15, float3(0.0), float3(1.0)) * (uGlow * 0.55);
                col = float3(1.0) - (float3(1.0) - clamp(col, float3(0.0), float3(1.0))) * (float3(1.0) - g);
            }

            // lifted blacks (film fade)
            col = col * (1.0 - uFade * 0.22) + float3(uFade * 0.10);

            // vignette
            float2 uv = fragCoord / uResolution - float2(0.5);
            float vig = 1.0 - dot(uv, uv) * 1.6 * uVignette;
            col = col * clamp(vig, 0.0, 1.0);

            // film grain
            if (uGrain > 0.001) {
                float n = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
                col = col + float3(n) * (uGrain * 0.16);
            }

            float3 outCol = clamp(mix(src.rgb, col, clamp(uIntensity, 0.0, 1.0)), float3(0.0), float3(1.0));
            return half4(half3(outCol), 1.0);
        }
    """.trimIndent()

    fun bind(
        shader: RuntimeShader,
        p: FilterParams,
        intensity: Float,
        width: Float,
        height: Float,
        beauty: BeautyState = BeautyState(),
        geometry: FaceGeometry? = null,
    ) {
        val gain = FILTER_GAIN
        shader.setFloatUniform("uResolution", width, height)
        shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1f))
        shader.setFloatUniform("uExposure", 1f + (p.exposure - 1f) * gain)
        shader.setFloatUniform("uContrast", 1f + (p.contrast - 1f) * gain)
        shader.setFloatUniform("uSaturation", 1f + (p.saturation - 1f) * gain)
        shader.setFloatUniform("uTemperature", p.temperature * gain)
        shader.setFloatUniform("uTint", p.tint * gain)
        shader.setFloatUniform("uFade", p.fade * gain)
        shader.setFloatUniform("uVignette", p.vignette * gain)
        shader.setFloatUniform("uGrain", p.grain * gain)
        shader.setFloatUniform("uSoft", p.soft * gain)
        shader.setFloatUniform("uGlow", p.glow * gain)
        shader.setFloatUniform("uMono", p.mono * gain)
        shader.setFloatUniform("uSepia", p.sepia * gain)
        shader.setFloatUniform("uShadowTint", p.shadowR * gain, p.shadowG * gain, p.shadowB * gain)
        shader.setFloatUniform("uHighlightTint", p.highlightR * gain, p.highlightG * gain, p.highlightB * gain)
        shader.setFloatUniform("uSplit", p.split * gain)

        val g = geometry
        if (g != null) {
            shader.setFloatUniform("uFaceCenter", g.faceCenter.first * width, g.faceCenter.second * height)
            shader.setFloatUniform("uFaceRadii", g.faceRadii.first * width, g.faceRadii.second * height)
            shader.setFloatUniform("uLipCenter", g.lipCenter.first * width, g.lipCenter.second * height)
            shader.setFloatUniform("uLipRadii", g.lipRadii.first * width, g.lipRadii.second * height)
            shader.setFloatUniform("uEyeL", g.eyeL.first * width, g.eyeL.second * height)
            shader.setFloatUniform("uEyeR", g.eyeR.first * width, g.eyeR.second * height)
            shader.setFloatUniform("uEyeRadius", g.eyeRadius * width)
            shader.setFloatUniform("uCheekL", g.cheekL.first * width, g.cheekL.second * height)
            shader.setFloatUniform("uCheekR", g.cheekR.first * width, g.cheekR.second * height)
        } else {
            shader.setFloatUniform("uFaceCenter", 0f, 0f)
            shader.setFloatUniform("uFaceRadii", 0f, 0f)
            shader.setFloatUniform("uLipCenter", 0f, 0f)
            shader.setFloatUniform("uLipRadii", 0f, 0f)
            shader.setFloatUniform("uEyeL", 0f, 0f)
            shader.setFloatUniform("uEyeR", 0f, 0f)
            shader.setFloatUniform("uEyeRadius", 0f)
            shader.setFloatUniform("uCheekL", 0f, 0f)
            shader.setFloatUniform("uCheekR", 0f, 0f)
        }

        shader.setFloatUniform("uFaceShrink", beauty.faceShrink)
        shader.setFloatUniform("uEyeBig", beauty.eyeBig)
        val lc = beauty.lipColor
        shader.setFloatUniform(
            "uLipColor",
            ((lc shr 16 and 0xFF) / 255f),
            ((lc shr 8 and 0xFF) / 255f),
            ((lc and 0xFF) / 255f),
        )
        shader.setFloatUniform("uLipStrength", beauty.lipStrength)
        shader.setFloatUniform("uBlush", beauty.blush)
        shader.setFloatUniform("uEyeMakeup", beauty.eyeMakeup)
    }

    fun newShader(params: FilterParams, intensity: Float, width: Float, height: Float): RuntimeShader {
        val shader = RuntimeShader(AGSL)
        bind(shader, params, intensity, width, height)
        return shader
    }

    /**
     * Renders [source] through the same AGSL filter into a new software ARGB_8888 bitmap.
     * Uses an offscreen RenderNode + HardwareRenderer (no software shader support needed).
     * Call from a background thread.
     */
    fun renderFilteredBitmap(
        source: Bitmap,
        params: FilterParams,
        intensity: Float,
        beauty: BeautyState = BeautyState(),
        geometry: FaceGeometry? = null,
    ): Bitmap {
        val width = source.width
        val height = source.height
        val shader = newShader(params, intensity, width.toFloat(), height.toFloat())
        bind(shader, params, intensity, width.toFloat(), height.toFloat(), beauty, geometry)
        val effect = RenderEffect.createRuntimeShaderEffect(shader, SOURCE_UNIFORM)

        val node = RenderNode("mochicam-filter")
        node.setPosition(0, 0, width, height)
        val canvas = node.beginRecording(width, height)
        try {
            canvas.drawBitmap(source, 0f, 0f, null)
        } finally {
            node.endRecording()
        }
        node.setRenderEffect(effect)

        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1, usage)
        try {
            val renderer = HardwareRenderer()
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()

            val image = reader.acquireNextImage()
                ?: throw IllegalStateException("필터 결과 이미지를 받지 못했어요")
            try {
                val buffer = image.hardwareBuffer
                    ?: throw IllegalStateException("이미지 버퍼가 없어요")
                try {
                    val hardwareBitmap = Bitmap.wrapHardwareBuffer(
                        buffer,
                        ColorSpace.get(ColorSpace.Named.SRGB),
                    ) ?: throw IllegalStateException("하드웨어 비트맵을 만들지 못했어요")
                    return hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false)
                        ?: throw IllegalStateException("비트맵 변환에 실패했어요")
                } finally {
                    buffer.close()
                }
            } finally {
                image.close()
            }
        } finally {
            reader.close()
        }
    }
}
