**English** | [Русский](./README.ru.md)

# CasioBortman

**Standalone Kotlin + Jetpack Compose Android companion app & reverse-engineered BLE GATT client for the Casio G-SHOCK DW-H5600-1 (Module 3515/3516).**

CasioBortman talks directly to the watch over Bluetooth Low Energy — completely offline, with **no Casio ID cloud account or official Casio Watches app required** — decodes the watch's proprietary binary health & workout flash dumps on-device, forwards Android notifications to the watch's MIP display, and optionally syncs daily telemetry and workouts to a self-hosted [`MoshkaBortmanStar/casio-mcp`](https://github.com/MoshkaBortmanStar/casio-mcp) backend & MCP server.

---

## Companion Ecosystem

- **Android BLE Client (this repository):** [`MoshkaBortmanStar/CasioBortman`](https://github.com/MoshkaBortmanStar/CasioBortman)
- **Self-Hosted Backend & MCP Server:** [`MoshkaBortmanStar/casio-mcp`](https://github.com/MoshkaBortmanStar/casio-mcp) — receives daily Lifelog & Activity Log workout payloads over HTTPS and exposes your watch telemetry to AI assistants via the Model Context Protocol (MCP).

---

## Key Features

### 1. Standalone BLE GATT & Pairing / Re-pair
- Direct BLE GATT client targeting Casio's proprietary Watch Features Service (`26eb000d-b012-49a8-b1f8-394fb2032b0f`).
- Generates and persists a local 10-byte Casio **AppId** (`CASIO_APP_INFORMATION`, opcode `0x22`), handles Android Bluetooth bonding/re-pairing, negotiates ATT MTU (up to 517 bytes), and performs automatic foreground reconnect to the last paired watch.
- Reads live watch condition (`0x28`: battery level, temperature, flash readiness, watch MTU, pending Lifelog / Activity Log flags).

### 2. Non-Destructive Lifelog & Activity Log Flash Reader (`CONVOY`)
- **Lifelog (`cat=46` / `0x2E`)** and **Activity Log Workouts (`cat=28..32`)** downloader implemented strictly in **non-destructive read-only mode** (never writes `LOG_STATUS_MANAGER` erase/ack flags back to flash).
- Verifies every 256/512-byte `AIR_DATA` block against Casio's native CRC via **`libcrc_api.so`** (`jp.co.casio.crc.CalcCrcApi.nCrc`) before bitwise inversion (`~byte`).
- **Incremental local `.bin` dump cache:** saves raw binary dumps under `filesDir/lifelog_dumps/` and `filesDir/workout_dumps/` (`slot_{bit}_{yyyyMMdd_HHmmss}_{header,data,lap}.bin`), skipping already-cached workout bundles on subsequent syncs.
- **Newest-first workout pull:** scans enabled slot headers (`cat=30`), sorts newest-first, and pulls up to 10 newest uncached workouts per incremental batch (or all 100 slots `0..99` on demand).
- **`LOW_BUSY (00 01 04)` auto-recovery:** drains stale `CONVOY` notifications, issues `ABORT_TRANSACTION`, waits for the watch's flash controller to settle, and retries cleanly.
- **Same-day Lifelog dump merging (`LifelogDecoder.mergeDailyReports`):** merges multiple dumps captured throughout the same calendar day so afternoon/evening pulls preserve morning **Sleep (`0x53`)** and **Nightly Recharge (`0x5A`)** records alongside updated steps, HR samples, and calories.

### 3. Full Binary Telemetry Decoders
- **`LifelogDecoder`:** parses the 20-byte Lifelog header and TLV stream (`0x65` current snapshot, `0x63` historical daily summary, `0x50` 5-min steps, `0x51` 5-min calories, `0x52` 2-min heart rate, `0x53` 4-stage Sleep hypnogram, `0x56` 1-min activity classification, `0x5A` Nightly Recharge ANS/HRV/breathing/sleep score, `0x5B` Cardio Load status, `0x72` trace anchors, `0x73` Smart Alert traces).
  - Surfaces total steps, step goal, distance, total & active kcal, hourly activity bars, 24h HR curve with min/avg/max/resting BPM, 7 daily activity zones, Cardio Load status, 4-stage Sleep hypnogram (`DEEP`, `LIGHT`, `REM`, `AWAKE`), and Nightly Recharge ANS/Sleep dials.
- **`ActivityLog3515Decoder`:** decodes 256-byte workout headers (`cat=30`), 4096-byte linked telemetry flash blocks (`cat=31`), and lap blocks (`cat=32`) for `GYM_WORKOUT`, `RUNNING`, `WALKING`, `INTERVAL_TIMER`, and other 3515/3516 sport modes.
  - Full workout detail view with interactive touch HR scrubber, Polar 5-zone HR breakdown (`1 VERY LIGHT` – `5 MAXIMUM`), lap splits (pace, distance, HR, calories), cardio load, and fat / carbs / protein energy source breakdown.

### 4. Watch Controls & MIP-Screen Pager
- **1-tap Time Sync:** writes `CURRENT_TIME` (`0x09`) with sub-second `fractions256` precision, local timezone / DST metadata, and `CURRENT_TIME_MANAGER` (`0x39`) handshake.
- **5 Hardware Alarms:** reads and writes Alarm 1 (`0x15`) and Alarms 2–5 (`0x16`) with enable and one-time flags.
- **Custom MIP-Screen Cards & Quick Presets:** sends arbitrary text cards/formulas directly to the DW-H5600-1 MIP display over `CASIO_NOTIFICATION` (`26eb0030`) using Casio's `~byte` inverted framing, with optional previous-card replacement and `event=2` card dismissal.
- **Phone Notification Auto-Forwarding (`CasioNotificationListenerService`):** listens to Android status-bar notifications, filters out ongoing/group-summary/duplicate notifications (`NotificationFilter`), maps apps & Android categories to Casio icon categories (`0..13`), forwards alerts automatically, and dismisses them from the watch (`event=2`) when cleared on the phone.

### 5. Hands-Free Auto-Pull & Sync to `casio-mcp`
- **Automatic Foreground BLE Pull (`BleAutoPullPolicy`):** when the app opens in the foreground and BLE is ready, automatically runs:
  1. **Lifelog pull (`cat=46`)** -> merge daily report -> optional auto-sync to `casio-mcp`
  2. **1.5 s inter-transfer settle delay** (prevents watch flash `LOW_BUSY`)
  3. **New Workouts pull (`cat=28..32`)** -> incremental decode -> optional auto-sync to `casio-mcp`
- Enforces a **30-minute cooldown** after successful pulls (with a 2-minute failure backoff) and guards against uploading synthetic/demo data.
- Pure-stdlib HTTPS client (`CasioMcpSyncClient`) with Bearer-token authentication supporting `/api/v1/health`, `/api/v1/sync/lifelog`, and `/api/v1/sync/workouts`.

### 6. Roronoa Zoro Glassmorphic UI & Bilingual `EN / RU`
- Custom Jetpack Compose glassmorphic UI layered over a full-bleed Roronoa Zoro wallpaper with translucent emerald/gold frosted cards and custom `Canvas` visualizations (HR curves, sleep hypnogram, Nightly Recharge dials, Polar HR zone bars, interactive workout scrubber).
- **`Art` wallpaper peek mode:** temporarily fades out the UI chrome and scrim so the full artwork is visible.
- **Instant `EN` / `RU` language toggle:** defaults to `EN`, switches the entire interface immediately without restarting, and persists across app launches (`UiPrefs`).
- **Calendar-day `<` / `>` navigation (`DashboardCalendarNavigator`):** browse strict per-day merged Lifelog digests and workouts across stored history.
- Four main tabs: **Dashboard**, **Watch**, **Pager**, and **Sync**.

---

## Reverse-Engineered Protocol Summary

### GATT Service & Characteristics
Casio's proprietary 128-bit base UUID for prefixes starting with `0x26eb` is `26ebXXXX-b012-49a8-b1f8-394fb2032b0f`:

| Name | Short ID | Role |
| :--- | :--- | :--- |
| `CASIO_WATCH_FEATURES_SERVICE` | `26eb000d` | Primary watch service on DW-H5600-1 (Module 3515/3516) |
| `CASIO_DATA_REQUEST_SP` (`DRSP`) | `26eb0023` | Transaction control plane for Lifelog & Activity Log transfers |
| `CASIO_CONVOY` | `26eb0024` | Bulk transport channel (`START_STATE`, `CONNECTION_PARAMETER`, `CURRENT_PARAMETER_2`, `AIR_DATA`, `FAIL_REASON`) |
| `CASIO_READ_REQUEST_FOR_ALL_FEATURES` | `26eb002c` | Multiplexer read request opcode writer |
| `CASIO_ALL_FEATURES` | `26eb002d` | Multiplexer read/write characteristic (time `0x09`, alarms `0x15`/`0x16`, app info `0x22`, watch condition `0x28`, notification manager `0x3D`, etc.) |
| `CASIO_MULTIPLE_READ_REQUEST_FOR_ALL_FEATURES` | `26eb002e` | Multi-opcode request characteristic |
| `CASIO_MULTIPLE_ALL_FEATURES` | `26eb002f` | Multi-opcode response characteristic |
| `CASIO_NOTIFICATION` | `26eb0030` | Bitwise-inverted notification add/delete stream |

### `CASIO_NOTIFICATION` (`26eb0030`) Wire Framing
Before transmission, each notification packet has the raw layout:
- `[0..3]`: `notificationId` (`int32 LE`)
- `[4]`: `event` (`0x00` = ADDED, `0x02` = DELETED)
- `[5]`: `eventFlag` (`0x01` = cut-in alert popup + vibration/sound)
- `[6]`: `category` (`0..13`, Casio icon category)
- `[7..21]`: 15 ASCII bytes formatted as `yyyyMMdd'T'HHmmss` (or 15 zero bytes for deletion)
- Four UTF-8 strings (`appName`, `title`, `subtitle`, `message`), each prefixed with `uint16 LE` byte length (truncated to UTF-8 codepoint boundaries using limits reported by `NOTIFICATION_MANAGER` opcode `0x3D`).

On the wire, the raw packet is split into chunks of `max(mtu - 4, 1)` bytes and **every byte is bitwise-inverted (`~byte`)**. Deleting a card (`event=0x02`) sends the exact 30-byte zero-string payload inverted in the same way.

### `CONVOY` Transfer State Machine (`0023` `DRSP` + `0024` `CONVOY`)
1. Host sends `DRSP` `START_TRANSACTION` (`0x00`) with category (`46` for Lifelog, `28` for Activity Log session) and negotiates `CONVOY` `START_STATE` (`0x00`), `CONNECTION_PARAMETER` (`0x04`), and `CURRENT_PARAMETER_2` (`0x06`, reporting MTU, sector size, and CRC block size).
2. Watch streams bulk bytes as `CONVOY` `AIR_DATA` (`0x05`) fragments.
3. Host accumulates each block (256 B for headers, 512 B for Lifelog/flash blocks) plus a trailing 2-byte little-endian CRC, validates the raw wire bytes using `libcrc_api.so` (`CalcCrcApi.crc(payloadLen, rawBlock)`), and then bitwise-inverts (`~byte`) every payload byte.
4. Host acknowledges sectors via `DRSP` `CONFIRMATION_SECTOR_END` (`0x07`) — or requests retry via `CONFIRMATION_SECTOR_FAIL` (`0x08`) / `RESTART_SECTOR` (`0x06`) — and finishes cleanly with `END_TRANSACTION` (`0x04`) and `CONVOY` `FAIL_REASON(0x00)`.
5. If the watch replies `START_STATE` reason `0x04` (`LOW_BUSY`) or `0x07` (`IN_PREPARATION`), CasioBortman aborts stale state, waits, and retries automatically.

### `CONVOY` Lifelog (`cat=46`) Multi-Chunk Drain & TLV Records
- **Multi-chunk morning backlog drain (`mIsRestartLoadLifelog`):** mirrors Casio's `WatchDataForQW3515LifelogReceiver` restart loop. After overnight sleep, chunk 1 typically transfers the raw overnight telemetry backlog (e.g. `0x52` HR, `0x56` activity, `0x72`/`0x73` traces), while computed morning **Sleep (`0x53`)** and **Nightly Recharge (`0x5A`)** arrive in a follow-up `cat=46` chunk. Whenever a pass returns `>= 450` B, CasioBortman waits `1,200 ms` and issues follow-up `cat=46` passes (up to 4 total) until a small delta (`< 450` B), `START_STATE` reason `1`/`2`, or `DRSP ABORT` indicates no remaining backlog.
- **Sleep (`0x53`, `2016` B/record):** 8-byte header (6-byte BCD UTC start time + signed 15-min timezone offset byte) followed by up to 250 × 8-byte `(uint32 LE elapsedSec, int32 LE signedStageCode)` Polar stage transitions and an 8-byte trailing sentinel, using signed Polar stage codes `-2` (`AWAKE`), `-3` (`REM`), `-5` (`LIGHT`), and `-6` (`DEEP`).
- **Nightly Recharge (`0x5A`, `55` B/record):** contains status/feedback byte codes (`[5]` recharge status `1..6`, `[6]` recharge feedback, `[7]` ANS status/feedback `1..5`, `[31]` sleep charge status/feedback `1..5`), IEEE-754 `float32 LE` ANS charge at `[8..11]` truncated toward zero to 1 decimal place to match the watch screen, overnight HR/HRV/breathing stats, sleep score & stage totals, and UTC sleep start/end clocks (`[48..51]`) shifted by timezone offset `[3]` so both `0x53` and `0x5A` associate with the local **wake-up date**.
- **Smart Alert Trace (`0x73`, `395` B/record):** fixed-stride trace entries carrying a 6-byte BCD UTC timestamp and timezone offset (`[6]`).

### 100-Slot Circular NOR-Flash Activity Log (`cat=28..32`)
- **`cat=28` (Session):** opens/closes the Activity Log transaction.
- **`cat=29` (Group Header, 1024 B = 4 × 256 B chunks):** contains active-low bitmaps (`bit == 0` means present) for up to **100 circular workout slots (`0..99`)** and transfer-finished markers (offset `525`).
- **`cat=30` (Workout Header, 256 B per slot):** located at flash address `4096 + slotBit * 256`. Contains UTC start timestamp, sport code (`header[69]`), summary metrics, and linked-list pointers (`firstLogDataAddress`, `firstLapDataAddress`, byte totals).
- **`cat=31` (Telemetry Blocks) & `cat=32` (Lap Blocks):** chains of **4096-byte NOR-flash blocks**; each block stores `enabledSize = u16LE(block, 2)`, `nextBlockAddress = u32LE(block, 7)` (`0xFFFFFFFF` terminates the chain), and payload at `block[16 ..< 16 + enabledSize]`.

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── jniLibs/arm64-v8a/libcrc_api.so          # Native Casio CRC library (arm64-v8a)
├── keepRules/rules.keep                     # ProGuard/R8 JNI keep rules for CalcCrcApi
└── java/
    ├── jp/co/casio/crc/                     # Exact JNI package required by libcrc_api.so
    │   ├── CalcCrcApi.kt                    # System.loadLibrary("crc_api") + external nCrc
    │   └── CrcCalculator.kt                 # Injectable CRC interface for JVM unit tests
    └── com/example/casiobortman/
        ├── CasioBortmanApp.kt               # App container & singletons
        ├── MainActivity.kt                  # Compose entry point
        ├── ble/                             # BLE GATT transport, manager, auto-pull & dump caches
        │   ├── AppIdStorage.kt
        │   ├── BleAutoPullPolicy.kt
        │   ├── BleAutoPullPrefs.kt
        │   ├── BleModels.kt
        │   ├── CasioBleManager.kt
        │   ├── CasioGattTransport.kt
        │   ├── LifelogDumpStorage.kt
        │   └── WorkoutDumpStorage.kt
        ├── protocol/                        # Pure-Kotlin binary codecs & telemetry decoders
        │   ├── ActivityLog3515Decoder.kt
        │   ├── ActivityLogProtocol.kt
        │   ├── AlarmCodec.kt
        │   ├── CasioUuids.kt
        │   ├── LifelogDecoder.kt
        │   ├── LifelogProtocol.kt
        │   ├── NotificationCodec.kt
        │   └── TimeSyncCodec.kt
        ├── notifications/                   # Android NotificationListenerService & filter
        │   ├── CasioNotificationListenerService.kt
        │   ├── NotificationFilter.kt
        │   └── NotificationForwardingPrefs.kt
        ├── sync/                            # Outbound HTTPS client & prefs for casio-mcp
        │   ├── CasioMcpSyncClient.kt
        │   └── CasioMcpSyncPrefs.kt
        └── ui/                              # Jetpack Compose screens, Canvas charts & EN/RU i18n
            ├── AppLanguage.kt
            ├── CasioBortmanScreen.kt
            ├── CasioViewModel.kt
            ├── DashboardCalendarNavigator.kt
            ├── DashboardTab.kt
            ├── PagerTab.kt
            ├── SyncTab.kt
            ├── WatchTab.kt
            ├── WorkoutDetailSheet.kt
            ├── ZoroUiComponents.kt
            └── theme/
```

---

## Build & Setup

### Requirements
- **Android device:** Android 13+ (`minSdk = 33`), `arm64-v8a` ABI (required by `libcrc_api.so`), with Bluetooth Low Energy.
- **Build environment:** JDK 11+, Android SDK (`compileSdk = 37`), Gradle Wrapper included.

### Build & Run Unit Tests
```bash
# Run all JVM unit tests (protocol codecs, decoders, notification filter, auto-pull policy, sync client, UI helpers)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Run tests and assemble APK together
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected device with:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Required Android Permissions
1. **Bluetooth Scan & Connect (`BLUETOOTH_SCAN` with `neverForLocation`, `BLUETOOTH_CONNECT`):** requested in-app on launch; no GPS/location permission is needed.
2. **Notification Listener Access (`BIND_NOTIFICATION_LISTENER_SERVICE`):** optional — only needed if you want automatic phone notification forwarding to the watch. Enable it in the **Pager** tab (opens Android's *Notification access* settings). Disable the official Casio Watches app's notification listener if installed to avoid duplicate watch alerts.
3. **Internet (`INTERNET`):** optional — only used when syncing to your self-hosted `casio-mcp` instance.

### Pairing with Your DW-H5600-1
1. Open CasioBortman and grant Bluetooth permissions.
2. Open the **Watch** tab -> tap **Pair / Scan** (put the DW-H5600-1 into pairing mode if connecting for the first time, or pick an already-bonded watch).
3. Once connected, you can immediately sync time, edit the 5 alarms, push custom MIP cards, or pull Lifelog and Workout dumps.

### Connecting to `casio-mcp` (Optional)
Deploy the companion server from [`MoshkaBortmanStar/casio-mcp`](https://github.com/MoshkaBortmanStar/casio-mcp), then configure it in the **Sync** tab:

1. **Server URL:** e.g. `https://your-casio-mcp-host.example.com/casio` (or `http://<lan-ip>:8080` on a private LAN/Tailscale network).
2. **Bearer Token:** paste the API token configured on your `casio-mcp` server (for example, `Authorization: Bearer <YOUR_CASIO_MCP_BEARER_TOKEN>`). Tokens are stored locally in private `SharedPreferences` and are never committed to source control.
3. Tap **Check Health** (`GET /api/v1/health`) to verify connectivity.
4. Enable **Auto-sync after BLE download** and **Auto-pull on app open** for completely hands-free sync (`POST /api/v1/sync/lifelog` and `POST /api/v1/sync/workouts`).

---

## Disclaimer

CasioBortman is an independent, community reverse-engineering project and is not affiliated with, endorsed by, or supported by CASIO COMPUTER CO., LTD. or Polar Electro Oy. All read operations on Lifelog and Activity Log flash memory are strictly non-destructive, but use at your own risk.
