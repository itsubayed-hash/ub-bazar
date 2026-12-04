package com.ub.bazar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.domain.ShoppingTotals
import com.ub.bazar.ui.MainUi
import com.ub.bazar.ui.ShoppingModeScreen
import com.ub.bazar.ui.theme.UbBazarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShoppingModeUiTest {
    @get:Rule val rule = createComposeRule()

    private fun item(id: String, name: String, bought: Boolean) = ShoppingItemEntity(
        id = id, sessionId = "s", name = name, category = "সবজি", quantityMilli = 1000, unit = "কেজি",
        estUnitPricePoisha = 5000, actualUnitPricePoisha = null, purchased = bought, createdAt = 1, updatedAt = 1
    )

    @Test
    fun tappingAnItem_asksForThePrice_andReportsIt() {
        val items = listOf(item("1", "আলু", false), item("2", "পেঁয়াজ", true))
        var bought: Pair<String, Long?>? = null
        rule.setContent {
            UbBazarTheme {
                ShoppingModeScreen(
                    ui = MainUi(items = items, totals = ShoppingTotals.compute(items, 0)),
                    onBack = {}, onBuy = { i, p -> bought = i.id to p }, onUnbuy = {}, lastPrice = { null }
                )
            }
        }
        rule.onNodeWithText("আলু").assertIsDisplayed()
        rule.onNodeWithText("পেঁয়াজ").assertIsDisplayed()
        rule.onNodeWithText("আলু").performClick()
        val confirm = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.shop_mode_bought)
        rule.onNodeWithText(confirm).performClick() // empty price is allowed
        rule.waitForIdle()
        assertEquals("1" to null, bought)
    }
}
