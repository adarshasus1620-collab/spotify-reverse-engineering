# AGENTS.md — PrivateMusic

## 1. Project identity

PrivateMusic is an independently developed, privacy-first Android
music application with a separate educational reverse-engineering
research workstream.

The product aims to provide a premium-quality, customizable music
experience through original Kotlin code, modern Android architecture
and authorized music sources.

Preserve existing implementation, user work and Git history.

Never restart the project from scratch without explicit approval.

## 2. Project environment

- Repository: C:\cyber_security_projects\spotify
- Android project: android-app/
- GitHub: https://github.com/adarshasus1620-collab/spotify-reverse-engineering
- Primary branch: main
- Android package: com.tgknight.privatemusic
- Application name: PrivateMusic
- Operating system: Windows 11
- Host memory: 16 GB
- Language: Kotlin
- UI: Jetpack Compose and Material 3
- Gradle wrapper baseline: 9.6.0
- Android Gradle Plugin baseline: 9.5.3
- Minimum Android SDK: 24
- Initial target and compile SDK: 37
- Testing: Physical Android device

Read the current Gradle configuration before relying on version
numbers. Update this document when approved environment changes
become permanent.

The original Android application baseline is commit 395fd1f.

## 3. Product requirements

Maintain and track the following requirements.

### Architecture and privacy

- No compulsory application login or registration.
- No centralized application backend.
- No SQL or NoSQL application database.
- Use application-private local JSON and DataStore persistence.
- No analytics, telemetry or built-in advertising.
- Local-first behavior.
- Minimal Android permissions.
- Secure sensitive information using appropriate platform facilities.
- Optional encrypted peer-to-peer synchronization.
- Modular, extensible and independently testable components.

### Music functionality

- Home.
- Search.
- Music library.
- Local and authorized music sources.
- Playlist creation, editing, deletion and ordering.
- Playback queue.
- Now-playing screen.
- Mini-player.
- Media3 audio playback.
- Background playback.
- Media notifications.
- Lock-screen controls.
- Play, pause, previous, next and seeking.
- Shuffle and repeat.
- Persistent favorites.
- Persistent listening history.
- Equalizer and audio customization.
- On-device recommendations.
- Extensible authorized music-source adapters.
- Authorized offline playback where supported.

### Appearance and accessibility

- Original premium visual identity.
- Spotify-inspired usability and familiar music-player interactions.
- Pure-black OLED theme.
- Dark, light and system themes.
- Custom accent colors.
- Customizable player appearance.
- Smooth transitions and animations.
- Responsive layouts.
- Accessible controls.
- Consistent typography and spacing.
- Support for font scaling and screen readers.

### Privacy and filtering

- Independent request filtering for supported network clients.
- Domain and request rules.
- Tracker filtering.
- Supported EasyList and EasyPrivacy syntax.
- Custom user rules.
- User-controlled allowlists.
- Local aggregate privacy statistics.
- Privacy dashboard.
- Controlled automated filtering tests.
- Efficient memory, CPU and battery usage.
- Documented compatibility and limitations.

Never silently remove agreed requirements.

If a target cannot be completed within the schedule, document the
remaining work, reason and revised estimate.

## 4. Development priorities

The initial development target is three weeks.

Treat the schedule as a planning target, not a guarantee.

Prioritize work in this order unless the user changes priorities.

1. Preserve and independently validate existing work.
2. Correct application bugs and persistence weaknesses.
3. Establish reliable local music playback.
4. Implement Media3 background playback and media controls.
5. Complete library, queue, favorites and listening history.
6. Improve accessibility, appearance and performance.
7. Implement the independent privacy filtering engine.
8. Implement authorized provider integration and recommendations.
9. Develop optional encrypted peer-to-peer synchronization.
10. Perform release hardening and comprehensive validation.

Research may progress independently of Android implementation.

Validate each implementation milestone before proceeding.

## 5. Application architecture

Continue the existing single-activity Compose application.

Prefer package-level modularity until separate Gradle modules provide
a demonstrated benefit.

Maintain clear responsibilities.

- core/model: Shared application models.
- core/designsystem: Themes and reusable design components.
- core/navigation: Destination definitions and navigation contracts.
- core/storage: Local persistence infrastructure.
- core/network: Authorized network abstractions.
- core/privacy: Filtering policies and privacy components.
- domain: Business rules and repository contracts.
- data: Concrete repositories and music sources.
- playback: Media3 player, service and controller implementations.
- feature: Screen-specific UI and presentation state.
- di: Lightweight application dependency construction.

Use these packages as functionality is implemented.

Do not create empty infrastructure solely to satisfy a directory plan.

Prefer unidirectional data flow.

Use immutable state, Kotlin coroutines, StateFlow and appropriate
lifecycle-aware state collection.

Keep business logic and storage operations outside composables.

Keep repository interfaces independently testable.

