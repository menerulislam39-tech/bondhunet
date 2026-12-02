# BONDHUNET — ULTIMATE OFFLINE COMMUNICATION ECOSYSTEM
## Master Development Prompt

Act as a senior Android architect, Kotlin developer, UI/UX designer, networking engineer, security engineer, and QA specialist.

Upgrade the existing GitHub project:
https://github.com/menerulislam39-tech/bondhunet.git

Build a production-quality Android application named **BondhuNet**.
Tagline: **Connect Without Internet.**

## 1. Core mission
Build a fully offline-first communication application. Two or more Android smartphones must communicate without mobile data or internet access.

Supported local communication methods:
- Wi-Fi Hotspot / Android Local-only Hotspot
- Wi-Fi Direct
- Bluetooth Low Energy discovery
- Local Wi-Fi TCP/IP networking
- Multi-hop Mesh Relay where technically supported

Internet must not be required for local communication. Do not claim that every transport automatically supports every feature. Implement and test the actual networking architecture.

## 2. Complete messaging system
- One-to-one and group messaging
- Text, voice messages, images, videos, documents and large files
- Message reactions, reply, forward, edit, delete and pin
- Message search, history, read/delivery receipts and typing indicators
- Offline message queue and automatic synchronization
- Disappearing messages, local notifications and private conversations
- Local backup and restore

## 3. Advanced calling
- One-to-one voice and video calls
- Group voice and video calls
- Incoming/outgoing call screens and call history
- Speaker, microphone mute, camera switching and quality controls
- Connection quality indicators, reconnection and call duration
- Local signaling, session negotiation and connection management
- Use WebRTC or another suitable local-media transport where appropriate
- Do not require cloud signaling, internet STUN or TURN for local calls

## 4. Walkie-talkie
- Push-to-talk
- Public/private voice channels
- Group channels, channel discovery and membership
- Voice transmission indicators and emergency broadcast

## 5. Offline networking engine
- Create/join hotspot
- Local-only Wi-Fi network
- Wi-Fi Direct and Bluetooth discovery
- QR-based pairing
- Automatic device discovery and local IP discovery
- TCP socket communication
- Secure device pairing
- Connection recovery and diagnostics
- Multi-device support, message routing and multi-hop relay
- Mesh topology visualization
- Fallback connection strategies
- Respect Android OS restrictions; do not assume an app can silently enable another device's hotspot

## 6. File sharing
- Nearby sharing, multi-select and folder transfer
- Large file support, progress, pause/resume and cancellation
- File integrity verification, transfer history and storage management

## 7. Location and maps
- GPS location sharing, friend location and nearby radar
- Distance, privacy controls and expiring location shares
- Offline maps using downloaded map data
- Saved places, group location and emergency location broadcast
- Never depend on online map tiles for offline navigation

## 8. Emergency and safety
- SOS button and local SOS broadcast
- Emergency groups and contact list
- Alarm, flashlight signal and vibration
- GPS location attached to SOS
- Emergency history and cancel action
- Clearly explain that local SOS only reaches devices connected through the available local network

## 9. Offline AI and smart features
Optional on-device features:
- Offline speech-to-text and text-to-speech
- Bengali voice announcements
- Bengali-English translation
- Local chat assistant, smart search and voice commands
- Models must be optional downloads or bundled assets; no remote AI API requirement

## 10. Social and community
- Offline community rooms and announcement channels
- Private group rooms and local friend discovery
- QR profile sharing and digital contact cards
- Polls, local status and community administration

## 11. Offline multiplayer games
Optional lightweight games:
- Tic-Tac-Toe, Chess, Ludo, Quiz Battle and Word Challenge
- Synchronize multiplayer state over the local network

## 12. Security and privacy
- End-to-end encryption
- AES-256-GCM where appropriate
- Secure key exchange and Android Keystore
- Device identity and authenticated pairing
- PIN and fingerprint lock
- Private groups, secure file transfer and encrypted database
- Blocked contacts, privacy controls, local data deletion and secure backup
- Never store cryptographic keys in plaintext

## 13. UI/UX design system
Use a premium, modern Material 3 interface:
- Rounded cards, smooth transitions and subtle gradients
- Clean icons, consistent spacing and typography
- Responsive layouts, accessibility and large-font support
- Dark mode and light mode
- Custom accent colors and chat wallpapers

