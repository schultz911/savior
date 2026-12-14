package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AppDatabase
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.ExpenseRepository
import com.example.ui.ExpenseViewModel
import com.example.ui.components.MonthSelector
import com.example.ui.components.transactionSectionFlicks
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionSectionFlicksTest {
    @get:Rule val compose = createComposeRule()

    // The same 240 dp drag yields 5,000 dp/s in 48 ms or 4,000 dp/s in 60 ms.
    private fun SemanticsNodeInteraction.flick(up: Boolean, durationMillis: Long = 48) = performTouchInput {
        val delta = Offset(0f, 120.dp.toPx())
        if (up) swipe(center + delta, center - delta, durationMillis)
        else swipe(center - delta, center + delta, durationMillis)
    }

    private fun SemanticsNodeInteraction.position() =
        fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test
    fun ledgerAndAnalyticsJumpToHeadingThenBackToSummary() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val prefs = ExpensePreferences(app)
        val repo = ExpenseRepository(app, db.expenseDao(), prefs, db.merchantRuleDao(), db.instrumentRuleDao())
        val vm = ExpenseViewModel(app, repo, prefs)
        try {
            runBlocking {
                db.expenseDao().insertExpenses(List(60) {
                    ExpenseEntity(amount = 20.0 + it, merchantOrRecipient = "Store $it")
                })
            }
            compose.setContent { MyApplicationTheme { SpendTrackerScreen(vm) } }
            compose.waitUntil(10_000) {
                vm.filteredExpenses.value.size == 60 && vm.monthActuals.value.size == 60 &&
                    compose.onAllNodesWithTag("savio_splash_overlay").fetchSemanticsNodes().isEmpty()
            }
            for (tab in listOf("ledger_tab", "analytics_tab")) {
                if (tab == "analytics_tab") compose.onNodeWithTag("tab_analytics").performClick()
                val list = compose.onNodeWithTag(tab)
                val title = if (tab == "ledger_tab") "Transactions (60)" else "Transactions in "
                val heading = compose.onNodeWithText(title, substring = true)
                list.flick(up = true)
                heading.assertIsDisplayed()
                val atHeading = list.position()
                assertTrue(atHeading > 0f)
                list.flick(up = true)
                assertTrue(list.position() > atHeading)
                list.performScrollToIndex(50)
                val deepInRows = list.position()
                list.flick(up = false, durationMillis = 60)
                val afterSwipe = list.position()
                assertTrue("$tab should coast within the rows", afterSwipe > atHeading && afterSwipe < deepInRows)
                list.flick(up = false)
                heading.assertIsDisplayed()
                assertEquals(atHeading, list.position(), 0.001f)
                list.flick(up = false)
                assertEquals(0f, list.position(), 0f)
            }
        } finally {
            vm.viewModelScope.cancel()
            db.close()
        }
    }

    private fun listAt(index: Int, count: Int = 20): LazyListState {
        val state = LazyListState(index)
        compose.setContent {
            LazyColumn(
                state = state,
                modifier = Modifier.height(400.dp).testTag("list").transactionSectionFlicks(state, 6)
            ) {
                items(count) { Box(Modifier.fillMaxWidth().height(100.dp)) }
            }
        }
        return state
    }

    @Test
    fun belowThresholdSwipesCoastInBothDirectionsBetweenSections() {
        val state = LazyListState()
        compose.setContent {
            LazyColumn(
                state = state,
                modifier = Modifier.height(400.dp).testTag("list").transactionSectionFlicks(state, 6)
            ) {
                items(7) { Box(Modifier.fillMaxWidth().height(1000.dp)) }
            }
        }
        val list = compose.onNodeWithTag("list")
        list.flick(up = true, durationMillis = 60)
        compose.runOnIdle { assertTrue(state.canScrollBackward && state.firstVisibleItemIndex < 6) }
        list.performScrollToIndex(6)
        list.flick(up = false, durationMillis = 60)
        compose.runOnIdle { assertTrue(state.canScrollBackward && state.firstVisibleItemIndex < 6) }
    }

    @Test
    fun crossingHeadingDuringDragDoesNotSkipItInEitherDirection() {
        val state = listAt(5)
        val list = compose.onNodeWithTag("list")
        list.flick(up = true)
        compose.runOnIdle {
            assertEquals(6, state.firstVisibleItemIndex)
            assertEquals(0, state.firstVisibleItemScrollOffset)
        }
        list.performScrollToIndex(7)
        list.flick(up = false)
        compose.runOnIdle {
            assertEquals(6, state.firstVisibleItemIndex)
            assertEquals(0, state.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun slowDragStaysPutAndOrdinarySwipeCoastsWithinCharts() {
        val state = listAt(2)
        val list = compose.onNodeWithTag("list")
        list.performTouchInput {
            down(center)
            moveBy(Offset(0f, 60.dp.toPx()), 250)
            advanceEventTime(200)
            up()
        }
        compose.runOnIdle {
            assertEquals(1, state.firstVisibleItemIndex)
            assertTrue(state.firstVisibleItemScrollOffset > 0)
        }
        list.performTouchInput { swipe(center, center - Offset(0f, 120.dp.toPx()), 160) }
        compose.runOnIdle { assertTrue(state.firstVisibleItemIndex in 3..5) }
        list.flick(up = false)
        compose.runOnIdle { assertFalse(state.canScrollBackward) }
    }

    @Test
    fun revealingSelectedMonthKeepsPartialVerticalPosition() {
        val months = (12 downTo 1).map { "2026-${it.toString().padStart(2, '0')}" }
        val selected = mutableStateOf(months.last())
        val state = LazyListState(0, 40)
        compose.setContent {
            MyApplicationTheme {
                LazyColumn(Modifier.width(300.dp).height(300.dp), state = state) {
                    item { MonthSelector(selected.value, months, {}) }
                    item { Box(Modifier.height(500.dp)) }
                }
            }
        }
        compose.onNodeWithTag("month_chip_${months.last()}").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(40, state.firstVisibleItemScrollOffset)
            selected.value = months.first()
        }
        compose.onNodeWithTag("month_chip_${months.first()}").assertIsDisplayed()
        compose.runOnIdle { assertEquals(40, state.firstVisibleItemScrollOffset) }
    }

    @Test
    fun shortMonthShowsAllRowsAndCanReturnToTop() {
        val state = listAt(0, count = 8)
        val list = compose.onNodeWithTag("list")
        list.flick(up = true)
        compose.runOnIdle {
            assertFalse(state.canScrollForward)
            assertTrue(state.layoutInfo.visibleItemsInfo.any { it.index == 6 })
        }
        list.flick(up = false)
        compose.runOnIdle { assertFalse(state.canScrollBackward) }
    }

    @Test
    fun returnToSummaryDoesNotPauseBetweenUnevenCards() {
        val state = LazyListState(3)
        compose.setContent {
            LazyColumn(
                state = state,
                modifier = Modifier.height(400.dp).testTag("list").transactionSectionFlicks(state, 3)
            ) {
                item { Box(Modifier.fillMaxWidth().height(460.dp)) }
                item { Box(Modifier.fillMaxWidth().height(400.dp)) }
                item { Box(Modifier.fillMaxWidth().height(200.dp)) }
                items(5) { Box(Modifier.fillMaxWidth().height(80.dp)) }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("list").flick(up = false)
            val frames = mutableListOf<Pair<Int, Int>>()
            repeat(90) {
                compose.mainClock.advanceTimeByFrame()
                frames += compose.runOnUiThread { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            }
            assertEquals(0 to 0, frames.last())
            // Ignore touch release and final settling. Four identical positions mid-list
            // indicate that the animation stopped before the summary came into view.
            val pause = frames.drop(2).windowed(4).firstOrNull { window ->
                val (index, _) = window.first()
                index > 0 && window.all { it == window.first() }
            }
            assertTrue("Stopped mid-swipe at $pause", pause == null)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
