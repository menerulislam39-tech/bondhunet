# BondhuNet

**Offline Messenger • Live GPS • Mesh Network • SOS Safety — Bangla + English**

BondhuNet is a smartphone-only, offline-first communication and safety app
for Android. Friends chat, share live location, find each other on a radar,
talk push-to-talk, and send SOS alerts — **without internet, without
external walkie-talkie hardware, without a server.**

> **Honest limits (read first):** local features work only while phones are
> within real Wi-Fi Direct / hotspot range. The app never shows a fake
> "connected" state, never fakes GPS, and never fakes a video call. Video
> calling needs two physical phones on the same local Wi-Fi or hotspot.

## Features

| Module | What it does |
|---|---|
| Offline Messenger | Private + group chat, text/image/video/file/voice, reply/forward/edit/delete, delivery & read ticks, offline queue + auto-sync, search |
| Live Location | Real-time GPS, group map (offline Canvas map), per-member markers, distance, battery, last-update time, last known location |
| Admin distance alert | Per-group distance thresholds, separation alerts, geofence enter/exit, return-to-group, alert history |
| Wireless network | Wi-Fi Direct discovery/connect, BLE discovery, multi-hop mesh relay (TCP, TTL-limited), auto-reconnect, honest connection status |
| Bengali voice direction | TTS announcements in Bangla + English: right/left/ahead/behind/too far, Wi-Fi lost, reconnected, SOS sent |
| Sound & vibration | Toggles for sound, vibration, Bangla voice, English voice. Rule: at least one of Sound/Vibration stays ON |
| SOS | One-tap SOS: torch blink, alarm, SOS vibration pattern, mesh broadcast with last known GPS, cancel, history |
| Walkie-talkie & calls | Push-to-talk (PCM over local TCP), 1-1 voice call, local video call (CameraX + JPEG frames over socket) |
| Admin dashboard | Group CRUD, member add/remove, make admin, distance thresholds, announcements, QR invite codes |
| Security & privacy | AES-256-GCM message encryption at rest, PIN + fingerprint lock, block list, location privacy, encrypted key storage |
| Extras | Friend radar, nearby friends, battery-low + offline alerts, dark/light mode, backup export |

## Bilingual

Every UI string lives in `app/src/main/res/values/strings.xml` (English)
and `app/src/main/res/values-bn/strings.xml` (Bangla). Switch language in
Settings → Language; it applies at runtime. Voice announcements use the
same strings via TextToSpeech (`bn` locale with fallback).

## Offline vs online

| Feature | Needs internet? |
|---|---|
| Messaging, files, voice messages, PTT, voice/video calls | **No** — local Wi-Fi Direct / hotspot only |
| Live map, radar, distance alerts, SOS broadcast | **No** — GPS + local mesh only |
| Nothing in this app | — (there is no server, no account, no cloud) |

## Architecture

```
app/src/main/java/com/bondhunet/app/
├── MainActivity.kt            # entry point, locale, PIN lock gate
├── BondhuNetApp.kt            # owns all singletons, routes mesh frames
├── data/                      # Room (AppDatabase, entities, DAOs), CryptoManager (AES-256-GCM),
│                              # AppPreferences, BondhuRepository
├── network/                   # MeshService (TCP server + relay), MeshProtocol (JSON frames),
│                              # WifiDirectManager, BleDiscovery, PttVoice, VideoCall
├── location/                  # LocationTracker (FusedLocation + compass), GeoMath,
│                              # LocationForegroundService
├── sos/                       # SosManager (torch blink, alarm, vibration, broadcast)
├── voice/                     # VoiceAnnouncer (TTS, bn + en)
├── admin/                     # QrInvite (ZXing)
├── security/                  # PinLockManager, BiometricHelper, PermissionHelper
└── ui/                        # theme (dark default #0B0F14, violet/green/red),
                               # navigation (10 destinations + chat), screens, components
```

## Build

Requirements: Android Studio Hedgehog or newer, JDK 17, Android SDK 34.

```bash
git clone https://github.com/menerulislam39-tech/bondhunet.git
cd bondhunet
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

**GitHub Actions:** every push to `main` (and every PR) builds the debug
APK automatically — download it from the workflow run's **BondhuNet-APK**
artifact. No local SDK needed for that path.

## Install on a phone

1. Download the APK (from GitHub Actions artifact, or build it yourself).
2. On the phone: Settings → allow "Install unknown apps" for your browser/files app.
3. Open the APK and install. Grant Location, Nearby devices, Microphone
   and Camera when asked — offline discovery and calls need them.
4. Do the same on a second phone. On both phones open **Network** →
   **Start discovery**, connect to each other, and you can chat, call and
   see each other on the map — no internet needed.

## Testing notes

- Test video calling with **two or more physical Android phones** on the
  same local Wi-Fi/hotspot. Emulators cannot do Wi-Fi Direct.
- Mesh relay range is real Wi-Fi Direct range (tens of meters, walls
  matter). The app shows the real connection state; a third phone between
  two far phones can relay text/location.
- Location sharing needs GPS on and location permission granted; it runs
  as a foreground service with a visible notification.

## Permissions used

Location (fine/coarse, for GPS + Wi-Fi Direct discovery), Nearby Wi-Fi
devices, Bluetooth scan/connect/advertise, Microphone, Camera, Flashlight,
Notifications, Foreground services (location / connected device /
microphone / camera), Vibration, Media read. No internet permission is
used for any feature — `INTERNET` is declared only because the local
sockets need the network stack.

## Version

1.0 (versionCode 1) — minSdk 24, targetSdk 34, compileSdk 34.
Kotlin 2.0.20, AGP 8.5.2, Compose BOM 2024.09.00, Room 2.6.1.
