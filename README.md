# SeoRoute Android

Android app for **SeoRoute / WesClass**, the Seoul event discovery + booking + gate check-in app from the
Mobile Programming project (WesClass Group, 2026).

Kotlin · Jetpack Compose · Material 3 · Retrofit · Firebase Auth + Cloud Messaging · CameraX + ML Kit ·
Kakao Maps · HMAC dynamic QR tickets.

One app serves four roles: attendee, organizer, gate staff (ticketing), and admin. The role comes from the
backend after sign-in and decides which home screen opens.

- Download the APK: [Releases](https://github.com/WesClass/SeoRouteFE/releases) (Android 14 or later)
- Demo accounts: [Demo accounts](#demo-accounts)
- Step-by-step functional check: [Testing guide](#testing-guide)
- Backend repository: [WesClass/backendWesclass](https://github.com/WesClass/backendWesclass)
- API contract: [`docs/API.md`](https://github.com/WesClass/backendWesclass/blob/HEAD/docs/API.md) in the backend repository

> **No backend setup needed.** The API, database, and Firebase are already running online, and the app is
> configured to use them. Install the APK, connect to the internet, and sign in with a demo account.
> Server status: <https://api.smbgarasibmw.my.id/ready>

---

## Demo accounts

All accounts share one password:

```text
GantiPasswordKuatKamu!
```

| Email | Password | Role | Opens on |
| --- | --- | --- | --- |
| `attendee1@example.com` | `GantiPasswordKuatKamu!` | Attendee | Discover |
| `attendee2@example.com` | `GantiPasswordKuatKamu!` | Attendee | Discover |
| `organizer@hanganglive.example` | `GantiPasswordKuatKamu!` | Organizer (Hangang Live Productions) | Organizer Studio |
| `gate1@hanganglive.example` | `GantiPasswordKuatKamu!` | Gate staff (Hangang Live Productions) | Attendees / check-in |
| `admin@seoroute.example` | `GantiPasswordKuatKamu!` | Admin | Admin Overview |

How to sign in:

1. Open the app and tap **Sign in**.
2. Type an email and the password from the table, including the final `!`.
3. Tap **Sign in**. An internet connection is required.

The password is case-sensitive. In debug builds, the **Demo User / Organizer / Gate Staff / Admin** chips
fill in the email only, so the password still has to be typed. To switch roles, sign out first: **Profile →
Sign out** for attendees, or **Log out** on the other roles' home screens.

These accounts are for demonstration only. Do not enter real personal data.

---

## What is implemented

| Area | App behavior |
| --- | --- |
| Sign-in | Email/password and Google through Firebase; sign-up with email verification; password reset; session restored on restart |
| Discovery | Discover and Explore with search, filters, sorting, and pagination from the backend |
| Event details | Poster, schedule, remaining spots, weather for outdoor events, Kakao map with an "Open in Kakao Map" link |
| Translation | Korean event text translated to English on the device (ML Kit); can be turned off in Profile |
| Interests | Free-open events use **Interested**; other events can be saved with the heart button |
| Booking | Free reservations and simulated paid bookings (Card, KakaoPay, NaverPay); no real charge |
| Dynamic QR | Digital ticket with an HMAC-SHA256 QR that changes every 15 seconds |
| Gate check-in | CameraX + ML Kit scanner; success is shown only after the backend accepts the ticket |
| Organizers | Create, edit, publish, and cancel events; cover photo upload; address search; attendees; gate staff; organization profile |
| Admin | Platform stats, events across organizers, agency creation, organizer access, weather refresh |
| Notifications | In-app inbox and Firebase Cloud Messaging push alerts |

Known limitations:

- Payments are simulated (project scope).
- Ticket scanning in the app needs a connection. The backend supports offline scan sync, but the app does not use it yet.
- In Admin → People, **Edit** and **Hide agency** only last for the current session. Creating agencies and
  assigning or removing organizers are saved to the backend.
- The notification inbox shows sample entries when an account has no notifications.
- The Kakao map needs an ARM device and a registered signing key; otherwise an illustrative map is shown or
  the map is unavailable.

---

## Testing guide

The main flow uses three roles. Two devices make it easiest: one shows the ticket QR and the other scans it.
With one device, take the QR to another screen and scan it straight away, since the code expires quickly.

### 1. Organizer: publish an event

Sign in as `organizer@hanganglive.example`.

1. On **Overview**, tap **Create event**.
2. Fill in the title, category, date, time, and venue (**Select Address** searches real places).
3. Under **Admission & Ticketing**, choose **Free Booking** or **Paid Ticket** and set the capacity. Paid
   events also need a price.
4. Set the status to **Active** and tap **Save & Publish Event**.

Expected: the event appears under **Events** and becomes visible to attendees.

### 2. Attendee: book a ticket

Sign in as `attendee1@example.com`.

1. Find the event in **Discover** or **Explore** and open it.
2. Tap **Reserve spot** (free) or **Book ticket** (paid).
3. Accept the terms, then tap **Confirm free reservation** or **Simulate payment**.
4. Tap **View my ticket**.

Expected: the booking is confirmed, the ticket is listed under **Tickets**, and its QR changes every 15 seconds.

### 3. Gate staff: check the attendee in

Sign in as `gate1@hanganglive.example` on the second device.

1. Use **Switch Event** if the event from step 1 is not selected.
2. Tap **Scan QR ticket** and allow camera access.
3. Scan the attendee's QR.

Expected: **Check-in successful**. Scanning the same ticket again is rejected because it is already used.

### 4. Organizer: cancel an event

Sign in as the organizer, open the event with **Edit**, set the status to **Cancelled**, enter a reason, and
confirm.

Expected: attendees with a booking get a cancellation entry in their inbox (bell icon on Discover), plus a
push alert if notifications are allowed.

### 5. Admin: review the platform

Sign in as `admin@seoroute.example`.

1. **Overview** shows platform stats and **Refresh weather data** for outdoor events in the next 48 hours.
2. **Events** lists events from all organizers and opens them for editing.
3. **People** creates agencies and assigns or removes organizer accounts.

Reassigning a demo account changes its role for everyone, so use a new account to test organizer access.

---

## Quickstart

These steps are only for building the app from source. To try the app, install the APK from
[Releases](https://github.com/WesClass/SeoRouteFE/releases).

Requirements: Android Studio, Android SDK 37, and a device or emulator running Android 14 (API 34) or later.
The Gradle daemon uses JDK 25.

1. Clone the repository and open it in Android Studio:

   ```bash
   git clone https://github.com/WesClass/SeoRouteFE.git
   ```

2. Get the team's `google-services.json` for `com.example.seoroute` and place it in `app/`. The build fails
   without it.
3. Optional, for the Kakao map: add the native app key to `local.properties`.

   ```properties
   KAKAO_NATIVE_APP_KEY=...
   ```

4. Sync Gradle and run the `app` configuration, or build a debug APK:

   ```bash
   ./gradlew :app:assembleDebug          # macOS / Linux
   .\gradlew.bat :app:assembleDebug      # Windows PowerShell
   ```

   The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

The build uses the deployed backend, so there is no need to clone or run the backend repository.

---

## Configuration

| Setting | Location | Required | Purpose |
| --- | --- | --- | --- |
| `google-services.json` | `app/` (gitignored) | yes | Firebase Authentication and Cloud Messaging |
| `KAKAO_NATIVE_APP_KEY` | `local.properties` (gitignored) or environment variable | no | Kakao map on event details |
| `BASE_URL` | [`app/build.gradle.kts`](app/build.gradle.kts) | preset | Backend API, `https://api.smbgarasibmw.my.id/api/v1/` |

Each signing key must also be registered, including every teammate's debug key:

- **Google sign-in:** add the SHA-1 and SHA-256 fingerprints to the Firebase project. "Account reauth failed"
  means the fingerprint is missing. Email/password sign-in does not need this.
- **Kakao map:** add the key hash to the Kakao app. "Map unavailable" (HTTP 401) means it is missing.

The Kakao SDK ships ARM libraries only. On an x86_64 emulator, install with:

```bash
adb install --abi arm64-v8a app/build/outputs/apk/debug/app-debug.apk
```

---

## How it works

### Sign-in

1. Firebase checks the password or Google account. The password never reaches the SeoRoute backend.
2. The app sends the Firebase ID token to `POST /auth/sync`.
3. The backend returns a SeoRoute session and the user's role, and the app opens that role's home screen.

New accounts start as attendees and must verify their email before signing in. Debug builds also show
**Dev sign-in (QA only)**, which skips the password and works only while the server has
`DEV_AUTH_ENABLED=true`. Use the normal **Sign in** button with the demo accounts.

### Ticket QR

The app gets the ticket secret from `GET /me/tickets/{id}/qr` and generates
`ticket_id:hmac_sha256(secret, floor(unix_time / 15))`. It corrects for a wrong phone clock using the server's
counter. The scanner sends the token to `POST /ticketing/events/{id}/check-in`, where the backend validates it.

### Push notifications

After sign-in and permission approval, the app registers its FCM token with `POST /me/device-tokens` and
removes it on sign-out. Push needs a device or emulator with Google Play services. If the inbox updates but no
alert arrives, check that `/ready` reports `fcm_configured: true`.

---

## Tests

```bash
./gradlew :app:testDebugUnitTest            # local unit tests
./gradlew :app:connectedDebugAndroidTest    # needs a device or emulator
```

Unit tests cover QR token generation against a backend fixture, QR rotation and clock correction, translation
fallbacks, and poster resizing.

---

## Project layout

```text
app/src/main/java/com/example/seoroute/
  MainActivity.kt         entry point and role-based navigation
  model/                  screen models, repositories, sign-in, sample data
  network/                Retrofit service, API client, translation, poster upload, push
  ui/components/          shared event cards, navigation bars, map, address search, QR camera
  ui/screens/             attendee, organizer, ticketing, and admin screens
  ui/theme/               colors, typography, theme
app/src/main/res/         artwork, icons, strings
app/src/test/             local unit tests
app/src/androidTest/      device tests
gradle/                   version catalog and wrapper
```
