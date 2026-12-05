# Car 360 — AI Vehicle & Specification Scanner

**Car 360** is a modern Android vehicle recognition and engineering specification scanner built with Kotlin and Jetpack Compose. Capture a photo with your camera or select an image from your gallery to identify a vehicle's exact make, model, generation, factory paint code, and full mechanical specification sheet.

---

## Core Capabilities

### 1. Dynamic Non-Update AI Model Discovery
Hardcoded AI model IDs eventually retire or return HTTP 404 errors after a few months. **Car 360** prevents identification degradation over time without requiring app updates:
* **Live Model Discovery**: Automatically queries the active provider's live `/models` endpoint (Google Gemini `v1beta/models`, OpenAI, and Groq) and ranks the newest multimodal vision models automatically.
* **Self-Healing Cache**: Caches discovered active models locally for 24 hours and immediately invalidates and refreshes the model list if any model returns HTTP 404 or becomes retired.
* **Structured JSON Vision Pipeline**: Uses strict `systemInstruction` and JSON output parsing across **Google Gemini**, **OpenAI**, **Groq**, **OpenRouter**, and **Anthropic Claude**, with a resilient Markdown parser fallback.
* **Transparent Status Notices**: Surfaces clear, actionable error banners for revoked/invalid keys, rate limits, or offline scenarios instead of silently masking errors.

### 2. Systematic Vehicle Specification Report
Every scan renders a structured engineering report with responsive Material 3 cards:
* **Hero Identity & Quick Telemetry**: Make, model, generation/era, vehicle segment, body configuration, plus a 3-column summary strip (`Power`, `Drivetrain`, `Fuel`).
* **Exterior Paint & Color Analysis**: OEM color name, finish classification, factory paint code, shade/tone analysis, accent trim details, and a tap-to-copy HEX swatch pill.
* **Powertrain & Mechanical Architecture**: Engine configuration, max horsepower, peak torque, drivetrain, transmission, fuel type, top speed, and fuel efficiency.
* **Chassis, Dimensions & Design Profile**: Dimensions, ground clearance, curb weight, and distinctive exterior design markers.
* **Instant Spec Sheet Export**: Formatted monospace report (`JetBrains Mono`) with one-tap clipboard copy.
* **Model Verification & Switcher**: Quick-switch horizontal chips and a searchable 18+ vehicle catalog picker for instant offline spec lookups.

### 3. Persistent Offline Garage
* **Room Database (`v3` with Schema Migration)**: Persists complete vehicle specification records (`vehicleSegment`, `torque`, `transmission`, `fuelType`, `topSpeedMileage`, `dimensionsWeight`, paint specs) safely across app upgrades.
* **Durable Local Photo Storage**: Stores compressed Garage thumbnails inside private internal `filesDir/garage_images/` rather than temporary cache directories so saved photos do not disappear during Android OS cache cleanups.
* **Search & Full Detail Modal**: Filter saved vehicles by make, color, segment, or fuel type, and inspect full reports in a scrollable modal.

---

## Security Architecture
* **Android Keystore Encryption**: User API keys are encrypted at rest with hardware-backed `AES/GCM/NoPadding` (`256-bit`) via `AndroidKeyStore` before storage in private `SharedPreferences`.
* **No Embedded Secrets**: Zero hardcoded API keys in source code or `.env` files; keys are masked by default in the input dialog with an explicit reveal toggle.
* **Header-Only Auth & Zero Log Leakage**: Gemini keys are transmitted via the `x-goog-api-key` HTTP header instead of URL query strings, and HTTP logging interceptors are omitted so credentials never leak to Logcat.
* **Strict Network & Backup Rules**: Enforces HTTPS-only traffic (`usesCleartextTraffic="false"` and `network_security_config.xml`), disables cloud/device backups of preferences (`allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`), and scopes `FileProvider` strictly to private cache paths.

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge Scaffold, TopBar, BottomNav, BackHandler
├── data/
│   ├── ApiKeyManager.kt             # Android Keystore AES-GCM key storage, provider detection & model cache
│   ├── CarAnalyzerRepository.kt     # Live model discovery, multi-provider vision API & Room persistence
│   ├── local/
│   │   ├── AppDatabase.kt           # Room DB (v3) with MIGRATION_2_3
│   │   ├── CarScanDao.kt            # Flow & one-shot queries for Garage management
│   │   └── CarScanEntity.kt         # Persisted vehicle specification entity
│   └── remote/
│       ├── GeminiApiService.kt      # Retrofit interface (x-goog-api-key header + live listModels)
│       └── GeminiModels.kt          # Moshi request/response models
├── model/
│   └── CarModels.kt                 # Domain models, report formatter, and 18-vehicle reference catalog
├── ui/
│   ├── CarViewModel.kt              # StateFlow MVVM controller + temp file cleanup
│   ├── components/
│   │   ├── ApiKeyDialog.kt          # Masked key input, provider detection, live key tester
│   │   ├── AutomotiveTopBar.kt      # Branded Car 360 top bar & navigation bar
│   │   ├── CarResultView.kt         # Structured specification report cards
│   │   └── ModelPickerDialog.kt     # Searchable vehicle catalog selector
│   ├── screens/
│   │   ├── ScannerScreen.kt         # Responsive viewfinder, camera/gallery capture, error handling
│   │   └── GarageHistoryScreen.kt   # Searchable offline vehicle log & detail modal
│   └── theme/                       # Material 3 Dark Cockpit colors, Space Grotesk / Plus Jakarta Sans / JetBrains Mono
└── util/
    └── ImageUtils.kt                # Stream bounds decoding, EXIF rotation, color extraction & scoped file helpers
```

---

## Getting Started

### Prerequisites
* Android Studio Ladybug (2024.2+) or newer
* Android SDK 36 (`minSdk 26`, `targetSdk 36`)
* JDK 17+

### API Key Configuration
1. **In-App (Recommended)**: Open **Car 360**, tap **Add Key** / **Vision Key** in the top bar, paste your Gemini (`AIza...`), OpenAI (`sk-...`), Groq (`gsk_...`), OpenRouter (`sk-or-...`), or Anthropic (`sk-ant-...`) key, tap **Test Key Now**, and save.
2. **Build Environment (Optional)**: Set `GEMINI_API_KEY` in the project secrets or `.env` (never commit real keys to version control).

### Build & Test Commands
```bash
# Build Debug APK
gradle assembleDebug

# Run JVM Unit & Robolectric Tests
gradle :app:testDebugUnitTest
```

---

## Permissions
* `android.permission.CAMERA` — Used exclusively when the user taps **Camera** to capture a vehicle photo.
* `android.permission.INTERNET` — Used exclusively for live AI vision analysis and model discovery over HTTPS.
