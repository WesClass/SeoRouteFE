# SeoRoute Android

SeoRoute is an Android app for discovering events in Seoul, reserving tickets, and managing events and venue check-in. This repository contains the Android frontend. The SeoRoute backend maintains the API contract according to the documentation in the backend repository.

## Current progress

| Role | Implemented in the frontend | In progress |
| --- | --- | --- |
| **Attendee** | Event discovery and details, saved interests, free reservations, simulated paid bookings, My Tickets, and an in-app notification inbox. Booking confirmation shows success after the backend responds. The digital ticket screen renders a rotating QR from backend ticket data. Revised event views to include weather status card on outdoor events. Event details show a Kakao map of the venue with an "Open in Kakao Map" link. Event images use the real poster (organizer upload or Seoul open data) and fall back to a category illustration. Free-open events have no ticket: **Interested** saves the event directly. Full Booking and Paid events show a disabled **Fully booked** button. | End-to-end QR check-in needs device verification. The Kakao map only renders for builds whose key hash is registered (see Run locally). Some screens retain sample data when backend data is unavailable. Need verification for push notification for changes in the saved events (e.g. event cancelled).|
| **Organizer** | Event listing, creation and editing, native date and time pickers, and an API-backed cancellation action. The Create Event form starts empty and validates title, time, venue and capacity. Organizers pick a cover photo from the gallery; it is shrunk on the device and uploaded to the backend. "Select Address" searches places through the backend and stores coordinates. The Overview reservation total is computed from the organizer's synced published events. The People screen requests event attendees and check-in stats. The Profile screen edits the organization profile (name, registration ID, support email and hotline) through the API, loads gate staff, grants ticketing access to an existing account by email, and removes access after backend confirmation. | Cover upload needs the backend with the `event_posters` migration deployed. Gate staff access is removed (not paused) through the available backend endpoint. |
| **Ticketing** | Event selection, ticket manifests, stats, and online check-in. The scanner uses CameraX and bundled ML Kit to read attendee QR codes and submit them for backend validation. | End-to-end testing on a device and offline scan sync are pending. |
| **Admin** | Overview requests platform stats. The Console loads events across organizers and opens the selected event for editing. The Agencies screen lists only backend agencies (with loading, empty and retry states), can create an agency through the API, assign an existing registered email to an agency, or unbind them. Active-event counts come from synced events. Added weather refresh option to queue weather status in next 48 hours. | Verify the stats field mapping against the deployed response. Agency edit/remove are session-local. Admin event creation and persistent agency edits/removals require backend support. |

### Recent frontend updates

- Email/password sign-in uses Firebase Authentication. Firebase checks the password, and the app exchanges the Firebase ID token at `/auth/sync`, the same route as Google sign-in. **Create account** creates a Firebase user and sends a verification email. **Forgot password?** sends a Firebase reset email. The backend rejects unverified addresses, so sign-in resends the verification link and asks the user to verify first.
- The Music, Arts, Festival, and Outdoors cards on Discover open Explore with the matching category selected.
- Explore uses the backend for search, filters, sorting, pagination, and the matching event count. It shows empty and error states, with a retry action for failed requests.
- The shared event card in Discover, Explore, and Saved leaves more space between the date and location line and the admission badge. Cards can grow when titles wrap.
- The check-in camera has a centered QR guide with corner brackets and a dimmed surround. Check-in still uses CameraX, ML Kit, and backend validation.
- The Android home-screen icon and launch splash use the original SeoRoute artwork, including the wordmark.
- Event images load the backend `poster_url` with Coil through one shared `EventImage` component. Uploaded covers are served by the backend at `/api/v1/events/{id}/poster`.
- Free-open events: **Interested** toggles Saved on the detail page and the heart button is hidden. They no longer open the booking, success, or ticket screens.
- Booking and Paid events show a disabled **Fully booked** button when no slots remain. The spots row is hidden when capacity is unknown instead of showing sample numbers.
- The organizer gate-staff card no longer has the three-dot "ready" toggle, which only changed local UI. Use **Remove** to revoke access.
- The Discover vibe cards no longer stay highlighted after a tap, since they open Explore.

