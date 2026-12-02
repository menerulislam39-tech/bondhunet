# BondhuNet Fixed Design System

This file is the visual source of truth for every AI agent and every screen.

## Brand
- Name: BondhuNet
- Tagline: Connect Without Internet.
- Tone: friendly, secure, modern, uncluttered.

## Color tokens
- Primary: #6750A4
- Secondary: #03DAC6
- Dark background: #101114
- Dark surface: #1B1C20
- Light background: #F7F7FB
- Success: #22C55E
- Danger: #EF4444
- Warning: #F59E0B

## Typography
Use Material 3 typography roles from one central theme. Do not define per-screen font styles independently. Respect system font scaling.

## Spacing
Use 4, 8, 12, 16, 20, 24 and 32 dp tokens. No arbitrary per-screen spacing unless documented.

## Components
Use shared components for app bars, bottom navigation, buttons, cards, text fields, chat bubbles, device rows, status chips, dialogs, empty/loading/error states, transfer progress and call controls.

## Navigation
Bottom bar: Home | Chats | Calls | Nearby | Tools.
Profile and Settings from top profile menu.

## Rules
- Same colors, typography, shapes, icons and component behavior on all screens.
- Dark and Light modes must both be supported.
- Use accessible contrast and touch targets.
- Use actual app state; never fake a network-connected badge.
- Every screen must specify loading, empty, error, offline and permission-denied states.
- Use the 40-screen inventory in the Universal Master Prompt.
