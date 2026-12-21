package com.mochicam.app.filters

data class FilterParams(
    val exposure: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val soft: Float = 0f,
    val glow: Float = 0f,
    val mono: Float = 0f,
    val sepia: Float = 0f,
    val shadowR: Float = 0f,
    val shadowG: Float = 0f,
    val shadowB: Float = 0f,
    val highlightR: Float = 0f,
    val highlightG: Float = 0f,
    val highlightB: Float = 0f,
    val split: Float = 0f,
)

data class FilterPreset(
    val id: String,
    val name: String,
    val params: FilterParams = FilterParams(),
)

object Filters {
    val presets: List<FilterPreset> = listOf(
        FilterPreset("original", "오리지널"),
        FilterPreset(
            "natural_glow", "내추럴 글로우",
            FilterParams(
                exposure = 1.05f, contrast = 0.97f, saturation = 1.03f,
                temperature = 0.05f, fade = 0.05f, soft = 0.12f, glow = 0.18f,
            ),
        ),
        FilterPreset(
            "film400", "필름 400",
            FilterParams(
                exposure = 1.04f, contrast = 1.08f, saturation = 0.90f,
                temperature = 0.08f, fade = 0.12f, grain = 0.35f, vignette = 0.15f,
            ),
        ),
        FilterPreset(
            "vintage", "빈티지",
            FilterParams(
                exposure = 1.02f, contrast = 0.90f, saturation = 0.75f,
                temperature = 0.18f, fade = 0.28f, grain = 0.25f, vignette = 0.35f,
                shadowR = 0.04f, shadowG = 0.02f, shadowB = -0.02f,
                highlightR = 0.04f, highlightG = 0.02f, highlightB = -0.01f, split = 0.5f,
            ),
        ),
        FilterPreset(
            "mono", "클래식 흑백",
            FilterParams(
                exposure = 1.02f, contrast = 1.12f, mono = 1f,
                grain = 0.18f, vignette = 0.18f,
            ),
        ),
        FilterPreset(
            "noir", "느와르",
            FilterParams(
                exposure = 0.96f, contrast = 1.28f, mono = 1f,
                grain = 0.35f, vignette = 0.45f,
            ),
        ),
        FilterPreset(
            "sepia", "세피아",
            FilterParams(
                contrast = 1.04f, saturation = 0.9f, temperature = 0.12f,
                fade = 0.14f, grain = 0.2f, vignette = 0.25f, sepia = 0.9f,
            ),
        ),
        FilterPreset(
            "warm_sun", "따뜻한 햇살",
            FilterParams(
                exposure = 1.08f, contrast = 1.03f, saturation = 1.05f,
                temperature = 0.35f, glow = 0.15f,
                highlightR = 0.04f, highlightG = 0.02f, highlightB = -0.02f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "golden_hour", "골든아워",
            FilterParams(
                exposure = 1.05f, contrast = 1.06f, saturation = 1.15f,
                temperature = 0.5f, fade = 0.08f, vignette = 0.2f, glow = 0.25f,
                shadowR = -0.02f, shadowG = -0.01f, shadowB = 0.03f,
                highlightR = 0.06f, highlightG = 0.03f, highlightB = -0.03f, split = 0.8f,
            ),
        ),
        FilterPreset(
            "cool_blue", "쿨 블루",
            FilterParams(
                exposure = 1.03f, contrast = 1.05f, saturation = 0.95f,
                temperature = -0.35f,
                shadowR = -0.02f, shadowG = 0.0f, shadowB = 0.05f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "cinematic_teal", "시네마틱 틸",
            FilterParams(
                contrast = 1.14f, saturation = 0.95f, temperature = -0.10f,
                fade = 0.08f, vignette = 0.2f,
                shadowR = -0.05f, shadowG = 0.02f, shadowB = 0.06f,
                highlightR = 0.06f, highlightG = 0.015f, highlightB = -0.04f, split = 0.85f,
            ),
        ),
        FilterPreset(
            "cinematic_orange", "시네마틱 오렌지",
            FilterParams(
                exposure = 1.02f, contrast = 1.12f, saturation = 1.10f,
                temperature = 0.25f, vignette = 0.18f,
                shadowR = -0.02f, shadowG = -0.01f, shadowB = 0.05f,
                highlightR = 0.07f, highlightG = 0.025f, highlightB = -0.04f, split = 0.85f,
            ),
        ),
        FilterPreset(
            "cinema_blue", "시네마 블루",
            FilterParams(
                contrast = 1.12f, saturation = 0.95f, temperature = -0.2f,
                fade = 0.06f, vignette = 0.15f,
                shadowR = -0.04f, shadowG = 0.01f, shadowB = 0.06f,
                highlightR = 0.02f, highlightG = 0.02f, highlightB = 0.0f, split = 0.8f,
            ),
        ),
        FilterPreset(
            "pastel", "파스텔",
            FilterParams(
                exposure = 1.12f, contrast = 0.86f, saturation = 0.90f,
                temperature = 0.08f, fade = 0.28f, glow = 0.2f,
            ),
        ),
        FilterPreset(
            "faded_film", "페이드 필름",
            FilterParams(
                contrast = 0.88f, saturation = 0.82f, temperature = 0.05f,
                fade = 0.4f, grain = 0.15f, vignette = 0.1f,
            ),
        ),
        FilterPreset(
            "jp_film", "일본 필름",
            FilterParams(
                exposure = 1.06f, contrast = 0.94f, saturation = 0.88f,
                temperature = 0.10f, tint = 0.03f, fade = 0.18f, glow = 0.1f,
                shadowR = 0.02f, shadowG = 0.03f, shadowB = 0.01f,
                highlightR = 0.03f, highlightG = 0.02f, highlightB = 0.02f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "summer_fresh", "여름 청량",
            FilterParams(
                exposure = 1.09f, contrast = 1.04f, saturation = 1.18f,
                temperature = -0.15f, glow = 0.1f,
                shadowR = -0.01f, shadowG = 0.02f, shadowB = 0.04f, split = 0.5f,
            ),
        ),
        FilterPreset(
            "winter", "겨울 감성",
            FilterParams(
                exposure = 1.04f, contrast = 0.98f, saturation = 0.85f,
                temperature = -0.3f, fade = 0.14f, glow = 0.08f,
                shadowR = -0.02f, shadowG = 0.01f, shadowB = 0.05f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "cafe_latte", "카페 라떼",
            FilterParams(
                exposure = 1.03f, contrast = 0.98f, saturation = 0.85f,
                temperature = 0.22f, fade = 0.12f, glow = 0.12f,
                highlightR = 0.03f, highlightG = 0.02f, highlightB = 0.0f, split = 0.5f,
            ),
        ),
        FilterPreset(
            "rose", "로즈",
            FilterParams(
                exposure = 1.05f, saturation = 1.05f, temperature = 0.15f,
                tint = 0.12f, glow = 0.15f,
                highlightR = 0.05f, highlightG = 0.01f, highlightB = 0.03f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "lavender", "라벤더",
            FilterParams(
                exposure = 1.04f, contrast = 0.98f, saturation = 0.95f,
                temperature = -0.12f, tint = 0.08f, fade = 0.1f,
                shadowR = 0.02f, shadowG = 0.0f, shadowB = 0.05f,
                highlightR = 0.03f, highlightG = 0.01f, highlightB = 0.05f, split = 0.65f,
            ),
        ),
        FilterPreset(
            "forest", "포레스트",
            FilterParams(
                contrast = 1.06f, saturation = 0.95f, temperature = -0.05f, vignette = 0.2f,
                shadowR = -0.02f, shadowG = 0.04f, shadowB = 0.0f,
                highlightR = 0.02f, highlightG = 0.03f, highlightB = -0.01f, split = 0.65f,
            ),
        ),
        FilterPreset(
            "retro70s", "레트로 70s",
            FilterParams(
                exposure = 1.03f, contrast = 1.08f, saturation = 1.1f,
                temperature = 0.3f, tint = 0.05f, fade = 0.2f,
                grain = 0.3f, vignette = 0.35f,
                highlightR = 0.05f, highlightG = 0.03f, highlightB = 0.0f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "polaroid", "폴라로이드",
            FilterParams(
                exposure = 1.1f, contrast = 0.9f, saturation = 0.9f,
                temperature = 0.12f, fade = 0.3f, glow = 0.25f,
                vignette = 0.15f, grain = 0.12f,
            ),
        ),
        FilterPreset(
            "neon_night", "네온 나이트",
            FilterParams(
                contrast = 1.22f, saturation = 1.25f, temperature = -0.2f,
                vignette = 0.3f, grain = 0.25f,
                shadowR = -0.05f, shadowG = 0.0f, shadowB = 0.08f,
                highlightR = 0.06f, highlightG = 0.0f, highlightB = 0.04f, split = 0.9f,
            ),
        ),
        FilterPreset(
            "dream_glow", "드림 글로우",
            FilterParams(
                exposure = 1.1f, contrast = 0.94f, saturation = 0.96f,
                temperature = 0.08f, fade = 0.1f, soft = 0.45f, glow = 0.55f,
            ),
        ),
        FilterPreset(
            "soft_beauty", "소프트 뷰티",
            FilterParams(
                exposure = 1.06f, contrast = 0.95f, saturation = 0.98f,
                temperature = 0.06f, tint = 0.02f, soft = 0.6f, glow = 0.25f,
            ),
        ),
        FilterPreset(
            "beauty_glow", "뷰티 글로우",
            FilterParams(
                exposure = 1.12f, contrast = 0.96f, saturation = 1.03f,
                temperature = 0.08f, soft = 0.4f, glow = 0.4f,
                highlightR = 0.04f, highlightG = 0.02f, highlightB = 0.02f, split = 0.5f,
            ),
        ),
        FilterPreset(
            "mochi_pink", "모찌 핑크",
            FilterParams(
                exposure = 1.08f, contrast = 0.98f, saturation = 1.06f,
                temperature = 0.12f, tint = 0.10f, fade = 0.08f,
                soft = 0.2f, glow = 0.25f,
                highlightR = 0.06f, highlightG = 0.015f, highlightB = 0.03f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "mochi_milk", "모찌 밀크",
            FilterParams(
                exposure = 1.14f, contrast = 0.9f, saturation = 0.82f,
                temperature = 0.05f, tint = 0.02f, fade = 0.22f,
                soft = 0.15f, glow = 0.2f,
            ),
        ),
        FilterPreset(
            "mochi_peach", "모찌 피치",
            FilterParams(
                exposure = 1.1f, contrast = 0.96f, saturation = 1.02f,
                temperature = 0.2f, tint = 0.08f, fade = 0.1f,
                soft = 0.2f, glow = 0.22f,
                highlightR = 0.06f, highlightG = 0.02f, highlightB = 0.0f, split = 0.55f,
            ),
        ),
        FilterPreset(
            "citrus", "시트러스",
            FilterParams(
                exposure = 1.08f, contrast = 1.04f, saturation = 1.15f,
                temperature = 0.15f, tint = -0.02f, glow = 0.12f,
                highlightR = 0.05f, highlightG = 0.03f, highlightB = -0.03f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "midnight", "미드나잇",
            FilterParams(
                exposure = 0.92f, contrast = 1.12f, saturation = 0.9f,
                temperature = -0.3f, fade = 0.12f, vignette = 0.35f, grain = 0.2f,
                shadowR = -0.03f, shadowG = 0.0f, shadowB = 0.06f, split = 0.6f,
            ),
        ),
        FilterPreset(
            "sunset", "선셋",
            FilterParams(
                exposure = 1.05f, contrast = 1.06f, saturation = 1.12f,
                temperature = 0.35f, tint = 0.06f, vignette = 0.2f,
                soft = 0.15f, glow = 0.25f,
                shadowR = -0.02f, shadowG = 0.0f, shadowB = 0.04f,
                highlightR = 0.07f, highlightG = 0.02f, highlightB = -0.01f, split = 0.75f,
            ),
        ),
        FilterPreset(
            "clean_white", "클린 화이트",
            FilterParams(
                exposure = 1.1f, contrast = 1.02f, saturation = 1.02f,
                temperature = -0.05f, soft = 0.12f, glow = 0.15f,
            ),
        ),
    )
}
