// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.NetworkCountdown
import dev.ambivalenton.openv.ui.network.NetworkPlan
import dev.ambivalenton.openv.ui.network.NetworkPlanActions
import dev.ambivalenton.openv.ui.network.polylineMiddle
import dev.ambivalenton.openv.ui.onboarding.OnboardingWizard
import dev.ambivalenton.openv.ui.onboarding.SetupPermissions
import dev.ambivalenton.openv.ui.onboarding.onboardingDesigns
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import dev.ambivalenton.openv.ui.tutorial.LocalTutorialState
import dev.ambivalenton.openv.ui.tutorial.TutorialPaths
import dev.ambivalenton.openv.ui.tutorial.TutorialState
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Build 157: one design per collection in the setup, the plan's introduction and its anchors. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=Application::class,qualifiers="de-rDE-w411dp-h891dp-420dpi")
class Build157Test {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()

    @Test fun theSetupOffersOneDesignOfEveryCollection() {
        val designs=onboardingDesigns
        assertNull("Standard comes first",designs.first())
        assertEquals("no design twice",designs.size,designs.distinct().size)
        val offered=designs.filterNotNull().map(::appThemeGroup).toSet()
        groupedAppThemes().forEach {(group,_)->assertTrue("${group.name} is offered",group in offered)}
        // The six moods of build 102 stay at the top, the plain light/dark pair stays with "Standard".
        assertEquals(listOf(AppTheme.SEA_GLASS,AppTheme.FOREST,AppTheme.SUNSET_POSTCARD,AppTheme.BLUE_HOUR,AppTheme.SYNTHWAVE),
            designs.subList(1,6))
        assertFalse(AppTheme.CLASSIC_DARK in designs)
        assertTrue("glass collections show a glass design",AppTheme.FACET_SAPPHIRE in designs && AppTheme.SATIN_NIGHT in designs)
        assertTrue("no retired design",designs.filterNotNull().none {it.retired})
    }

    @Test fun theDesignGridScrollsToTheLastCollectionAndChoosesIt() {
        var store by mutableStateOf(StoredState(onboardingDraft=OnboardingDraft(stage=OnboardingStage.DESIGN,settings=AppSettings(quietMode=false))))
        compose.setContent {OnboardingWizard(store,SetupPermissions(),{change->store=store.copy(onboardingDraft=change(store.onboardingDraft!!));true},{true},{emptyList()})}
        val last=onboardingDesigns.last()!!
        compose.onNodeWithText("Dein Design").assertExists()
        compose.onNodeWithTag("onboarding-designs").performScrollToNode(hasTestTag("onboarding-design-${last.name}"))
        compose.onNodeWithTag("onboarding-design-${last.name}").performClick()
        compose.runOnIdle {assertEquals(last,store.onboardingDraft!!.settings.appTheme)}
        // The title stays in place while the designs scroll below it.
        compose.onNodeWithText("Dein Design").assertIsDisplayed()
    }

    @Test fun theSearchPageIntroducesThePlanAfterTheSearchField() {
        assertEquals(listOf(TutorialPaths.search,TutorialPaths.networkPlan,TutorialPaths.networkLine),TutorialPaths.searchPage)
        assertEquals(listOf("network-node","network-edit"),TutorialPaths.networkPlan.steps.map {it.target})
        assertEquals(listOf("network-line"),TutorialPaths.networkLine.steps.map {it.target})
        assertTrue(TutorialPaths.all.containsAll(TutorialPaths.searchPage))
        val state=TutorialState().apply {configure(setOf(TutorialPaths.search.id),true) {true}}
        assertEquals(TutorialPaths.networkPlan,TutorialPaths.searchPage.first {it.id !in state.completed})
    }

    @Test fun theMiddleOfALineLiesHalfwayAlongIt() {
        assertEquals(Offset(50f,0f),polylineMiddle(listOf(Offset(0f,0f),Offset(100f,0f))))
        // Along a bend: 40 + 60, half of 100 lies 10 into the second leg.
        assertEquals(Offset(40f,10f),polylineMiddle(listOf(Offset(0f,0f),Offset(40f,0f),Offset(40f,60f))))
    }

    private val now=java.time.ZonedDateTime.of(2027,1,15,9,0,0,0,ZoneId.of("Europe/Berlin"))
    private val home=Favorite("z","Zuhause",Location("Herne","z",51.54,7.22,"T"),icon=FavoriteIcon.HOME,accentSeed=0xFF245EA8)
    private val work=Favorite("a","Arbeit",Location("Dortmund","a",51.51,7.46,"T"),icon=FavoriteIcon.WORK,accentSeed=0xFF404B92)
    private val plan=StoredState(favorites=listOf(home,work),settings=AppSettings(quietMode=true),
        network=TransitNetwork(listOf(NetworkNode("z",GridPoint(2,5)),NetworkNode("a",GridPoint(8,5))),
            listOf(NetworkEdge("line","z","a")),columns=12,rows=12))

    @Test fun thePlanMarksAFavouriteAndTheMiddleOfALineForItsIntroductionOnlyOutsideEditing() {
        val tutorial=TutorialState().apply {configure(setOf(TutorialPaths.search.id),true) {true}}
        var editing by mutableStateOf(false)
        val side=360.dp
        compose.setContent {CompositionLocalProvider(LocalTutorialState provides tutorial) {OpenVTheme(plan.settings) {Surface {
            NetworkPlan(plan,now,editing,null,NetworkCountdown(),null,NetworkPlanActions(),Modifier.width(side))
        }}}}
        compose.waitForIdle()
        val plot=compose.onNodeWithTag("network-plan").fetchSemanticsNode().boundsInWindow
        val pitch=with(compose.density) {side.toPx()}/12f
        fun center(p:GridPoint)=Offset(plot.left+(p.x+.5f)*pitch,plot.top+(p.y+.5f)*pitch)
        compose.runOnIdle {
            val node=tutorial.targets["network-node"];val line=tutorial.targets["network-line"]
            assertNotNull("a favourite is marked",node);assertNotNull("a line is marked",line)
            assertTrue("on one of the favourites",listOf(GridPoint(2,5),GridPoint(8,5)).any {(node!!.center-center(it)).getDistance()<pitch*.5f})
            assertTrue("in the middle of the line, clear of both stations",(line!!.center-center(GridPoint(5,5))).getDistance()<pitch*.5f)
        }
        editing=true
        compose.waitForIdle()
        compose.runOnIdle {
            assertNull("editing taps do other things",tutorial.targets["network-node"])
            assertNull(tutorial.targets["network-line"])
        }
    }
}