Use manual dependency injection where sufficient.

Avoid introducing dependency injection frameworks or additional
architecture libraries without a demonstrated need and approval.

Keep state transformations pure.

Avoid performing storage or network operations inside retryable
state update transformations.

Avoid global mutable application state.

## 6. Playback architecture

Use Android Media3 for actual playback after dependency approval.

The playback service owns the player, media session and authoritative
playback state.

UI components observe and control playback through appropriate
controller abstractions.

Avoid creating competing player instances.

Support audio focus, interruptions, output-device changes, playback
errors and lifecycle transitions.

Synchronize the mini-player, full player, queue, notifications and
lock-screen controls.

Represent music sources through stable identifiers and resolvable,
authorized playback locations.

Distinguish sample catalog data from playable media.

Never present simulated playback as real playback.

Prefer user-authorized file selection and narrowly scoped access
when implementing local media import.

## 7. Persistence

Use application-private storage.

Prefer DataStore for small preferences and settings.

Prefer versioned JSON for playlists, favorites, local catalog
metadata, history and queue snapshots where appropriate.

Do not introduce Room, SQLite, SQL, NoSQL, Firebase, PostgreSQL
or a centralized application database.

Use recoverable atomic storage operations.

Preserve existing user data when evolving a file format.

Provide explicit schema versions and migrations.

Handle missing files, malformed content, interrupted writes,
unavailable storage and I/O failures.

Never silently destroy damaged user data during recovery.

Serialize conflicting mutations through shared repository instances.

Avoid blocking the main thread.

Bound or segment growing listening-history data.

Avoid excessive playback-position writes.

Use Android Keystore-backed protection for credentials,
synchronization secrets and other sensitive authentication material.

Never store authentication secrets in ordinary plaintext JSON or
unencrypted preferences.

## 8. Privacy and security

Collect and retain only information needed for product functionality.

Do not add advertising, analytics, telemetry or unnecessary
third-party SDKs.

Request Android permissions only when required by an implemented
feature.

Document the purpose of every sensitive permission.

Review merged manifests for both debug and release configurations.

Keep private application data excluded from unintended backup and
device transfer.

Validate actual backup behavior before making absolute user-facing
privacy claims.

Never log credentials, authentication tokens, private media
locations, full sensitive URLs or private research content.

Use secure transport for supported external requests.

Evaluate request destinations and redirects through the appropriate
privacy policy.

Keep privacy statistics local and minimize retained request data.

Do not expose research services or application development services
unnecessarily.

Never disable sandbox protections.

Do not modify unrelated projects or system configuration.

## 9. External music providers

Use modular provider adapters.

Respect authentication, authorization, playback entitlements,
licensing requirements and DRM.

Use authorized interfaces and user-permitted media sources.

Do not promise unrestricted access to external music catalogs.

Do not promise guaranteed removal of provider-delivered audio
advertisements.

Do not implement access-control, subscription or DRM bypasses.

Never include real provider credentials in source code, tests,
documentation, examples or Git history.

Represent unavailable provider functionality honestly.

Keep local playback usable without provider registration.

## 10. Independent privacy filtering engine

Keep the privacy engine separate from playback and provider-specific
business logic.

Support filtering only for application requests under authorized
application control.

Provide clear request decisions and understandable reasons.

Support user rules, allowlists, domain policies and compatible
filter-list rules incrementally.

Define deterministic precedence between user preferences and
filtering rules.

Document supported syntax and unsupported behavior.

Respect filter-list distribution licenses.

Validate downloaded rule content before activation.

Preserve the last working rules when an update fails.

Use controlled test fixtures and synthetic domains.

Test expected blocking, legitimate requests, allowlist behavior,
malformed rules, redirects and performance.

Avoid expensive full-list matching for every request.

Do not interfere with authentication, playback entitlements or DRM.

## 11. Reverse-engineering research

Maintain a separate educational research workstream.

The reported research environment is a Kali Linux virtual machine
with 8 GB RAM and the following tools.

- REA 7.1.0
- Ghidra 12.2
- JADX MCP 0.8.0

Do not assume that these tools are accessible from Windows.

Verify research tool availability before claiming any research
results.

Permitted research areas include authorized study of:

- Android application architecture.
- APK structure.
- Static analysis.
- Kotlin and Java architecture.
- Native ELF libraries.
- JNI bindings.
- Media playback architecture.
- Permitted dynamic analysis.
- Permitted network observations.
- Security and privacy observations.
- Technical documentation and diagrams.

Keep proprietary research artifacts private and isolated.

Never commit or upload:

- Original proprietary APKs.
- Decompiled proprietary source code.
- Private captures.
- Raw research dumps.
- Credentials or authentication material.
- Sensitive research artifacts.
- Proprietary assets extracted from third-party applications.

Do not copy proprietary implementation code into PrivateMusic.

Use independently authored implementations.

