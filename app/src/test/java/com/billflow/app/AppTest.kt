package com.billflow.app

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h851dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var model: FlowModel

    @Before fun ready() {
        model = ViewModelProvider(ui.activity)[FlowModel::class.java]
        ui.waitUntil(10_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            model.ready
        }
        ui.waitForIdle()
    }

    private fun capture(name: String) {
        val folder = File("build/screens").apply { mkdirs() }
        val bitmap = ui.runOnIdle {
            val view = ui.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(android.graphics.Canvas(it))
            }
        }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun click(label: String) = ui.onNodeWithText(label).performClick()
    private fun waitForSave() {
        ui.waitUntil(10_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            !model.busy
        }
        ui.waitForIdle()
    }
    private fun action(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    @Test fun dashboardAndCalendar() {
        ui.onNodeWithText("No bills scheduled").assertExists()
        capture("home")
        ui.onAllNodesWithText("Calendar").onLast().performClick()
        ui.onNodeWithText("Occasion").assertExists()
        capture("calendar")
        ui.onNodeWithContentDescription("Next month").performClick()
        ui.onNodeWithContentDescription("Choose date").performClick()
        click("Occasions")
        ui.onAllNodesWithText("Nowruz", substring = true).onFirst().assertExists()
        click("Cancel")
        ui.onNodeWithContentDescription("Menu").performClick()
        click("Deposit & rent")
        action("All rent")
        ui.onNodeWithText("30,000,000 toman").assertExists()
        capture("converter")
    }

    @Test fun rentLifecycle() {
        click("Rent")
        action("Choose person or bank")
        ui.onNodeWithText("Full name").performTextInput("Hassan Rezaei")
        ui.onNodeWithText("Nickname or unit (optional)").performTextInput("Unit 3")
        click("Save contact")
        waitForSave()
        ui.onNodeWithText("Amount per payment (toman)").performTextInput("25000000")
        action("Remind me on the due date")
        action("Create plan")
        waitForSave()
        ui.onNodeWithText("300,000,000 toman").assertExists()
        capture("rent")
        action("Record payment")
        ui.onNodeWithText("Amount received (toman)").performTextInput("20000000")
        action("Save payment")
        waitForSave()
        Assert.assertEquals(5_000_000L, model.accounts.single().next!!.left)
        action("Settle month")
        click("Confirm")
        waitForSave()
        Assert.assertEquals(1, model.accounts.single().next!!.index)
        action("Settle in full")
        click("Confirm")
        waitForSave()
        Assert.assertNull(model.accounts.single().next)
        Assert.assertEquals(model.book, Files.read(ui.activity))
    }

    @Test fun splitBuildingChargeAndReview() {
        val people = listOf(Person(name = "Hassan Rezaei", alias = "Unit 3"),
            Person(name = "Omid Rahimi", alias = "Unit 2"), Person(name = "City Bank", bank = true))
        val month = model.today
        val rent = Plan(personId = people[0].id, title = "Monthly rent", kind = Kind.RENT, incoming = true,
            amount = 25_000_000, start = month.copy(day = 25), count = 12, remind = false)
        val loan = Plan(personId = people[2].id, title = "Home loan", kind = Kind.LOAN, incoming = false,
            amount = 12_500_000, start = month.copy(day = 23), count = 24, remind = false)
        val b = Book(people = people, plans = listOf(rent, loan), notifications = false)
            .record(Payment(planId = rent.id, amount = 20_000_000, date = month))
        ui.runOnIdle { model.save(b) }
        waitForSave()
        capture("overview")
        click("Charges")
        action("Split total")
        ui.onNodeWithText("Total (toman)").performTextInput("2000001")
        action("Select all")
        action("Apply charges")
        click("Apply")
        waitForSave()
        Assert.assertEquals(listOf(1_000_001L, 1_000_000L), model.book.plans.drop(2).map { it.amount })
        Assert.assertEquals(model.book, Files.read(ui.activity))
        ui.onAllNodesWithText("People").onLast().performClick()
        click("Unit 2")
        ui.onNodeWithText("Omid Rahimi").assertExists()
    }
}
