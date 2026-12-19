package com.andyl.iris.domain.usecase.contract

import com.andyl.iris.domain.model.PredefinedPack

enum class InstallMode {
    /** Keep the target pack's existing rules and merge/update the new ones. */
    MERGE,

    /** Delete the target pack's current rules and use only the new pack. */
    REPLACE
}

interface InstallPredefinedPackUseCase {
    suspend operator fun invoke(
        pack: PredefinedPack,
        targetPackId: String? = null,
        overrideUrls: List<String?>? = null,
        mode: InstallMode = InstallMode.MERGE
    ): Result<Unit>
}