Transfer only reviewed and sanitized architectural observations
into project documentation.

Keep research scope authorized and documented.

Record evidence, assumptions, limitations and confidence separately.

Use isolated, authenticated research-tool connections when direct
integration is explicitly authorized.

## 12. Coding standards

Follow Kotlin official coding conventions.

Use descriptive names and focused functions.

Prefer immutable data classes and sealed types for well-defined
application state.

Keep public APIs small and explicit.

Avoid unnecessary abstraction and premature optimization.

Use the existing version catalog for dependency management.

Avoid hardcoded user-visible strings.

Use Android string resources where appropriate.

Use consistent Material 3 design tokens.

Provide meaningful accessibility labels and adequate touch targets.

Support compact screens, landscape orientation and large fonts.

Use lazy containers for potentially large collections.

Handle empty, loading, unavailable and error states explicitly.

Avoid swallowing exceptions.

Preserve coroutine cancellation behavior.

Avoid exposing raw internal exception details to users.

Keep sample data and development-only functionality identifiable.

Document non-obvious implementation decisions.

Do not introduce unrelated formatting or refactoring changes.

## 13. Build and testing workflow

Run Android Gradle commands from android-app/ using PowerShell
and the existing Gradle wrapper.

Typical validation commands:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

When an authorized Android device is available:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

Use targeted tests during development and broader regression tests
at milestone boundaries.

Do not execute builds or tests during explicitly read-only tasks.

Do not install additional tools or dependencies without approval.

Do not assume that historical reports prove current source validity.

Distinguish tests actually executed from reports inspected.

Never fabricate compilation, test, device or performance results.

Test the following areas as they are implemented.

- Domain validation.
- Playlist CRUD operations.
- Duplicate handling.
- Persistence round trips.
- File corruption and recovery.
- Preference persistence.
- Favorites and history.
- Navigation and state restoration.
- Playback state transitions.
- Queue, shuffle and repeat.
- Background playback.
- Audio interruptions.
- Compose UI interactions.
- Accessibility.
- Privacy filtering.
- Provider failures.
- Permission denial.
- Performance and memory behavior.

Validate supported functionality on a physical Android device
where available.

Report unavailable devices and skipped checks explicitly.

Do not claim release readiness without appropriate release-build
and device validation.

## 14. Git workflow

Before modifying files, inspect the current branch, working tree
and relevant diffs.

Preserve all existing uncommitted work.

Review both tracked and untracked files.

Avoid conflicting changes with GitHub Copilot, Codex or other
coding agents.

Do not silently overwrite another agent's work.

If concurrent conflicting edits are detected, preserve the changes
and coordinate before modifying the affected files.

Use focused, reviewable changes.

Stage explicit files when staging is authorized.

Inspect the staged diff before committing.

Never commit credentials, private captures, APKs, proprietary
source code, generated build outputs or personal machine settings.

Do not rely exclusively on .gitignore for sensitive-data protection.

Do not commit unless authorized.

Never push without explicit approval.

Do not force-push, rewrite history, delete branches, reset working
trees, discard changes or remove important files without explicit
authorization.

Preserve the existing Git history.

## 15. Approval requirements

Obtain explicit approval before:

- Installing new tools.
- Adding new external dependencies.
- Performing destructive operations.
- Deleting important files.
- Changing unrelated system configuration.
- Connecting external research tools or environments when the
  connection has not already been authorized.
- Committing changes when commitment has not been authorized.
- Pushing changes.
- Publishing or uploading project material externally.

Respect task-specific read-only restrictions.

Do not disable sandbox protections or work around approval
requirements.

Do not repeat approval requests for actions already explicitly
authorized within the current scope.

If blocked, explain the actual blocker and continue independent
authorized work where possible.

## 16. Documentation

Maintain accurate project documentation alongside implementation.

Keep the root README aligned with the local-first architecture.

Document significant architectural decisions, storage schemas,
permissions, privacy behavior, testing procedures and known issues.

Keep application documentation separate from private research data.

Maintain a clear distinction between:

- Implemented and validated functionality.
- Implemented but unverified functionality.
- UI prototypes.
- Interfaces and extension points.
- Planned functionality.
- Blocked functionality.

Never represent placeholders as completed features.

Update documentation after meaningful milestones.

## 17. Milestone completion criteria

Before declaring an implementation milestone complete:

1. Review the resulting changes.
2. Confirm existing work remains preserved.
3. Check relevant privacy and security implications.
4. Run applicable automated tests when authorized.
5. Validate the Android build when authorized.
6. Perform applicable physical-device checks when available.
7. Review relevant generated reports.
8. Document remaining limitations and unverified behavior.
9. Confirm no sensitive artifacts are included.
10. Report what changed and recommend the next milestone.

Do not silently proceed past failed validation.

Resolve failures where authorized or document the specific blocker.

Report progress honestly and concisely.
