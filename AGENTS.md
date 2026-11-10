# Strict Development & Release Rules (Approach A)

## Core Constraints
1. **Local RAM is 1 GB**: NEVER run `gradle`, `./gradlew`, or Android SDK build commands locally. It causes an instant out-of-memory crash.
2. **Remote Runner handles builds & emulator**: All Gradle builds and the running Android emulator run on the remote runner.

## Strict Development Workflow
1. **NO GIT DURING DEVELOPMENT**:
   - NEVER commit or push to Git to test or preview changes.
   - Git is strictly for official releases and milestone tagging after explicit user approval.
2. **BATCH ALL CHANGES**:
   - Implement all requested fixes and features in full locally before testing. Never trigger a build/install cycle for individual 1-line or 2dp tweaks.
3. **DIRECT FILE SYNC TO RUNNER**:
   - Sync modified source files directly to the remote runner via the sync endpoint or script (bypassing GitHub commits entirely).
4. **VERIFY IN RUNNING EMULATOR**:
   - Verify changes on the running emulator via screenshots or the stream URL.
5. **SINGLE RELEASE COMMIT**:
   - Only when all requested changes are verified and the user explicitly says "release", create a single commit, push to the release branch, and push the release tag `vX.Y.Z` to trigger the GitHub Actions release workflow.
