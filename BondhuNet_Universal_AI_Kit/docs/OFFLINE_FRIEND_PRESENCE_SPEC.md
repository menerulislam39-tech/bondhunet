# BondhuNet — Offline Friend Presence Specification

## Meaning of online
Online means a trusted device is reachable over the current local Wi-Fi, hotspot, Wi-Fi Direct, or a valid mesh route. It does not mean connected to the internet.

## Presence states
- `UNKNOWN`: no reliable current evidence.
- `NETWORK_REACHABLE`: authenticated local peer session/heartbeat is valid.
- `APP_ACTIVE`: peer reports foreground interaction in a live session.
- `APP_IDLE`: peer is reachable but not actively interacting.
- `UNREACHABLE`: session ended or heartbeat timeout elapsed.

The UI may display Online, Active, Away, Offline, or Last seen, but must not overstate what the device knows.

## Protocol guidance
- Authenticate peer identity before accepting presence updates.
- Start lightweight heartbeats only for trusted peers on a live local path.
- Initial tuning target: 15-second heartbeat and 45-second timeout; make configurable and validate under real Android background restrictions.
- On timeout, disconnect, Wi-Fi change, force-stop, or lost mesh route, mark the peer unreachable conservatively.
- Persist a local last-observed timestamp; do not fabricate exact times when clocks differ.

## Privacy
Provide controls for online status, last seen, typing indicators, and invisible mode. Do not broadcast hidden presence. Typing/recording/in-call signals are temporary and expire on disconnect.

## Hard limitations
No internet/cloud service means no universal presence across separated networks. If two phones cannot reach each other locally or through a mesh relay, live status cannot be known. Android background execution, battery saver, manufacturer restrictions, and force-stop can delay updates.

## Required tests
Test at least two physical Android phones with mobile data and internet disabled on the same hotspot; disconnect/reconnect; app background/force-stop; battery saver; hidden status; and stale-indicator expiry.