## To-dos
- [x] Wire Google sign-in to Firebase and exchange the Firebase ID token through `/auth/sync`.
- [x] Verify Google sign-in, role routing, and sign-out on a device.
- [x] Firebase email/password sign-in, signup with email verification, and password reset.
- [ ] Verify email/password sign-in for each demo role on a device, using the shared test password. Ask the backend team to set `DEV_AUTH_ENABLED=false` on the demo server before the presentation.
- [x] Integrate CameraX and ML Kit for QR scanning and online check-in. The app shows success only when the backend accepts the scan.
- [ ] Test the full flow on devices. Sign in → book a free or simulated paid ticket → open My Tickets → scan the QR → verify check-in. Also test expired and already-used tickets, failed bookings, and a staff account after access is granted or removed.
- [x] Organizer Overview: Replace the hardcoded 142 with an API-backed reservation total. It now counts current bookings across the organizer's published events.
- [x] Organizer events and People: Handle pagination and clear stale data when the API returns an empty list. Remove fake check-in totals. Make event cancellation reflect the backend response before updating the list.
- [x] Organizer Profile: Replace the placeholder edit action and hardcoded phone toggle with an actual profile form.
- [x] Admin Agencies: Show only backend agencies and remove fabricated active-event counts.
- [ ] Admin Overview: Verify the stats fields against a real API response. Hide unsupported admin actions (agency edit/remove, admin event creation) until the necessary routes are available.
- [ ] Verify Explore with a real Seoul Open Data Plaza import. Confirm the event appears under **All** and under its matching category once the backend maps the imported category.
- [ ] Check the launcher icon and cold-start splash on a device, and confirm the scanner guide is visible over the live camera preview.
- [x] Check if KakaoMaps or Google Maps Compose is available to use and then use it to display event map location, and parse their coordinates (such as longitude, latitude, venue, district, etc.)
- [ ] Register every team build's Kakao key hash (and the release key) on the Kakao app; an unregistered build shows "Map unavailable" (HTTP 401).
- [ ] Deploy the backend with the `event_posters` migration, then test on a device: create an event with a cover photo, replace the photo, and confirm Seoul imports show their posters.
- [ ] Register every team build's SHA-1 in Firebase so Google sign-in works on all builds ("Account reauth failed" means the fingerprint is missing).

## Tech stack

- **Android UI** — Kotlin, Jetpack Compose, and Material 3. Minimum SDK 34, compile and target SDK 37.
- **Networking and sessions** — Retrofit, OkHttp, Kotlin coroutines, and JSON mapping. The backend session is kept in memory and renewed from the saved Firebase sign-in when the app starts.
- **Images and maps** - Coil 3 loads event posters; Kakao Maps SDK shows venue locations.
- **Ticket QR** - ZXing Core for encoding, HMAC-SHA256 for rotating ticket tokens, and CameraX with bundled ML Kit Barcode Scanning for decoding.
- **Firebase** - Email/password and Google sign-in use Firebase Authentication. Google sign-in goes through Android Credential Manager. Firebase Cloud Messaging is wired up for event updates, with device testing pending.
- **Build** — Gradle Kotlin DSL, the Gradle wrapper, and a version catalog.

## Project structure

```text
SeoRoute/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/seoroute/
│       │   │   ├── MainActivity.kt         # App entry point and role-based navigation
│       │   │   ├── model/                 # Screen models, repositories, and demo data
│       │   │   ├── network/               # Retrofit service, API client, and token storage
│       │   │   └── ui/
│       │   │       ├── components/        # Shared controls and navigation bars
│       │   │       ├── screens/           # Attendee, organizer, ticketing, and admin screens
│       │   │       └── theme/             # Colors, typography, and theme
│       │   └── res/                       # App resources and artwork
│       ├── test/                          # Local JVM tests
│       └── androidTest/                   # Device and emulator tests
├── gradle/                               # Version catalog, daemon settings, and wrapper config
├── gradlew / gradlew.bat
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## API integration Notes

Explore reads `GET /events` from the SeoRoute backend. The backend imports Seoul Open Data Plaza listings via the admin-only `POST /admin/sync/seoul` route and uses the server's `SEOUL_OPEN_API_KEY`. Check `GET /admin/sync-runs` after triggering an import. The museum listing used in testing was a seeded sample (`demo-seoul-0001`), so a live import still needs verification. The API matches categories exactly. The Arts filter sends `Art`, while the sample is stored as `Exhibition`.

Outdoor event details show the last weather check, rain risk, and any available rain probability or precipitation from `GET /events/{id}/weather`. Admin Overview can queue a refresh through `POST /admin/sync/weather` for eligible outdoor events in the next 48 hours. The API's `202 Accepted` confirms that the refresh was queued. Weather details show the updated values once the job finishes and the data is fetched again.

The configured API base URL is [`https://api.smbgarasibmw.my.id/api/v1/`](https://api.smbgarasibmw.my.id/api/v1/), set in [`app/build.gradle.kts`](app/build.gradle.kts). [`SeoRouteRetrofitService.kt`](app/src/main/java/com/example/seoroute/network/SeoRouteRetrofitService.kt) declares the routes, and [`SeoRouteApiClient.kt`](app/src/main/java/com/example/seoroute/network/SeoRouteApiClient.kt) attaches the backend bearer token and maps responses to app models.

