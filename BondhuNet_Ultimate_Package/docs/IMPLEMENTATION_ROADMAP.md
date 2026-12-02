# BondhuNet — Implementation Roadmap

## Phase 0 — Repository audit
- Inspect existing project, modules, Gradle, SDK targets and dependencies.
- Identify implemented, partial, broken and missing features.
- Build current baseline before changing code.
- Produce a risk and compatibility report.

## Phase 1 — Reliable local connection
- Implement local-only hotspot / join-hotspot flow where Android allows.
- Add Wi-Fi Direct and Bluetooth discovery.
- Add QR pairing, peer identity and local discovery.
- Verify TCP data transfer between two physical devices with internet disabled.

## Phase 2 — Core messaging and files
- Room-backed message storage and offline queue.
- Reliable delivery, de-duplication and reconnect behavior.
- Images, videos and resumable file transfers.
- Test interrupted transfers and app restarts.

## Phase 3 — Voice and video
- Local signaling and media transport.
- One-to-one voice and video first.
- Add group calling only after stable one-to-one calling.
- Test on different Android manufacturers and Wi-Fi conditions.

## Phase 4 — Mesh and walkie-talkie
- Push-to-talk channels.
- Relay routing, hop limits, duplicate suppression and peer availability.
- Battery-aware forwarding and topology diagnostics.

## Phase 5 — Safety, location and community
- Local SOS and privacy-controlled location sharing.
- Offline maps based on downloaded map data.
- Community rooms, polls and optional local games.

## Phase 6 — Security and release readiness
- Threat model, key management and encrypted storage.
- Automated tests, accessibility, performance and battery tests.
- APK build, install guide, release notes and known limitations.

## Acceptance rule
A feature is not complete because a screen exists. Mark it complete only after implementation and repeatable tests on physical devices. Use PASS / FAIL / PARTIAL / NOT IMPLEMENTED.