Suggested palette:
- Primary: #6750A4
- Secondary: #03DAC6
- Dark background: #101114
- Dark surface: #1B1C20
- Light background: #F7F7FB
- Success: #22C55E
- Danger: #EF4444

## 14. Required screens
1. Splash Screen
2. Onboarding
3. Language Selection
4. Permissions Setup
5. Create Profile
6. QR Device Pairing
7. Home Dashboard
8. Chat List
9. Individual Chat
10. Group Chat
11. New Group Creation
12. Contacts
13. Nearby Devices
14. Hotspot Manager
15. Wi-Fi Direct Manager
16. Bluetooth Manager
17. Connection Dashboard
18. Mesh Network Visualization
19. Voice Call
20. Video Call
21. Group Video Call
22. Walkie-Talkie
23. Channel List
24. File Transfer
25. Transfer History
26. Location Map
27. Friend Radar
28. SOS Emergency
29. Emergency History
30. Community Rooms
31. Multiplayer Games
32. Offline AI Assistant
33. Notification Center
34. Privacy Settings
35. Security Settings
36. Storage Management
37. Backup and Restore
38. Theme Customization
39. Profile
40. About BondhuNet

Every screen must include working navigation and appropriate loading, empty, error and offline states.

## 15. Home dashboard
Show:
- BondhuNet logo and user profile
- Network status and verified connection state
- Connected device count
- Quick message, voice call, video call and walkie-talkie actions
- Nearby devices, SOS shortcut and recent conversations
- File transfer status

Connection card label: **OFFLINE NETWORK READY**
Only show this when the local network is actually verified.

## 16. Navigation
Bottom navigation:
**Home | Chats | Calls | Nearby | Tools**
Profile and Settings from the top profile menu.

## 17. Technical architecture
Preferred technologies:
- Kotlin, Jetpack Compose and Material 3
- Room, Coroutines and Flow
- Hilt
- CameraX
- WebRTC for local media calls
- TCP/UDP where appropriate
- Android Wi-Fi and Bluetooth APIs
- Android Keystore

Suggested modules:
- app
- core
- core-ui
- core-network
- core-database
- feature-chat
- feature-calls
- feature-video
- feature-walkie-talkie
- feature-nearby
- feature-files
- feature-location
- feature-sos
- feature-community
- feature-security
- feature-settings

Adapt the architecture to the existing repository; do not blindly replace it.

## 18. Performance and compatibility
- Support Android 7.0+ where practical, subject to API availability
- Respect Android version-specific restrictions and permissions
- Minimize battery and memory usage
- Handle background restrictions, disconnections and duplicate messages
- Support database migrations and crash recovery
- Provide accessibility support and graceful permission denial

## 19. Physical-device testing
Test on at least two real Android phones:
1. Disable mobile data on both devices
2. Ensure neither device has internet access
3. Phone A creates a hotspot
4. Phone B joins it
5. Discover and pair both devices
6. Exchange text messages
7. Transfer images and videos
8. Test voice messages
9. Test voice calls
10. Test video calls
11. Interrupt and restore the connection
12. Test Bluetooth discovery
13. Test Wi-Fi Direct pairing
14. Test group communication
15. Test encryption and unauthorized access

Report each feature as PASS, FAIL, PARTIAL or NOT IMPLEMENTED.

## 20. Development rules
- Audit the entire existing GitHub project first
- Preserve working functionality
- Do not create fake UI buttons or simulated connectivity
- Never claim an offline feature works without testing
- Do not introduce mandatory cloud services
- Do not require internet for local messaging or local calls
- Handle permissions and Android restrictions correctly
- Keep code maintainable and add automated tests
- Build and verify the APK

## 21. Deliverables
1. Updated complete Android source code
2. Redesigned UI screens
3. Local networking engine
4. Offline messaging
5. Offline voice/video calling where supported
6. Security implementation
7. Database and migrations
8. Unit and integration tests
9. README documentation
10. Android APK
11. Installation instructions
12. Feature completion report
13. Known limitations and compatibility report

## Final instruction
Work incrementally. Do not generate the entire application in one unverified step. First audit the repository, then provide an implementation plan. Implement features in phases, build frequently, test on physical devices and report actual results.

Ultimate goal: a reliable, secure and feature-rich offline communication ecosystem that works without mobile data or internet.
