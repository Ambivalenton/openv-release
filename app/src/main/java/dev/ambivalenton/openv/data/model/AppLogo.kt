// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.localization.tr
import kotlinx.serialization.Serializable

/** Entries also identify launcher components and values stored in backups and personal themes. */
@Serializable
enum class AppLogo(
    private val titleKey: String = "",
    private val descriptionKey: String = "",
    private val previewId: Int = 0,
    private val launcherId: Int = 0,
) {
    ORIGINAL("Original", "Das vertraute Öpen-V-Zeichen", R.drawable.logo_original_preview, R.mipmap.ic_launcher),
    MODERN("Metro modern", "Klare ÖV-Konturen auf kräftigem Petrol", R.drawable.logo_modern_preview, R.mipmap.logo_modern),
    MINIMAL("Minimal", "Schwarzweiß und ein klares Zeichen", R.drawable.logo_minimal_preview, R.mipmap.logo_minimal),
    GLASS("Glaslicht", "Lichtkanten und überlagerte Glasflächen", R.drawable.logo_glass_preview, R.mipmap.logo_glass),
    BRAND_PIXEL("Rasterzeichen", "Das originale Zeichen in klaren Pixeln.", R.drawable.logo_brand_pixel_preview, R.mipmap.logo_brand_pixel),
    BRAND_NET("Netzzeichen", "Das Öpen-V-Zeichen als feiner Netzplan.", R.drawable.logo_brand_net_preview, R.mipmap.logo_brand_net),
    BRAND_SKETCH("Stiftspur", "Die vertraute Form, von Hand nachgezogen.", R.drawable.logo_brand_sketch_preview, R.mipmap.logo_brand_sketch),
    BRAND_MATRIX("Leuchtpunkte", "Das Original auf einer dunklen Punktmatrix.", R.drawable.logo_brand_matrix_preview, R.mipmap.logo_brand_matrix),
    BRAND_DOTS("Punkt & Akzent", "Schwarze Punkte mit wenigen roten Akzenten.", R.drawable.logo_brand_dots_preview, R.mipmap.logo_brand_dots),
    BRAND_SPECTRUM("Vierklang", "Das vertraute Zeichen in vier klaren Farben.", R.drawable.logo_brand_spectrum_preview, R.mipmap.logo_brand_spectrum),
    OV_SIGNAL("Signal", "Gelbes ÖV mit feinen Linien wie auf einem Leitschild.", R.drawable.logo_ov_signal_preview, R.mipmap.logo_ov_signal),
    OV_ENAMEL("Emaille", "Rot glasierte ÖV-Konturen auf warmem Creme.", R.drawable.logo_ov_enamel_preview, R.mipmap.logo_ov_enamel),
    OV_FOLD("Faltwerk", "Gefaltete Flächen in Mint und Flieder.", R.drawable.logo_ov_fold_preview, R.mipmap.logo_ov_fold),
    OV_NEON("Neon", "Rosa Lichtkonturen auf tiefem Violett.", R.drawable.logo_ov_neon_preview, R.mipmap.logo_ov_neon),
    OV_INK("Siebdruck", "Bordeauxrote Druckfarbe mit leicht versetzter zweiter Schicht.", R.drawable.logo_ov_ink_preview, R.mipmap.logo_ov_ink),
    OV_MOSAIC("Mosaik", "Farbige Segmente setzen sich zum ÖV zusammen.", R.drawable.logo_ov_mosaic_preview, R.mipmap.logo_ov_mosaic),
    OV_CHROME("Chrom", "Kühle Metallreflexe auf Schieferblau.", R.drawable.logo_ov_chrome_preview, R.mipmap.logo_ov_chrome),
    OV_TOPO("Höhenlinien", "Hellgrünes ÖV vor den Höhenlinien einer Karte.", R.drawable.logo_ov_topo_preview, R.mipmap.logo_ov_topo),
    OV_AURORA("Polarlicht", "Ein Verlauf von Flieder bis Türkis.", R.drawable.logo_ov_aurora_preview, R.mipmap.logo_ov_aurora),
    OV_STENCIL("Schablone", "ÖV mit kurzen Schablonenschnitten auf Salbeigrün.", R.drawable.logo_ov_stencil_preview, R.mipmap.logo_ov_stencil),
    OV_DIAGONAL("Diagonale", "Scharfer Farbwechsel in Limette und Violett.", R.drawable.logo_ov_diagonal_preview, R.mipmap.logo_ov_diagonal),
    OV_BLUEPRINT("Bauplan", "Eisblaues ÖV auf einem Raster wie im technischen Bauplan.", R.drawable.logo_ov_blueprint_preview, R.mipmap.logo_ov_blueprint),
    OV_COBALT("Kobalt", "Kobaltblaue Glasur mit feinen Wellen auf Porzellanweiß.", R.drawable.logo_ov_cobalt_preview, R.mipmap.logo_ov_cobalt),
    OV_IMPULSE("Impuls", "Warme Orangetöne mit schrägen Bewegungslinien.", R.drawable.logo_ov_impulse_preview, R.mipmap.logo_ov_impulse),
    OV_PRISM("Prisma", "Eine helle Kontur mit Lichtkanten in Türkis und Flieder.", R.drawable.logo_ov_prism_preview, R.mipmap.logo_ov_prism),
    OV_RELIEF("Relief", "Erhabenes Rosé mit einer tiefvioletten Schattenkante.", R.drawable.logo_ov_relief_preview, R.mipmap.logo_ov_relief),
    OV_RIBBON("Seidenband", "Ein geschwungener Lichtreflex über dunkelgrünem ÖV.", R.drawable.logo_ov_ribbon_preview, R.mipmap.logo_ov_ribbon),
    OV_HALFTONE("Halbton", "Violette Druckfarbe mit einem feinen Punktraster.", R.drawable.logo_ov_halftone_preview, R.mipmap.logo_ov_halftone),
    OV_CARBON("Carbon", "Matte Metalltöne auf dunklem Gewebe mit limettengrünen Pins.", R.drawable.logo_ov_carbon_preview, R.mipmap.logo_ov_carbon),
    OV_SOLAR("Solar", "Dunkles Violett vor warmen Bögen in Apricot und Rosa.", R.drawable.logo_ov_solar_preview, R.mipmap.logo_ov_solar),

    // Keep the serial names and launcher aliases for upgrades and old backups.
    PIXEL, RETRO, DECO, MAP, ORIGAMI, SUNRISE, ORBIT, PLAY, NIGHT,
    BARS, BAR_V, NETWORK, NET_NIGHT, TIMELINE, CLOCK, TICKET, RAILS, PIN, GRADIENT;

    val title get() = tr(currentReplacement().titleKey)
    val description get() = tr(currentReplacement().descriptionKey)
    val preview get() = currentReplacement().previewId
    val launcher get() = currentReplacement().launcherId
    val alias get() = "dev.ambivalenton.openv.launcher.Logo" + name
}

val availableAppLogos = AppLogo.entries.filter { it == it.currentReplacement() }

fun AppLogo.currentReplacement(): AppLogo = when (this) {
    AppLogo.PIXEL -> AppLogo.BRAND_PIXEL
    AppLogo.MAP, AppLogo.NETWORK, AppLogo.TIMELINE -> AppLogo.BRAND_NET
    AppLogo.PLAY -> AppLogo.BRAND_SPECTRUM
    AppLogo.PIN -> AppLogo.ORIGINAL
    AppLogo.DECO, AppLogo.CLOCK -> AppLogo.OV_SIGNAL
    AppLogo.RETRO, AppLogo.SUNRISE -> AppLogo.OV_ENAMEL
    AppLogo.ORIGAMI -> AppLogo.OV_FOLD
    AppLogo.NIGHT, AppLogo.NET_NIGHT -> AppLogo.OV_NEON
    AppLogo.BARS, AppLogo.BAR_V -> AppLogo.OV_MOSAIC
    AppLogo.RAILS -> AppLogo.OV_CHROME
    AppLogo.ORBIT, AppLogo.GRADIENT -> AppLogo.OV_AURORA
    AppLogo.TICKET -> AppLogo.OV_STENCIL
    else -> this
}
