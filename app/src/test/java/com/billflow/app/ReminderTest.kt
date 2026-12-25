package com.billflow.app

import android.Manifest
import android.app.NotificationManager
import android.app.Notification
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderTest {
    @Test fun changingLanguageRefreshesNotificationWithoutDuplicatingIt() {
        val ctx = RuntimeEnvironment.getApplication()
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val tenant = Person(name = "سارا")
        val plan = Plan(personId = tenant.id, title = "اجاره", kind = Kind.RENT, incoming = true,
            amount = 25_000_000L, start = Jalali.today())
        val book = Book(people = listOf(tenant), plans = listOf(plan), hour = 0)
        Reminders.refresh(ctx, book)
        val before = manager.activeNotifications.single()
        assertTrue(before.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("due today"))
        Display.setLanguage(ctx, true)
        Reminders.refresh(ctx, book)
        val after = manager.activeNotifications.single()
        assertEquals(before.tag, after.tag)
        assertEquals("سررسید امروز • اجاره", after.notification.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertTrue(after.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
            .contains("۲۵,۰۰۰,۰۰۰ تومان"))
    }

    @Test fun onlyOpenDueTodayIsNotified() {
        val ctx = RuntimeEnvironment.getApplication()
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val today = Jalali.today()
        val bank = Person(name = "City Bank", bank = true)
        val loan = Plan(personId = bank.id, title = "House loan", kind = Kind.LOAN,
            amount = 8_000_000L, incoming = false, start = today, count = 12)
        val muted = loan.copy(id = uid(), remind = false)
        val future = loan.copy(id = uid(), start = today.atMonth(1))
        val book = Book(people = listOf(bank), plans = listOf(loan, muted, future), hour = 0)
        Reminders.refresh(ctx, book)
        val active = manager.activeNotifications.single()
        assertEquals(loan.id, active.tag)
        assertTrue(active.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("City Bank"))
        Reminders.refresh(ctx, book)
        assertEquals(1, manager.activeNotifications.size)
        val partial = book.record(Payment(planId = loan.id, amount = 2_000_000L, date = today))
        Reminders.refresh(ctx, partial)
        val remaining = manager.activeNotifications.single().notification.extras.getCharSequence(Notification.EXTRA_TEXT)
        assertTrue(remaining.toString().contains("6,000,000"))
        val paid = book.record(Payment(planId = loan.id, amount = loan.amount, date = today))
        Reminders.refresh(ctx, paid)
        assertEquals(0, manager.activeNotifications.size)
        Reminders.refresh(ctx, book.copy(notifications = false))
        assertEquals(0, manager.activeNotifications.size)
    }
}
