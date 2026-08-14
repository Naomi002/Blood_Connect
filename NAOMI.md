# Nabila Nawrose Naomi — Contribution Report
**Course:** CSE 299 Junior Design | **Section:** 15 | **Group:** 3GP  
**Role:** UI/UX Design · Navigation · Blood Request System · Notifications · Splash & About Screens

---

## One-Line Summary
> "I built what you see and feel — every screen's layout, the notification inbox, the blood request workflow, the splash animation, and the About credits screen."

---

## Week 1 — App Layout & Navigation Structure

### What I Did
Set up Android Studio for the team and built the foundational UI of the entire app. Designed and wired up the main navigation structure — the bottom navigation bar with five tabs — and created the initial screen layouts.

### Files I Worked On

**`app/src/main/java/com/gp3/bloodconnect/MainActivity.java`** *(Week 1 foundation)*  
- Set up the `BottomNavigationView` with five tabs: Home, Requests, History, Map, Profile
- Wired each tab to its corresponding Fragment using `FragmentTransaction`
- Configured `MaterialToolbar` as the top app bar
- Established the `fragment_container` as the host for all screens

**`app/src/main/res/layout/activity_main.xml`**  
- `MaterialToolbar` at top with app name and bell icon
- Offline banner (`tvOfflineBanner`) hidden by default — shown by `ConnectivityHelper`
- `FrameLayout` fragment container
- Floating bottom navigation card with `BottomNavigationView` (5 items)

**`app/src/main/res/layout/activity_dash_fragment.xml`** *(initial version)*  
- Initial dashboard layout with greeting header, blood type display, and quick action buttons

**`app/src/main/res/layout/activity_profile_fragment.xml`** *(initial version)*  
- Profile header with avatar, name, and stats
- Bottom navigation through all 5 screens verified working

**UI Animations — `app/src/main/java/utils/UIAnimationHelper.java`**  
Built a shared animation library used across all screens:
- `fadeInUp(View, long delay)` — fade + translate up animation with configurable delay for staggered entry
- `scaleBounce(View, long delay)` — scale from 0 + overshoot interpolator for card pop-in
- `startPulse(View)` — infinite pulse animation for the availability status dot
- `startFloat(View)` — infinite gentle float for the hero blood drop icon
- `animateCountUp(TextView, int target, long duration)` — animates a number from 0 to target (used on Lives Saved, donation count)

---

## Week 2 — Availability Toggle & UI Polish

### What I Did
Built the donor availability toggle — the real-time on/off switch that controls whether a donor appears in search results. Also built the UI animation system used throughout the entire app.

### Files I Worked On

**`app/src/main/java/com/gp3/bloodconnect/ProfileFragment.java`** *(Week 2 availability toggle)*  
- `SwitchCompat` toggle wired to Firebase: `users/{uid}/isAvailable` updates in real time
- `switchAvailable.setOnCheckedChangeListener()` — calls `updateAvailability(boolean)` on every toggle
- `isLoadingData` guard prevents the switch from triggering Firebase writes during initial data load
- Status text updates immediately: "Active" (green) or "Inactive" (red) without waiting for re-fetch

**Real-time Firebase demo:**  
Toggle Available → Firebase Console → `users/{uid}/isAvailable` flips from `true` to `false` in under 1 second. This is what controls donor visibility in search results.

**`app/src/main/java/utils/UIAnimationHelper.java`** *(full implementation)*  
Complete animation utility:
```
animateCountUp()  → Stats counters on dashboard and history
fadeInUp()        → All card entries (100ms, 200ms, 300ms stagger)
scaleBounce()     → Quick action buttons
startPulse()      → Status dot on dashboard
startFloat()      → Hero icon
```

---

## Week 3 — Blood Request System (Full CRUD)

### What I Did
Built the entire blood request system from scratch — the most feature-rich screen in the app. Create, list, filter, search, fulfill, cancel, delete requests. Integrated with calls and directions.

### Files I Worked On

**`app/src/main/java/com/gp3/bloodconnect/RequestFragment.java`** *(core implementation)*  
A 700-line fragment covering:

**Create Request Dialog (`showCreateRequestDialog()`):**
- Blood group spinner (8 options)
- Hospital name, address, bags needed (1–20), contact number, notes fields
- Urgency radio buttons: Critical / Urgent / Normal
- Location status display — shows attached GPS coordinates or warns if unavailable
- Input validation: hospital name, bags (numeric, 1–20), contact number required
- Double-submit prevention: button disabled + text changed to "Submitting..."
- On success: calls `BloodRequestHelper.createRequest()` then triggers `NotificationHelper.notifyCompatibleDonors()` (Week 4 hook added by Sinan)

**Live Request List:**
- `BloodRequestHelper.getActiveRequests()` — loads all active requests from Firebase
- Distance calculation for each request using `GeoUtils.calculateDistanceKm()`
- `RecyclerView` + `RequestAdapter` (nested class) — custom `ViewHolder` binding

