// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class SettingsHeaderAction(val titleKey: String) {
    NONE("Nichts"),
    DAY_NIGHT("Tag/Nacht Button"),
    PLANNER("Planermodus"),
    QUIET("Ruhemodus"),
    POWER_SAVING("Stromsparmodus");

    internal fun isEnabledIn(settings: AppSettings): Boolean = when (this) {
        PLANNER -> settings.plannerMode
        QUIET -> settings.quietMode
        POWER_SAVING -> settings.powerSaving
        NONE, DAY_NIGHT -> false
    }

    internal fun setEnabledIn(settings: AppSettings, enabled: Boolean): AppSettings = when (this) {
        PLANNER -> settings.copy(plannerMode = enabled)
        QUIET -> settings.withQuietMode(enabled)
        POWER_SAVING -> settings.copy(powerSaving = enabled)
        NONE, DAY_NIGHT -> settings
    }
}
