# BillFlow

BillFlow is an offline Android app for managing a building and personal loan payments. Its English Material 3 interface uses tomans and Jalali dates. It runs on Android 8.0 (API 26) and newer.

<p align="center">
  <img src="docs/screens/overview.png" width="23%" alt="Monthly cash flow and outstanding bills">
  <img src="docs/screens/calendar.png" width="23%" alt="Jalali month and selected date">
  <img src="docs/screens/rent.png" width="23%" alt="Recurring rent plan and settlement actions">
  <img src="docs/screens/converter.png" width="23%" alt="Full deposit converted to monthly rent">
</p>

The screenshots show fictional test records. A new installation starts with an empty ledger.

## Getting started

1. Open **People** and create a tenant or bank. Give a tenant a nickname such as *Unit 3*. A contact can have a photo and multiple phone numbers.
2. Choose **Rent** or **Installment** on Home. Select the contact, amount, first Jalali due date and number of payments. Choose *To collect* for incoming money or *To pay* for outgoing money. A repeat interval of 1 means monthly and 12 means yearly. For a single bill, turn off **Repeat**.
3. For a one-time transaction that has already happened, choose **+ → Other entry**, enter the amount and date, and enable **Already received** or **Already paid**.
4. Open a plan to record a payment, settle a particular month, or settle the entire plan. Open **Payments** or **Payment history** to undo a mistake.
5. Open **Charges** at the end of each month. Set the deadline and choose residents. Enter either a per-person amount or one total. Whole-toman remainders go to the first contacts selected. Review the individual amounts before confirming.

## How amounts work

- Home shows cash received minus money paid on the **payment dates** in the selected month. The two remaining amounts reflect unpaid bills with **due dates** in that month. Previous unpaid bills are listed separately. Open **Plans → Overdue** to review them all.
- A recurring plan creates one deadline per occurrence, even if the device is off when the month changes. Future installments are visible immediately. There is no background job that can add the same month's rent twice. Schedules support up to 600 installments, spaced 1–12 months apart.
- Payments are tracked separately for each plan. A custom amount covers the oldest unpaid installment first, then later installments. With rent of 25,000,000 toman, a payment of 20,000,000 leaves 5,000,000 due. A later payment of 30,000,000 clears both months. A payment cannot exceed the remaining total. A separate payment can be entered as another one-time transaction.
- **Settle** on a schedule row reserves the payment for that month. **Settle in full** also covers future dates. Removing payments or changing a schedule recalculates the balance.
- The **Deposit & rent** calculator is in the navigation drawer. Start with either full deposit or full monthly rent. The default rate is 100,000,000 toman of deposit for 3,000,000 toman of monthly rent. At 50% a full deposit of 1,000,000,000 becomes a 500,000,000 deposit and 15,000,000 monthly rent. Change both parts of the rate and tap **Save rate** to keep it.

## Dates and reminders

The independent Solar Hijri implementation uses the 33-year cycle in the relevant interval of K. M. Borkowski's [Persian calendar break table](https://www.astro.uni.torun.pl/~kb/Papers/EMP/PersianC-EMP.htm). It supports years 1250–1599. It uses 1 Farvardin 1399 = 20 March 2020 as an anchor. If a day is missing in a shorter month, its deadline falls on that month's last day. The next occurrence retains the original target day.

Tap a date to enter a Jalali date or browse **Occasions**. Selected Iranian occasions appear in English. Lunar events use the device's Umm al-Qura calendar and are marked as estimates. Local moon sightings can change dates. Choosing an occasion sets a date for the selected year. Subsequent recurrences follow the Jalali schedule.

Allow notifications on Android 13 and later. **Reminders** controls the local check hour, the last-day charge prompt and each plan. Reminders use an inexact Android alarm and are refreshed after reboot, time changes and app updates. Android may defer delivery, especially under battery restrictions. Opening the app rechecks unpaid deadlines for the day. A force-stopped app must be opened again.

## Data and privacy

Records are stored in the app's private directory using atomic file replacement. No account or internet permission is required. Calling, SMS, WhatsApp and Telegram actions open external apps or links selected by the user. For messaging links, Iranian numbers beginning with 0 use country code +98. Use an international number for other countries. Service availability and privacy settings affect profile access.

Use **Menu → Backup & restore** before uninstalling or changing devices. Export includes profile photos, settings and payments. The default password-protected format uses AES-256-GCM and PBKDF2-HMAC-SHA256 with a fresh salt and 210,000 iterations. Without password protection the file contains readable JSON. Keep backups private. The unencrypted data size limit is 32 MiB. Restoring validates the file, shows record counts and asks for confirmation before replacing local data. Forgotten backup passwords cannot be recovered.

## Build and test

Use JDK 17, Android SDK Platform 35 and Android SDK Build Tools 34.0.0 or a compatible Android Studio installation. Set `ANDROID_HOME` or configure `local.properties`. The Gradle wrapper downloads Gradle 8.10.2. The first test run also downloads Robolectric Android runtime artifacts.

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

Debug builds are in `app/build/outputs/apk/debug/`. The optimized release under `app/build/outputs/apk/release/` is unsigned. Sign with your own private Android key using Android Studio or `apksigner`. Preserve the same key for app updates. No signing credentials are stored in the repository.

The SVG in `artwork/` is the supplied BillFlow icon. The launcher uses its vector paths with padding for Android's adaptive masks.

## License

See [LICENSE](LICENSE).
