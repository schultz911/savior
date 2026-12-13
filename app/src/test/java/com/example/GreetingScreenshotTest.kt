package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.ui.components.ExpenditureHeroCard
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun greeting_screenshot() {
    composeTestRule.setContent {
      MyApplicationTheme {
        ExpenditureHeroCard(
          monthDisplay = "September 2026",
          totalExpenditure = 1425.80,
          transfersTotal = 250.00,
          spendsTotal = 1175.80,
          creditCardsTotal = 8500.00,
          selfTotal = 4000.00,
          currency = "₹",
          monthlyBudget = 2500.00,
          monthlySalary = 7500.00,
          monthlySavings = 6074.20,
          safeSpendPacing = com.example.ui.SafeSpendPacing(safeDailySpend = 107.42),
          onUpcomingCommitmentsClick = {},
          isNotificationActive = true,
          onToggleNotification = {}
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(
      filePath = "src/test/screenshots/greeting.png",
      roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f)
      )
    )
  }
}

