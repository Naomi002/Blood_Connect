# BloodConnect — Project Progress
**Course:** CSE 299 Junior Design | **Section:** 15 | **Group:** 3GP
**Members:** Fatin Sadab Sinan · Nabila Nawrose Naomi · Faiyaz Tahmid Shafa
**Last Updated:** Week 6

---

## Week-by-Week Status

| Week | Status | Summary |
|------|--------|---------|
| 1 | ✅ Done | DB schema, Android Studio setup, Google Maps API init |
| 2 | ✅ Done | Firebase Auth, donor availability toggle, map interface |
| 3 | ✅ Done | Blood compatibility algorithm, Find Donor, geospatial logic |
| 4 | ✅ Done | Donation analytics, notifications, connectivity/offline mode |
| 5 | ✅ Done | Unit tests (57 cases), GPS accuracy validation |
| 6 | ✅ Done | Firebase security rules, API key security, SplashActivity, AboutActivity, backup rules, release build config |

---

## Week 5 — Completed Tasks

### 1. Unit Tests — BloodCompatibility (`BloodCompatibilityTest.java`)
**File:** [app/src/test/java/com/gp3/bloodconnect/BloodCompatibilityTest.java](app/src/test/java/com/gp3/bloodconnect/BloodCompatibilityTest.java)
**Owner:** Fatin Sadab Sinan | **Tests:** 18
- O- as universal donor (donates to all 8 groups)
- AB+ as universal recipient (accepts all 8 groups)
- A+, A-, B+, B-, AB-, O+, O- each verified individually
- `isValidBloodGroup()`, `getAllBloodGroups()`, asymmetry, cross-check

### 2. Unit Tests — GeoUtils (`GeoUtilsTest.java`)
**File:** [app/src/test/java/com/gp3/bloodconnect/GeoUtilsTest.java](app/src/test/java/com/gp3/bloodconnect/GeoUtilsTest.java)
**Owner:** Faiyaz Tahmid Shafa / Sinan | **Tests:** 18
- Real Dhaka coordinates (NSU → Bashundhara, Gulshan, Mirpur, Uttara)
- Haversine accuracy, symmetry, `isWithinRadius`, `filterDonorsWithinRadius`, sort, `formatDistance`

### 3. Unit Tests — DonationAnalyticsHelper (`DonationAnalyticsTest.java`)
**File:** [app/src/test/java/com/gp3/bloodconnect/DonationAnalyticsTest.java](app/src/test/java/com/gp3/bloodconnect/DonationAnalyticsTest.java)
**Owner:** Fatin Sadab Sinan | **Tests:** 21
- `isEligibleToday`, `getDaysUntilEligible`, `getEligibilityProgress`
- 90-day rule edge cases, constants check, cross-method consistency

### 4. GPS Accuracy Precision Check — LocationHelper
**File:** [app/src/main/java/utils/LocationHelper.java](app/src/main/java/utils/LocationHelper.java)
**Owner:** Faiyaz Tahmid Shafa
- `ACCURACY_THRESHOLD_METERS = 100.0f`, `AccuracyLevel` enum (HIGH/MEDIUM/LOW)
- `isPreciseEnough()`, `formatAccuracySummary()`, auto-fallback on LOW accuracy

---

## Week 6 — Completed Tasks

### 1. Firebase Security Rules (`firebase-security-rules.json`)
**File:** [firebase-security-rules.json](firebase-security-rules.json)
**Owner:** Fatin Sadab Sinan
- `users/` — any authenticated user can read; only owner can write to their own node
- `bloodRequests/` — any auth user can read/create; only the seeker can update/delete
- `donationRecords/` — donor can only read/create their own records; no deletion
- `notifications/` — recipient reads their own; any auth user can create (to alert donors)
- `bloodBanks/`, `bloodInventory/` — read-only for all auth users (write = Admin SDK only)
- All unlisted paths denied by default

### 2. API Key Security
**Files:** [app/build.gradle](app/build.gradle), [app/src/main/AndroidManifest.xml](app/src/main/AndroidManifest.xml), [local.properties](local.properties)
**Owner:** Fatin Sadab Sinan
- Google Maps API key removed from `AndroidManifest.xml` (was hardcoded)
- Key stored in `local.properties` (already in `.gitignore`, never committed)
- `build.gradle` loads key via `manifestPlaceholders` and injects `${MAPS_API_KEY}` at build time
- `release` build type now has `minifyEnabled true` + `shrinkResources true` (ProGuard active)

### 3. SplashActivity — Polished Launch Screen
**Files:** [app/src/main/java/com/gp3/bloodconnect/SplashActivity.java](app/src/main/java/com/gp3/bloodconnect/SplashActivity.java), [activity_splash.xml](app/src/main/res/layout/activity_splash.xml), [bg_splash_gradient.xml](app/src/main/res/drawable/bg_splash_gradient.xml)
**Owner:** Nabila Nawrose Naomi
- Deep red gradient background with no white flash (window background set to `blood_red`)
- Logo scales in + fades in; app name and tagline slide up with 300 ms stagger
- After 2 s: checks Firebase auth → routes to `MainActivity` (logged-in) or `LoginActivity` (not)
- `SplashActivity` is now the launcher entry point; `LoginActivity` no longer exported

