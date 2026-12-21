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

/**
 * One AGSL shader powers both the live preview (RenderEffect on the PreviewView)
 * and the full-resolution saved photo (RenderEffect on an offscreen RenderNode).
 */
object FilterShader {
    // "input" is a reserved keyword in AGSL, so the source shader uniform is "uSource".
    const val SOURCE_UNIFORM = "uSource"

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

        half4 main(float2 fragCoord) {
            float2 zero = float2(0.0);
            float2 maxC = uResolution - float2(1.0);
            float2 c = clamp(fragCoord, zero, maxC);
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
                if (uSoft > 0.001) {
                    col = mix(col, blurred, clamp(uSoft, 0.0, 1.0));
                }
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

            // lifted blacks (film fade)
            col = col * (1.0 - uFade * 0.22) + float3(uFade * 0.10);

            // dreamy glow (screen blend of the blurred image)
            if (uGlow > 0.001) {
                float3 g = clamp(blurred * 1.15, float3(0.0), float3(1.0)) * (uGlow * 0.55);
                col = float3(1.0) - (float3(1.0) - clamp(col, float3(0.0), float3(1.0))) * (float3(1.0) - g);
            }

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

    fun bind(shader: RuntimeShader, p: FilterParams, intensity: Float, width: Float, height: Float) {
        shader.setFloatUniform("uResolution", width, height)
        shader.setFloatUniform("uIntensity", intensity)
        shader.setFloatUniform("uExposure", p.exposure)
        shader.setFloatUniform("uContrast", p.contrast)
        shader.setFloatUniform("uSaturation", p.saturation)
        shader.setFloatUniform("uTemperature", p.temperature)
        shader.setFloatUniform("uTint", p.tint)
        shader.setFloatUniform("uFade", p.fade)
        shader.setFloatUniform("uVignette", p.vignette)
        shader.setFloatUniform("uGrain", p.grain)
        shader.setFloatUniform("uSoft", p.soft)
        shader.setFloatUniform("uGlow", p.glow)
        shader.setFloatUniform("uMono", p.mono)
        shader.setFloatUniform("uSepia", p.sepia)
        shader.setFloatUniform("uShadowTint", p.shadowR, p.shadowG, p.shadowB)
        shader.setFloatUniform("uHighlightTint", p.highlightR, p.highlightG, p.highlightB)
        shader.setFloatUniform("uSplit", p.split)
    }

    fun newShader(preset: FilterPreset, intensity: Float, width: Float, height: Float): RuntimeShader {
        val shader = RuntimeShader(AGSL)
        bind(shader, preset.params, intensity, width, height)
        return shader
    }

    /**
     * Renders [source] through the same AGSL filter into a new software ARGB_8888 bitmap.
     * Uses an offscreen RenderNode + HardwareRenderer (no software shader support needed).
     * Call from a background thread.
     */
    fun renderFilteredBitmap(source: Bitmap, preset: FilterPreset, intensity: Float): Bitmap {
        val width = source.width
        val height = source.height
        val shader = newShader(preset, intensity, width.toFloat(), height.toFloat())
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
