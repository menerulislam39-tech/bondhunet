# BondhuNet QA and Bug Prevention Checklist

## Before coding
- [ ] Audit current repository and build baseline.
- [ ] Record SDK/toolchain/dependency versions.
- [ ] Confirm existing behavior before refactoring.
- [ ] Agree on architecture and design tokens.

## For every feature
- [ ] User story and acceptance criteria exist.
- [ ] Loading, empty, error and offline states exist.
- [ ] Permission denial is handled.
- [ ] State survives configuration changes/process recreation where required.
- [ ] No fake data or fake success state in production.
- [ ] Unit tests cover business logic.
- [ ] Integration/UI tests cover key flows.
- [ ] Gradle build succeeds.
- [ ] Documentation and feature matrix updated.

## Offline network tests
- [ ] Both phones have mobile data off.
- [ ] Neither phone has internet access.
- [ ] Local Wi-Fi/hotspot connection is verified.
- [ ] Peers authenticate before exchanging private data.
- [ ] Text delivery and duplicate suppression work.
- [ ] File integrity is verified.
- [ ] Disconnect/reconnect behavior works.
- [ ] App restart restores pending messages.
- [ ] Background restrictions are tested on real devices.

## Calling tests
- [ ] Local signaling works without cloud service.
- [ ] Camera/microphone permission denial is handled.
- [ ] Call setup, hangup and reconnect work.
- [ ] Audio route and camera switch work.
- [ ] Poor network conditions are handled.
- [ ] Group calls are not advertised until tested.

## Release gate
- [ ] Lint/format checks pass.
- [ ] Unit tests pass.
- [ ] UI/integration tests pass where configured.
- [ ] Debug/release build succeeds as applicable.
- [ ] No secrets or signing keys are committed.
- [ ] Known limitations are documented.
- [ ] APK is only shared if actually generated and verified.

## Status vocabulary
PASS = implemented and test passed.
FAIL = test failed.
PARTIAL = some behavior works, known gaps remain.
NOT IMPLEMENTED = not built.
NOT TESTED = no reliable test evidence.
