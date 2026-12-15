# Android debug CI plan (2026-12-15)

## Current state and baseline
- Branch: `very-not-stable-dev`
- Baseline commit: `04aed8b9644a87d61a614a412623046f3cb7d781`
- `.github/workflows/build-debug.yml` already builds the arm64 native binary and debug APK, but only supports manual dispatch.
- The release workflow targets `main`; it is not the debug build path for this development branch.

## Goals and constraints
- Run the existing debug build automatically when code is pushed to `very-not-stable-dev`.
- Preserve manual `workflow_dispatch`.
- Publish the debug APK as the `ghostlock-debug` artifact.
- Do not change compiler versions, ONDK version, Rust toolchain, build tasks, signing, or application behavior.
- This batch does not implement boot-time UI launch. Android restricts background activity launches; use a user-mediated notification unless a supported privileged launch path is established. The exploit must never run automatically.

## Change list
- `.github/workflows/build-debug.yml` → add a push trigger for `very-not-stable-dev`, ignoring Markdown-only changes → run CI on development commits without duplicating the existing workflow.
- This plan → record scope and verification before the workflow change.

## Data-flow/control-flow differences
- Before: a developer must manually dispatch the debug workflow.
- After: a push to `very-not-stable-dev` starts the same existing build; Markdown-only pushes do not.
- Build remains: ONDK/NDK setup → native arm64 binary → Gradle debug APK → uploaded artifact.
- No change to runtime, startup, or exploit execution.

## Compatibility and rollback
- Existing manual dispatch remains available.
- Revert the workflow trigger change to return to manual-only behavior.

## Verification matrix
| Check | Expected result |
|---|---|
| Push a non-Markdown commit to `very-not-stable-dev` | GitHub Actions starts `build-debug` |
| `Build Ghostlock binary` | exits 0 |
| `Build Debug APK` | exits 0 and produces arm64 APK |
| `upload-artifact` | publishes `ghostlock-debug` |
| Markdown-only push | does not start this workflow |

## Explicit preservation
- `main` and the release workflow remain unchanged.
- Native exploit code, profiles, Kotlin UI, manifest, and startup behavior remain unchanged.
- The explicit user action `onRun()` remains the only way to execute the exploit.

## Progress
- [x] Explore current workflow and build configuration
- [x] Design and document the CI trigger change
- [ ] Commit workflow trigger
- [ ] Verify GitHub Actions run and APK artifact