### 4. AboutActivity — Credits Screen for Presentation
**Files:** [app/src/main/java/com/gp3/bloodconnect/AboutActivity.java](app/src/main/java/com/gp3/bloodconnect/AboutActivity.java), [activity_about.xml](app/src/main/res/layout/activity_about.xml)
**Owner:** Nabila Nawrose Naomi
- Shows: course info (CSE 299, Section 15, Group 3GP, Faculty TNS1)
- Full team member list with student IDs and responsibilities
- Technology stack list
- GitHub link (tappable)
- Version badge: v1.0 — BloodConnect 2026
- Accessible from ProfileFragment

### 5. Backup & Data Extraction Rules (Production)
**Files:** [backup_rules.xml](app/src/main/res/xml/backup_rules.xml), [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml)
**Owner:** Fatin Sadab Sinan
- Excludes `notif_prefs.xml` and `blood_connect_prefs.xml` from Google backup (device-specific)
- Excludes all cache directories
- Applies to both cloud backup and device-to-device transfer (Android 12+)

---

## Full File Inventory

### Activities / Fragments (UI Layer)
| File | Week | Owner | Description |
|------|------|-------|-------------|
| `SplashActivity.java` | **6** | Nabila | Animated launch screen with auth routing |
| `LoginActivity.java` | 2 | Sinan | Firebase email/password auth |
| `SignUpActivity.java` | 2 | Sinan | New user registration |
| `MainActivity.java` | 1 | All | Bottom nav host |
| `MainFragment.java` | 1–3 | All | Dashboard home |
| `FindDonorActivity.java` | 3 | Sinan | Search donors by blood group + location |
| `MapActivity.java` | 2 | Shafa | Full-screen map activity |
| `MapFragment.java` | 2–4 | Shafa | Embedded map: donors + requests + offline |
| `ProfileFragment.java` | 2–6 | Nabila | Profile, availability toggle, record donation, About link |
| `HistoryFragment.java` | 4 | Sinan | Donation timeline + analytics |
| `NotificationFragment.java` | 4 | Nabila | Inbox: blood request notifications |
| `RequestFragment.java` | 3–4 | Nabila | Create/browse blood requests |
| `AboutActivity.java` | **6** | Nabila | Credits screen for faculty presentation |

### Models (Data Layer)
| File | Description |
|------|-------------|
| `User.java` | Donor/seeker profile |
| `BloodRequest.java` | Blood request with urgency, location, status |
| `BloodBank.java` | Blood bank / donation camp |
| `BloodInventory.java` | Per-group inventory levels |
| `DonationRecord.java` | Individual donation log entry |
| `Notification.java` | App notification message |

### Utils (Business Logic)
| File | Week | Owner | Description |
|------|------|-------|-------------|
| `BloodCompatibility.java` | 3 | Sinan | 8-group compatibility map |
| `GeoUtils.java` | 1–2 | Shafa | Haversine distance, radius filter, sort, format |
| `LocationHelper.java` | 1, 5 | Shafa | GPS permission + accuracy tier check |
| `DonationAnalyticsHelper.java` | 4 | Sinan | 90-day rule, streaks, badges, atomic record |
| `NotificationHelper.java` | 4 | Nabila | Firebase notifications, channels, mark-read |
| `BloodRequestHelper.java` | 3 | Nabila | CRUD for blood requests |
| `DatabaseHelper.java` | 1 | Sinan | Firebase DB reference factory |
| `DatabaseMigration.java` | 4 | Sinan | Schema migration utilities |
| `ConnectivityHelper.java` | 4 | Shafa | Network monitoring, offline banner, Firebase persistence |
| `ConnectionStatusView.java` | 4 | Shafa | Custom view for GPS/network status |
| `UIAnimationHelper.java` | 2 | Nabila | Entry animations, bounce, fade |

### Tests
| File | Tests | Status |
|------|-------|--------|
| `BloodCompatibilityTest.java` | 18 | ✅ Week 5 |
| `GeoUtilsTest.java` | 18 | ✅ Week 5 |
| `DonationAnalyticsTest.java` | 21 | ✅ Week 5 |
| `ExampleUnitTest.java` | 1 | (placeholder) |
| **Total** | **58** | |

### Config / Backend
| File | Description |
|------|-------------|
| `firebase-security-rules.json` | Production DB security rules (copy into Firebase Console) |
| `local.properties` | `MAPS_API_KEY` — not committed to git |
| `app/build.gradle` | `minifyEnabled true` for release; manifestPlaceholders for API key |
| `backup_rules.xml` | Excludes device-specific prefs from Google backup |
| `data_extraction_rules.xml` | Excludes caches from device transfer (Android 12+) |

---

## What to Show Faculty — Week 6

1. **App launch** — tap the icon → see the animated splash screen (logo scales in, text slides up, routes automatically)
2. **Security demo** — show `AndroidManifest.xml` has `${MAPS_API_KEY}` not a real key; show `local.properties` holds it
3. **Firebase security rules** — open `firebase-security-rules.json`, explain who can read/write each node
4. **About screen** — open Profile tab → tap About → shows course info, team, tech stack
5. **Run unit tests** — right-click test folder in Android Studio → Run Tests → 58 green checkmarks
6. **Full app demo** — Login → Dashboard → Find Donor → Map → Request blood → receive notification

---

## Demo Flow for Faculty Presentation

```
1. Open app  →  Splash screen (2 s animation)
2. Login     →  MainFragment dashboard
3. Profile   →  Show availability toggle, donation history
4. Find Donor → Select blood group → see compatible donors sorted by distance
5. Map        → Show donor pins and blood request markers
6. Requests   → Create a new blood request (Critical urgency)
7. Notifications → Show the notification arrives for compatible donors
8. Profile → About → Show team credits
9. Android Studio → Run tests → all 58 pass
```
