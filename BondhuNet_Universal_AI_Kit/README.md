# BondhuNet Universal AI Kit

This package is a portable prompt and specification kit for developing the existing BondhuNet Android project with different AI coding agents.

## Files
- `prompts/UNIVERSAL_MASTER_PROMPT.md` — main instructions to give to your AI coding agent.
- `design/FIXED_DESIGN_SYSTEM.md` — fixed visual rules for consistent UI across agents.
- `quality/QA_BUG_PREVENTION_CHECKLIST.md` — build, test and real-device quality gates.

## How to use
1. Open or clone the existing repository: https://github.com/menerulislam39-tech/bondhunet.git
2. Open the project folder in your chosen coding agent.
3. Give the agent all three files, or paste the Universal Master Prompt and attach the other two specifications.
4. Tell it to perform Phase 0 repository audit first. Do not ask it to generate everything in one response.
5. Approve the plan, then ask it to complete one phase at a time.
6. Build and test on at least two physical Android phones with mobile data and internet disabled.

## Important
This kit cannot guarantee identical output from every AI or zero bugs. Different agents may have different tool access and context limits. The fixed design system and acceptance tests reduce variation. Real offline networking, voice/video calling and Android background behavior must be tested on actual devices.

This is a prompt/specification kit, not an APK and not the GitHub source code.


Included: offline friend presence (local online/reachable state, last-seen, typing indicators, privacy controls, heartbeat/timeout behavior, and acceptance tests). Presence is local-network scoped, not global internet presence.
