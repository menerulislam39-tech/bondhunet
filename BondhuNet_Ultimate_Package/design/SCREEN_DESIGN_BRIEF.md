# BondhuNet — Screen-by-Screen Design Brief

## Brand
- Name: BondhuNet
- Tagline: Connect Without Internet.
- Visual tone: friendly, trustworthy, modern, premium and practical.
- Design system: Material 3, responsive Compose layouts, accessible controls.

## Color tokens
| Token | Hex |
|---|---|
| Primary | #6750A4 |
| Secondary | #03DAC6 |
| Dark background | #101114 |
| Dark surface | #1B1C20 |
| Light background | #F7F7FB |
| Success | #22C55E |
| Danger | #EF4444 |

## Navigation
Bottom bar: Home, Chats, Calls, Nearby, Tools.
Profile and Settings accessible from the top profile menu.

## Screen inventory and design intent
1. Splash — logo, wordmark and short offline-first tagline.
2. Onboarding — explain local-only communication and limitations.
3. Language Selection — Bengali and English.
4. Permissions Setup — explain nearby Wi-Fi, Bluetooth, camera, microphone, location and notification permissions as needed.
5. Create Profile — display name, avatar and local device identity.
6. QR Device Pairing — scan/show QR with clear verification.
7. Home Dashboard — network state, peer count, shortcuts and recent chats.
8. Chat List — search, unread count, pinned chats and connection status.
9. Individual Chat — message bubbles, attachments, voice note and delivery state.
10. Group Chat — members, group info, roles and messages.
11. New Group — select peers and configure group.
12. Contacts — locally known/paird contacts.
13. Nearby Devices — discovered peers with trust/pair action.
14. Hotspot Manager — create/join instructions and network status.
15. Wi-Fi Direct Manager — peer discovery and connection state.
16. Bluetooth Manager — nearby device discovery and pairing.
17. Connection Dashboard — active transport, signal/quality and diagnostics.
18. Mesh Visualization — peers and verified relay paths.
19. Voice Call — controls, duration and connection quality.
20. Video Call — video surfaces, camera controls and call actions.
21. Group Video Call — participant grid and controls.
22. Walkie-Talkie — large push-to-talk control and channel state.
23. Channel List — discover/join/manage channels.
24. File Transfer — transfer queue, progress, pause/resume.
25. Transfer History — completed/failed/cancelled transfers.
26. Location Map — downloaded map and explicit sharing controls.
27. Friend Radar — nearby peers and last known shared locations.
28. SOS Emergency — confirm, broadcast and cancel safely.
29. Emergency History — timestamped local SOS events.
30. Community Rooms — local groups and announcements.
31. Multiplayer Games — available local games and room joining.
32. Offline AI Assistant — on-device capability status and model management.
33. Notification Center — local alerts and events.
34. Privacy Settings — sharing and visibility controls.
35. Security Settings — PIN, biometrics and trusted devices.
36. Storage Management — media cache and local data usage.
37. Backup and Restore — encrypted local export/import.
38. Theme Customization — dark/light, accent and wallpaper.
39. Profile — local identity and QR contact card.
40. About BondhuNet — version, licenses and diagnostics.

## Reusable UI states
Every screen should define:
- Loading state
- Empty state
- Error state with actionable recovery
- Offline/disconnected state
- Permission-denied state
- Success confirmation
- Accessibility labels and touch targets

## Home dashboard layout
- Top app bar: logo, connection indicator, avatar
- Main card: verified local-network state and connected device count
- Quick actions: Message, Voice, Video, Walkie-Talkie, Nearby, SOS
- Recent conversations
- Active file transfers
- Bottom navigation

Never show "Connected" or "Offline Network Ready" until a real local connection has been verified.