**Filter Tabs:**
- All / Critical / Urgent / Mine — each filters `allRequests` list in memory
- "Mine" filter uses `FirebaseAuth.getCurrentUser().getUid()` to match `seekerId`

**Search:**
- Live text watcher on the search box — filters by hospital name, blood group, address, seeker name simultaneously

**Request Options (own requests only — 3-dot menu):**
- Mark as Fulfilled → `BloodRequestHelper.fulfillRequest()`
- Cancel Request → `BloodRequestHelper.cancelRequest()`
- Delete Request → confirmation dialog → `BloodRequestHelper.deleteRequest()`

**Call button:** Opens Android dialer with `tel:` URI  
**Directions button:** Opens Google Maps navigation; falls back to web Maps if Maps app not installed

**`app/src/main/java/utils/BloodRequestHelper.java`**  
Full CRUD helper for blood requests (~300 lines):

Extended `BloodRequest` inner class (beyond the basic model):  
`seekerName`, `hospitalName`, `hospitalAddress`, `bagsNeeded`, `urgencyLevel`, `contactNumber`, `notes`, `fulfilledBy`, `distanceKm`

Methods:
- `createRequest(bloodGroup, hospital, address, bags, urgency, lat, lon, contact, notes, callback)` — generates push key, saves to `bloodRequests/{id}` with all fields + `status: "Active"` + `createdAt` timestamp
- `getActiveRequests(RequestListCallback)` — queries where `status == "Active"`, parses and sorts by urgency (Critical first) then time (newest first)
- `getActiveRequestsNearby(lat, lon, radiusKm, callback)` — adds distance filter
- `getMyRequests(userId, callback)` — filters by `seekerId`
- `fulfillRequest(requestId, fulfilledBy, callback)` — sets `status: "Fulfilled"`
- `cancelRequest(requestId, callback)` — sets `status: "Cancelled"`
- `deleteRequest(requestId, callback)` — removes the node entirely
- `getTimeAgo()` — formats timestamp as "5 mins ago", "2 hours ago", "3 days ago"

**`app/src/main/res/layout/dialog_create_request.xml`**  
The create request dialog layout: blood group spinner, hospital fields, bags input, urgency radio group, contact + notes, location status box, submit button.

---

## Week 4 — Notification Inbox

### What I Did
Built the full in-app notification system — the inbox screen that shows blood request alerts, with real-time updates, filters, and read/unread management.

### Files I Worked On

**`app/src/main/java/com/gp3/bloodconnect/NotificationFragment.java`**  
Real-time notification inbox (~530 lines):

**Real-time Firebase listener (`startRealtimeListener()`):**
- Queries `notifications` where `recipientId == currentUserId`
- `ValueEventListener` fires every time any notification changes (new, read status update, delete)
- Parses all `AppNotification` fields from each `DataSnapshot`
- Sorts by `createdAt` descending (newest first)

**Filter system:**
- All / Unread / Requests — in-memory filtering of `allNotifications` list
- `currentFilter` preserved across Firebase updates
- Unread count displayed in header: "3 unread" or "All read ✓"

**Mark All Read:**  
Button appears only when there are unread notifications → calls `NotificationHelper.markAllAsRead()`

**Individual notification actions (long press):**
- Mark as Read / Mark as Unread
- Delete (with confirmation dialog)
- View Request → navigates to `RequestFragment` via bottom nav

**Tap action:**
- Marks notification as read
- If type is `blood_request`: switches bottom nav to Requests tab

**Card styling by read state:**
- Unread: white background `#FFF8F8`, full alpha title, elevated card (4dp), red unread dot
- Read: white background, 60% alpha title/message, flat card (1dp), no dot

**`NotificationAdapter`** (nested class):
- Binds title, message, urgency label, time-ago, timestamp
- Color-codes urgency indicator bar: Critical=red, Urgent=orange, Normal=green
- Urgency chip text + color matches bar color
- `getTimeAgo()` uses `Math.abs()` to handle devices with wrong system clocks

**`app/src/main/java/utils/NotificationHelper.java`** *(shared with Sinan, Naomi owns the UI/inbox side)*  
Naomi's contribution to `NotificationHelper`:
- `getMyNotifications(NotificationListCallback)` — single-read fetch for profile/history
- `markAsRead(String notificationId, SimpleCallback)` — sets `isRead: true`
- `markAllAsRead(SimpleCallback)` — batch multi-path update for all unread
- `deleteNotification(String notificationId, SimpleCallback)` — removes node

---

## Week 5 — UI Responsiveness Testing

### What I Did
Focused on verifying that all UI flows work end-to-end on real devices. Tested notifications, animations, offline behavior, and layout across screens.

### Testing Performed

