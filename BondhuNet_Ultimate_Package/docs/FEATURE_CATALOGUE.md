# BondhuNet — Feature Catalogue

## Core communication
- One-to-one and group text chat
- Voice messages
- Image, video, document and folder sharing
- Message reply, forward, edit, delete, pin and reactions
- Read/delivery receipts, typing indicators and search
- Offline queue and reconnect synchronization

## Calls and voice
- One-to-one voice and video calls
- Group voice and video calls
- Local call signaling
- Camera switching, mute, speaker and quality controls
- Push-to-talk walkie-talkie and voice channels

## Local connectivity
- Wi-Fi hotspot / local-only hotspot
- Wi-Fi Direct
- Bluetooth discovery
- QR pairing
- Nearby device discovery
- Local TCP/IP communication
- Auto reconnect and diagnostics
- Multi-hop mesh relay where supported

## Location and safety
- GPS sharing, nearby radar and distance display
- Downloaded offline maps
- SOS broadcast to locally connected peers
- Emergency groups, alarm, flashlight and vibration
- Location privacy and expiring shares

## Community and extras
- Offline community rooms and announcements
- Polls, local status and QR contact cards
- Offline multiplayer games
- Optional on-device speech-to-text, text-to-speech and translation

## Privacy
- End-to-end encryption and secure key exchange
- Android Keystore
- PIN/fingerprint lock
- Encrypted local storage and backups
- Block list and privacy controls

## Important engineering caveats
- A hotspot creates a local network; it does not itself implement messaging or calls.
- Both devices can have mobile data and internet disabled while remaining connected to the hotspot's local Wi-Fi.
- Video calling requires local signaling, media transport, camera/microphone permissions and real-device testing.
- Wi-Fi Direct, Bluetooth and hotspot capabilities differ across Android versions and manufacturers.
- Mesh relay needs explicit routing, peer identity, message de-duplication, hop limits and battery-aware forwarding.
- SOS and location sharing only reach peers reachable on the local network; they are not a substitute for emergency services.
