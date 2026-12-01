// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class SettingsHeaderAction(val titleKey: String) {
    NONE("Nichts"),
    DAY_NIGHT("Tag/Nacht Button"),
    PLANNER("Planermodus"),
    QUIET("Ruhemodus"),
    POWER_SAVING("Stromsparmodus"),
}
