package com.ineedmypills.zenith.domain.model

/**
 * Rendering modes for player ambient lighting inside natural letterbox and pillarbox bars.
 */
public enum class AmbientLightMode(public val rawId: String,) {
    STANDARD("STANDARD"),
    YOUTUBE("YOUTUBE"),
    BOUNDLESS("BOUNDLESS"),
    ;

    public companion object {
        public fun fromRawId(raw: String?): AmbientLightMode =
            when (raw?.trim()?.uppercase()) {
                "YOUTUBE" -> YOUTUBE
                "BOUNDLESS" -> BOUNDLESS
                else -> STANDARD
            }
    }
}

/**
 * Projection geometry for [AmbientLightMode.BOUNDLESS] slit-scan edge extension.
 */
public enum class BoundlessProjectionMode(public val rawId: String,) {
    PERSPECTIVE_3D("3D"),
    CARDINAL_2D("2D"),
    ;

    public companion object {
        public fun fromRawId(raw: String?): BoundlessProjectionMode = if (raw?.trim()?.uppercase() ==
            "2D"
        ) {
                CARDINAL_2D
            } else {
                PERSPECTIVE_3D
            }
    }
}

/**
 * Immutable runtime configuration for [AmbientLightMode.BOUNDLESS].
 */
public data class BoundlessAmbientConfig(
    val projectionMode: BoundlessProjectionMode = BoundlessProjectionMode.PERSPECTIVE_3D,
    val speedPxPerFrame: Float = 4.0f,
    val blurDp: Float = 1.5f,
    val edgeOffsetFraction: Float = 0.015f,
    val vignetteStrength: Float = 0.35f,
)