**Sign in** (email/password) and **Continue with Google** both sign in with Firebase and send the Firebase ID token to `/auth/sync`. The password never reaches the SeoRoute backend. The app stores the SeoRoute session and uses the role returned by the backend. Sign-in errors appear on the sign-in screen. New accounts start as attendees. The demo chips fill only the email. The shared test password is kept out of the repository, so ask the backend team for it.

Debug builds also show a small **Dev sign-in (QA only)** link. It uses `/auth/dev`, which does not check the password, and can fall back to a local demo account. Release builds hide it, and the server accepts it only while `DEV_AUTH_ENABLED=true`. Endpoint payloads and server behavior are documented in the backend repository.

### Push notification QA

The Android app uses `POST /me/device-tokens` to register its FCM token after sign-in and permission approval, and to update it when Firebase rotates it. It uses `DELETE /me/device-tokens` on sign-out. The backend sends event alerts through FCM.

Use a physical device with Google Play services or a Google Play-enabled emulator, the team's Firebase configuration, and a backend-connected attendee account. Use a separate organizer session to cancel a test event the attendee booked.

- [ ] Allow notifications. With SeoRoute in the background, verify that a cancellation produces a system notification and an entry in the attendee's inbox. Tap the alert and confirm it opens the app.
- [ ] Repeat with a different event while SeoRoute is open. Confirm that an alert appears in the notification shade.
- [ ] Deny notifications and repeat the cancellation. Verify that the update still appears in the inbox when refreshed.
- [ ] Sign out while online and immediately sign in as a different attendee on the same device. Verify that each account receives alerts only while it is the active account, and that the previous account's alerts are cleared from the shade.
- [ ] Reinstall the app, sign in, and allow notifications again. Verify that a new cancellation still reaches the device after registration.

If the inbox updates but push is missing, ask the backend team to verify that `/ready` reports `fcm_configured: true` and to check the FCM send logs for the test event.

## Run locally

1. Open the repository in Android Studio and install Android SDK 37. The Gradle daemon configuration targets JDK 25.
2. Obtain the team's Firebase Android configuration for `com.example.seoroute` and place it at `app/google-services.json`. Git ignores this file.
   For Google sign-in, register the build signing key's SHA-1 and SHA-256 fingerprints in the Firebase project and use the current configuration file.
3. For the Kakao map, ask the team for the Kakao native app key and add it to `local.properties` (Git ignores this file):
   ```
   KAKAO_NATIVE_APP_KEY=...
   ```
   "Select Address" search runs on the backend (`GET /geo/search`), so the Kakao REST key lives only on the server. Your debug key hash must be registered on the Kakao app's native app key. Without the keys the app falls back to the illustrative map. The Kakao map SDK ships ARM libraries only, so on an x86_64 emulator install with `adb install --abi arm64-v8a app/build/outputs/apk/debug/app-debug.apk`.
4. Sync Gradle and run the `app` configuration on an emulator or device running API 34 or later. Backend-dependent flows require network access and an account supported by the deployed environment.

To build a debug APK from the repository root, run `./gradlew :app:assembleDebug` on macOS/Linux or `.\gradlew.bat :app:assembleDebug` in Windows PowerShell.
