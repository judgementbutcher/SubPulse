package dev.subpulse.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BoardPeriod
import dev.subpulse.app.ui.components.SpendDashboard
import dev.subpulse.app.ui.screens.ReceiptView
import dev.subpulse.app.ui.theme.SubPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class SpendViewsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val today = LocalDate.of(2024, 2, 18)
    private val subs = listOf(SubscriptionDto("test", "Test storage", price = 19.25, start = today.toString()))
    private val settings = SyncedSettingsDto(signedAmounts = false)

    @Test fun periodExpansionAndReturn() {
        var opened: String? = null
        compose.runOnUiThread {
            compose.activity.setContent {
                SubPulseTheme {
                    SpendDashboard(
                        subs = subs,
                        settings = settings,
                        fx = FxTableDto(),
                        history = emptyMap(),
                        today = today,
                        masked = false,
                        initialPeriod = BoardPeriod.MONTH,
                        initialMetric = null,
                        onOpenDetail = { opened = it.id },
                    )
                }
            }
        }
        compose.onNodeWithText("本周").performClick().assertIsSelected()
        compose.onNodeWithText("订阅支出").performClick()
        compose.onNodeWithText("Test storage").performClick()
        compose.runOnIdle { assertEquals("test", opened) }
        compose.onNodeWithContentDescription("收起明细").performClick()
        compose.onNodeWithText("账目笔数").assertIsDisplayed()
        compose.onNodeWithText("本周").assertIsSelected()
    }

    @Test fun receiptRespondsToDateAndPrivacyChanges() {
        val masked = mutableStateOf(false)
        compose.runOnUiThread {
            compose.activity.setContent {
                SubPulseTheme {
                    Column {
                        ReceiptView(subs, settings, FxTableDto(), emptyMap(), today, "2024", masked.value,
                            onToggleMask = { masked.value = !masked.value }, onOpenDetail = {})
                    }
                }
            }
        }
        compose.onNodeWithText("月度订阅账单").assertIsDisplayed()
        compose.onNodeWithText("每日").performClick()
        compose.onNodeWithText("每日订阅账单").assertIsDisplayed()
        compose.onNodeWithTag("receipt-total").assertTextEquals("$19.25").performClick()
        compose.onNodeWithTag("receipt-total").assertTextEquals("****").assertIsDisplayed()
        compose.onNodeWithText("$19.25").assertDoesNotExist()
        compose.onNodeWithText("Test storage").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("$19.25").assertDoesNotExist()
        compose.onNodeWithContentDescription("上一期").performClick()
        compose.onNodeWithText("本期暂无账目").performScrollTo().assertIsDisplayed()
    }
}
