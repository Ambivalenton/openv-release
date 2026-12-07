// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model
import kotlinx.serialization.Serializable
import dev.ambivalenton.openv.localization.tr
import java.text.Normalizer
import java.util.Locale

const val MAX_PERSONAL_THEMES=30
@Serializable data class PersonalDesign(
    val appearance:AppearanceProfile,
    val fontId:String?=null,
    val overview:OverviewSettings=OverviewSettings(),
    val board:BoardSettings=BoardSettings(),
    val timelineShowWalking:Boolean=true,
    val logo:AppLogo=AppLogo.ORIGINAL,
    /** Null in older themes = keep the current network plan design. */
    val networkPlan:NetworkPlanDesign?=null,
    /** 2.10 (build 93): the day and the night design are saved together; null in older themes = keep. */
    val dayNight:DayNightSettings?=null,
)
@Serializable data class PersonalTheme(val id:String=newId(),val name:String,val createdAt:Long,
    val design:PersonalDesign)

fun personalThemeName(value:String)=Normalizer.normalize(value.trim(),Normalizer.Form.NFC)
fun personalThemeNameKey(value:String)=personalThemeName(value).lowercase(Locale.ROOT)
fun validPersonalThemeName(value:String)=value.length in 1..48&&value.none{it.isISOControl()}&&value==personalThemeName(value)
/**
 * Build 169 · the board's look only: design and own colours. Which stops it lists, their order, the transport modes and
 * the rotation are functions of the board and stay as they are when a theme is applied.
 */
fun BoardSettings.lookOnly()=BoardSettings(design=design,customColors=customColors)

fun AppSettings.personalDesign(logo:AppLogo)=PersonalDesign(appearanceProfile(),fontId,
    overview.copy(bufferMinutes=0f,routingPreferences=OverviewRoutingPreferences()),
    board.lookOnly(),timelineShowWalking,logo.currentReplacement(),networkPlanDesign,
    // Build 153: a theme keeps the day and the night background, each on its own.
    dayNight.copy(lastAutoNight=null,dayWallpaper=wallpaperFor(false),nightWallpaper=wallpaperFor(true)))

/**
 * 2.10: whether [design] is the design shown now (older themes without day/night or backgrounds compare without them).
 * Build 169: the board compares by its look only, also for themes saved with the whole board before.
 */
fun PersonalDesign.matches(current:PersonalDesign):Boolean=
    copy(board=board.lookOnly()).matchesLook(current.copy(board=current.board.lookOnly()))

private fun PersonalDesign.matchesLook(current:PersonalDesign)=when {
    dayNight==null -> current.copy(dayNight=null)==this
    dayNight.dayWallpaper==null && dayNight.nightWallpaper==null ->
        current.copy(dayNight=current.dayNight?.copy(dayWallpaper=null,nightWallpaper=null))==this
    else -> current==this
}

/** Build 153: the pictures a saved theme still shows (they are kept on the device while the theme exists). */
fun PersonalDesign.wallpaperPictureNames():Set<String> =
    listOfNotNull(dayNight?.dayWallpaper,dayNight?.nightWallpaper).flatMap {it.gallery+listOfNotNull(it.image)}.filter(::isWallpaperName).toSet()

/** Design only: a personal theme never replaces a route, location, favourite or navigation policy. */
fun AppSettings.withPersonalDesign(d:PersonalDesign):AppSettings {
    val p=d.appearance
    val next=copy(appTheme=p.appTheme,themeMode=p.themeMode,appThemeColors=p.appThemeColors,accentSeed=p.accentSeed,
        readability=p.readability,widget=p.widget,footprints=p.footprints,fontId=d.fontId,
        timelineTheme=p.timelineTheme,timelineLabelControl=p.timelineLabelControl,timelineSeed=p.timelineSeed,
        timelinePalettes=p.timelinePalettes,timelineLineColors=p.timelineLineColors,timelineShowWalking=d.timelineShowWalking,
        overview=d.overview.copy(bufferMinutes=overview.bufferMinutes,routingPreferences=overview.routingPreferences),
        board=board.copy(design=d.board.design,customColors=d.board.customColors),networkPlanDesign=d.networkPlan ?: networkPlanDesign,
        // Build 153: the theme's own day and night backgrounds; themes saved before keep the current ones.
        dayNight=d.dayNight?.copy(lastAutoNight=dayNight.lastAutoNight,
            dayWallpaper=d.dayNight.dayWallpaper ?: dayNight.dayWallpaper,
            nightWallpaper=d.dayNight.nightWallpaper ?: dayNight.nightWallpaper) ?: dayNight)
    // Quiet mode owns a separate restrained appearance. Preserve the chosen normal profile.
    return if(!quietMode)next else next.copy(quietMode=false).withQuietMode(true)
}

fun StoredState.withPersonalTheme(name:String,logo:AppLogo,now:Long):Pair<StoredState,PersonalTheme>{
    val label=personalThemeName(name)
    require(validPersonalThemeName(label)){tr("Bitte einen Namen mit höchstens 48 Zeichen eingeben.")}
    require(personalThemes.size<MAX_PERSONAL_THEMES){tr("Bis zu 30 persönliche Themes sind möglich.")}
    require(personalThemes.none{personalThemeNameKey(it.name)==personalThemeNameKey(label)}){tr("Dieser Theme-Name ist bereits vergeben.")}
    val theme=PersonalTheme(name=label,createdAt=now,design=settings.personalDesign(logo))
    return copy(personalThemes=personalThemes+theme,personalThemesIntroduced=true) to theme
}
