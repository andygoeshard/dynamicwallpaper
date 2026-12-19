package com.andyl.iris.domain.usecase.contract

interface ApplyDynamicWallpaperUseCase {
    /**
     * [respectManualVideo] is used by the scheduled worker: if the user has
     * manually picked a standalone video/GIF (not tied to any wallpaper rule),
     * scheduled weather/time updates must not replace it.
     *
     * [fixedTimeOverride] is the scheduled "HH:mm" of a fixed-time alarm. It is
     * used even if the worker starts a bit late, so the rule is not missed.
     */
    suspend operator fun invoke(
        packId: String? = null,
        respectManualVideo: Boolean = false,
        fixedTimeOverride: String? = null
    )
}
