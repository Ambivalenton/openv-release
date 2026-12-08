// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import dev.ambivalenton.openv.localization.tr

@Serializable enum class FootprintStyle(val titleKey:String) {
    CAT("Katzenpfoten"),DOG("Hundepfoten"),DUCK("Ente"),SHOE("Schuhabdruck"),BAREFOOT("Barfuß"),
    HORSE("Pferdehuf"),BIRD("Vogelspur"),RABBIT("Kaninchenpfote"),FOX("Fuchspfote"),BEAR("Bärenpfote"),
    LIZARD("Echsenfuß"),TURTLE("Schildkrötenfuß"),ELEPHANT("Elefantenfuß"),DINOSAUR("Dinosaurierspur"),ROBOT("Roboterfuß"),
    DEER("Hirschhuf"),GOAT("Ziegenhuf"),WOLF("Wolfspfote"),OTTER("Otterpfote"),RACCOON("Waschbärpfote"),
    HEDGEHOG("Igelpfote"),FROG("Froschfuß"),BADGER("Dachspfote"),HIKING_BOOT("Wanderschuh"),HIGH_HEEL("Absatzschuh"),
    SNEAKER("Sneakerprofil"),CRUTCHES("Mit Krücken"),PENGUIN("Pinguin"),OSTRICH("Strauß"),CHICKEN("Hühnerspur"),
    SQUIRREL("Eichhörnchen"),MOUSE("Mäusepfote"),LION("Löwenpfote"),BOAR("Wildschweinhuf"),CROCODILE("Krokodil"),
    PIXEL_HERO("Pixel-Abenteurer"),SPACE_BOOT("Weltraumstiefel"),YETI("Yeti"),BIKE_SCOOTER("Fahrrad / E-Scooter"),WHEELCHAIR("Rollstuhl");
    val title get()=tr(titleKey)
    val continuous get()=this==BIKE_SCOOTER || this==WHEELCHAIR
    val group get()=when(this) {
        SHOE,BAREFOOT,HIKING_BOOT,HIGH_HEEL,SNEAKER,CRUTCHES->FootprintGroup.HUMAN
        DUCK,BIRD,DINOSAUR,PENGUIN,OSTRICH,CHICKEN->FootprintGroup.BIPED
        ROBOT,PIXEL_HERO,SPACE_BOOT,YETI,BIKE_SCOOTER,WHEELCHAIR->FootprintGroup.OTHER
        else->FootprintGroup.QUADRUPED
    }
}
enum class FootprintGroup(val titleKey:String) {HUMAN("Menschen"),BIPED("Zweibeiner"),QUADRUPED("Vierbeiner"),OTHER("Weitere Spuren")}
@Serializable enum class FootprintPathMode { RANDOM, STRAIGHT }
/**
 * Build 147: [still] is the slider's last stop after 200 %: one straight trail of prints, as if someone had walked the
 * way once and the prints had stayed – nothing moves. It is the setting of a new installation ([FIRST_START_FOOTPRINTS]);
 * settings saved before keep their pace, since the field is missing there and reads as false.
 */
/**
 * Build 174: [shown] – the prints are an option, off by default. Build 175: they belong to the timeline only; the bar
 * chart shows walks as liquid time frames whatever is set here. Without prints the timeline draws a dotted walk.
 * [glyphScale] is the size of the prints (stored under its former name "barScale", so saved settings keep it).
 */
@Serializable data class FootprintPreferences(val speed:Float=1f,val path:FootprintPathMode=FootprintPathMode.RANDOM,
    val style:FootprintStyle=FootprintStyle.SHOE,@SerialName("barScale") val glyphScale:Float=1f,val still:Boolean=false,val shown:Boolean=false) {
    fun normalized()=copy(speed=if(speed.isFinite()) speed.coerceIn(0f,2f) else 1f,
        glyphScale=if(glyphScale.isFinite())glyphScale.coerceIn(.7f,2f)else 1f)
    val enabled get()=still || speed>0f
    /** Position on the pace slider: 0 = dotted line, 0.25 … 2 = pace, [FOOTPRINT_STILL_STOP] = still trail. */
    val sliderValue get()=if(still) FOOTPRINT_STILL_STOP else normalized().speed
    fun atSlider(value:Float)=if(value>=FOOTPRINT_STILL_STOP-.01f) copy(still=true)
        else copy(still=false,speed=(Math.round(value.coerceIn(0f,2f)*4f)/4f))
}
const val FOOTPRINT_STILL_STOP=2.25f
/** A new installation: the prints lie still, in a straight line. */
val FIRST_START_FOOTPRINTS=FootprintPreferences(still=true)

/** Size slider: the unchanged 100% size is the centre, despite deliberately asymmetric endpoints. */
fun footprintScaleAt(control:Float):Float {
    val p=if(control.isFinite())control.coerceIn(0f,1f)else .5f
    return if(p<=.5f).7f+.6f*p else 1f+2f*(p-.5f)
}
fun footprintScaleControl(scale:Float):Float {
    val s=if(scale.isFinite())scale.coerceIn(.7f,2f)else 1f
    return if(s<=1f)(s-.7f)/.6f else .5f+(s-1f)/2f
}
