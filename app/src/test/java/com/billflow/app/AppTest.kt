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

    private fun menu(label: String) {
        ui.onNodeWithContentDescription("Menu").performClick()
        action(label)
    }

    @Test fun languageThemeAndAbout() {
        menu("About")
        ui.onNodeWithText("Mehrshad Matinfar").assertExists()
        ui.onNodeWithText("Version 1.0.1").assertExists()
        capture("about")
        action("Source on GitHub")
        val app = ui.activity.application
        val shadow = org.robolectric.Shadows.shadowOf(app)
        Assert.assertEquals("https://github.com/mehrshadmatinfar/BillFlow", shadow.nextStartedActivity.dataString)
        action("Telegram")
        Assert.assertEquals("https://t.me/mehrshadmatinfar", shadow.nextStartedActivity.dataString)
        action("GitHub Issues")
        Assert.assertEquals("https://github.com/mehrshadmatinfar/BillFlow/issues", shadow.nextStartedActivity.dataString)
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Settings")
        click("Dark")
        Assert.assertEquals(ThemeMode.DARK, Display.mode)
        capture("settings")
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Language")
        click("فارسی")
        Assert.assertTrue(Display.persian)
        ui.onNodeWithContentDescription("بازگشت").performClick()
        ui.onNodeWithText("خالص گردش حساب").assertExists()
        capture("persian")
        ui.onAllNodesWithText("تقویم").onLast().performClick()
        ui.onNodeWithText("مناسبت").assertExists()
        capture("persian_calendar")
        ui.runOnIdle {
            Display.load(app)
            Assert.assertTrue(Display.persian)
            Assert.assertEquals(ThemeMode.DARK, Display.mode)
            Assert.assertEquals("۱ فروردین ۱۴۰۵", Jalali(1405, 1, 1).label)
            Assert.assertTrue(Occasions.forDate(Jalali(1405, 1, 1))!!.contains("نوروز"))
            Assert.assertEquals("۳۰,۰۰۰,۰۰۰ تومان", 30_000_000L.money())
        }
        ui.onNodeWithContentDescription("منو").performClick()
        action("زبان")
        click("English")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Occasion").assertExists()
    }

    @Test fun contactDirectionsAndRentRole() {
        val party = Person(name = "Omid Rahimi", alias = "Unit 2")
        val rent = Plan(personId = party.id, title = "Unit 2 rent", kind = Kind.RENT, incoming = true,
            amount = 25_000_000, start = model.today, count = 12, remind = false)
        val refund = Plan(personId = party.id, title = "Repairs", kind = Kind.OTHER, incoming = false,
            amount = 3_000_000, start = model.today, remind = false)
        val book = Book(people = listOf(party), plans = listOf(rent, refund), notifications = false)
            .record(Payment(planId = rent.id, amount = 20_000_000, date = model.today))
            .record(Payment(planId = refund.id, amount = 1_000_000, date = model.today))
        ui.runOnIdle { model.save(book) }
        waitForSave()
        ui.onAllNodesWithText("People").onLast().performClick()
        click("Unit 2")
        ui.onNodeWithText("+19,000,000 toman").assertExists()
        ui.onNodeWithText("Net to collect").assertExists()
        ui.onNodeWithText("3,000,000 toman").assertExists()
        capture("balance")
        action("They pay me")
        action("Collect rent")
        ui.onNodeWithText("I am the landlord.", substring = true).assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        action("I pay them")
        action("Pay rent")
        ui.onNodeWithText("I am the tenant.", substring = true).assertExists()
        capture("tenant")
        ui.onNodeWithText("Amount per payment (toman)").performTextInput("8000000")
        action("Create plan")
        waitForSave()
        val newPlan = model.book.plans.last()
        Assert.assertFalse(newPlan.incoming)
        Assert.assertEquals(Kind.RENT, newPlan.kind)
        Assert.assertEquals(party.id, newPlan.personId)
        Assert.assertEquals(12, newPlan.count)
        Assert.assertEquals(-5_000_000L, model.accounts.contactBalance(party.id, model.today).netDue)
        ui.onNodeWithContentDescription("Back").performClick()
        action("Record money paid")
        ui.onNodeWithText("Repairs").assertExists()
        ui.onNodeWithText("Unit 2 rent").assertDoesNotExist()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Net to pay").assertExists()
        ui.runOnIdle {
            Display.setLanguage(ui.activity, true)
            Display.setTheme(ui.activity, ThemeMode.DARK)
        }
        ui.onNodeWithText("ماندهٔ بدهی من").assertExists()
        ui.onAllNodesWithText("۵,۰۰۰,۰۰۰ تومان").assertCountEquals(2)
        capture("persian_balance")
    }
}