**Notification trigger verification:**
- Created A+ blood request on Account 1 → confirmed notification arrived on Account 2 (A+ donor) within seconds
- Verified notification appears in both the in-app inbox AND as a system notification

**Animation review:**
- Dashboard loads with fade-in stagger (100ms, 200ms, 300ms, 550ms per card)
- History screen cards animate in correctly
- Map markers appear with correct urgency colors

**Offline mode UI:**
- Airplane mode ON → offline banner "No internet — showing cached data" appears at top
- Navigate through screens → donors and requests still load from Firebase local cache
- Airplane mode OFF → banner changes to "Back online — syncing" then fades out

**Layout verification on multiple screen sizes:**
- Bottom navigation clips correctly with `paddingBottom="100dp"` on all fragments
- Stats cards don't overflow on small screens (360dp wide)
- Card elevation shadows visible with `clipToPadding="false"` and `clipChildren="false"`

---

## Week 6 — Splash Screen & About Screen

### What I Did
Built two new screens for the final delivery: the animated splash screen that launches the app, and the About screen that shows course and team information.

### Files I Worked On

**`app/src/main/java/com/gp3/bloodconnect/SplashActivity.java`**  
- Deep red gradient background — `windowBackground` set to `blood_red` so there is zero white flash on launch
- **Animation sequence:**
  1. Logo: `scaleX/scaleY` 0.5→1.0 + `alpha` 0→1 over 700ms (AccelerateDecelerateInterpolator)
  2. App name: `translationY` +30dp→0 + `alpha` 0→1 over 500ms, delayed 300ms
  3. Tagline: same as name, delayed 500ms
  4. Group badge: `alpha` 0→1 over 400ms, delayed 700ms
- After 2 seconds: `FirebaseAuth.getInstance().getCurrentUser()` check:
  - Logged in → start `MainActivity`, finish `SplashActivity`
  - Not logged in → start `LoginActivity`, finish `SplashActivity`
- Registered as `LAUNCHER` activity in `AndroidManifest.xml`; `LoginActivity` is no longer exported

**`app/src/main/res/layout/activity_splash.xml`**  
- Root: `ConstraintLayout` with `bg_splash_gradient` background (deep red to darker red)
- Center: `ImageView` (blood drop logo, 110dp) constrained to center
- Below logo: "BloodConnect" (28sp, white, sans-serif-medium) with 16dp top margin
- Below name: "Smart Blood Donor Matching" (14sp, #B0FFFFFF)
- Bottom: Group badge "CSE 299 · Section 15 · Group 3GP" (12sp, #80FFFFFF)

**`app/src/main/res/drawable/bg_splash_gradient.xml`**  
Gradient drawable: `#B22222` → `#7B0000` (angle 135°)

**`app/src/main/java/com/gp3/bloodconnect/AboutActivity.java`**  
- Back button: `finish()` on press
- Course info display: CSE 299, Section 15, Group 3GP, Faculty TNS1
- Team member list with student IDs and responsibilities
- Technology stack list
- GitHub link: tappable — opens in browser via `Intent.ACTION_VIEW`
- Version badge: "v1.0 — BloodConnect 2026"

**`app/src/main/res/layout/activity_about.xml`**  
- Red gradient header banner with back button and app logo
- Project Info card: course, section, group, faculty
- Team Members card: all three members with IDs and roles
- Tech Stack card: Android, Firebase Auth, Realtime DB, Google Maps SDK, Material Design 3
- GitHub link row
- Version footer

**Profile → About link:**  
The About screen is accessible from the Profile tab. A dedicated "About BloodConnect" row (purple star icon + forward arrow) was added to the Profile settings card. Tapping it launches `AboutActivity`.

---

## Full File List

| File | Week | Type |
|------|------|------|
| `activity_main.xml` | 1 | Layout |
| `activity_dash_fragment.xml` *(initial)* | 1 | Layout |
| `activity_profile_fragment.xml` *(initial)* | 1 | Layout |
| `utils/UIAnimationHelper.java` | 1–2 | Utility |
| `ProfileFragment.java` *(availability toggle)* | 2 | Fragment |
| `utils/BloodRequestHelper.java` | 3 | Utility |
| `RequestFragment.java` | 3 | Fragment |
| `dialog_create_request.xml` | 3 | Layout |
| `item_blood_request.xml` | 3 | Layout |
| `NotificationFragment.java` | 4 | Fragment |
| `fragment_notifications.xml` | 4 | Layout |
| `item_notification.xml` | 4 | Layout |
| `NotificationHelper.java` *(inbox methods)* | 4 | Utility (shared) |
| *(UI responsiveness testing)* | 5 | QA |
| `SplashActivity.java` | 6 | Activity |
| `activity_splash.xml` | 6 | Layout |
| `bg_splash_gradient.xml` | 6 | Drawable |
| `AboutActivity.java` | 6 | Activity |
| `activity_about.xml` | 6 | Layout |
