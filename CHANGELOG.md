# Changelog

## v0.7.2 (2026-12-16)
- Mesh: the "Always-on mesh networking" switch is gone. The mesh network is now on as long as a mesh mode is selected, so messages and calls can always reach you. It also comes back after you restart the phone. "Standard" turns it off. Before, a phone with the switch off could not receive anything over mesh, although a mesh mode was selected. If your switch was off, the update selects "Standard".
- Mesh: before the mesh network starts, the app explains that it keeps running in the background and asks you. Before, choosing a mesh mode started it without asking.
- Mesh: the notification is no longer hidden among the silent ones. It says in plain words how many phones are nearby, and "Stop mesh" selects "Standard" and so turns the mesh network off.
- Mesh: on Wi-Fi, a phone that turns the mesh network on finds nearby phones within seconds. Before, it could take minutes.
- Mesh: calls and large messages also work after the other phone has restarted its mesh network. Before, the answer could get lost on the old connection.

## v0.7.1 (2026-12-13)
- Wallet: stays completely idle until you open it. Before, the app asked a price server every hour and downloaded Fedi's federation list every day, also for people who never use the wallet. Amounts in dollars are hidden when the last known price is older than a day.
- Wallet: the app stays open when Android stops the wallet engine, for example because memory is low.
- Messages/encryption: encrypted texts can be read by the other person again. Each phone used its own conversation number for the key, and those numbers usually differ. Both phones need this version. A text is never sent unencrypted when its key is missing, the app says so instead.
- Messages/encryption: when a contact's encryption key or mesh address changes, the new one is only used after you confirm it. Before, a text with a faked sender could replace either without notice. To check a new key, compare its security code with the one under Cyber Features on the other phone. Messages from before the change stay readable.
- Messages/encryption: photos and files in encrypted conversations are now encrypted too, including their names. Both phones need this version. Older ones only show a file named "encrypted.bin".
- Messages/encryption: the backup file of your keys is protected with a passphrase. Backup files from older versions can still be imported, but they are not protected. Create a new backup and delete the old file.
- Messages/encryption: importing a key backup no longer turns off encryption in your conversations.
- Messages/encryption: when the key saved in a contact is not the one the conversation uses, the app shows both security codes and asks which key to use. Before, a key scanned into a contact could be ignored without notice.
- Messages/encryption: keys and mesh addresses are no longer read from or saved to the wrong contact, and a scanned key is also saved when you create a new contact for it.
- Messages: deleting an MMS no longer also deletes an unrelated text, or the other way round. Emptying the recycle bin could also delete the wrong one.
- Messages: a conversation opened from the recycle bin only shows the deleted messages. Before, the other messages appeared too and could be deleted there by mistake. Scrolling up no longer brings deleted messages back.
- Messages: mesh messages and scheduled messages are no longer deleted when the Messages tab opens for the first time. An empty inbox no longer shows an error.
- Mesh: texts and call invites typed on the phone are really sent over Wi-Fi, also the first one in a conversation.
- Mesh: photos and long texts are no longer also broadcast unencrypted to everyone nearby. Large transfers are much faster and no longer get stuck.
- Mesh: messages with a wrong signature are dropped, and unverified senders are marked. A caller's name is only shown when the caller has proven it. Damaged packets can no longer crash the app.
- Mesh calls: a call goes on when you leave the app or lock the phone. The notification shows the running call and leads back to it.
- Security: other apps can no longer start calls or open archived and deleted messages through Cyber Phone without permission.
- Navigation: the first tap on the bottom bar after starting the app is no longer undone.

## v0.7.0 (2026-12-12)
- App lock: turning it on no longer crashes the app. Pattern and PIN work on all supported Android versions, fingerprint on Android 11 and newer.
- Spam protection: the on-device AI spam filter works again in release builds. A build step had removed parts it needs, so it never ran.
- Wallet/federations: the federation list updates again. An update never removes a federation you have, or changes its wallet. New federations only appear when Fedi lists them as public and open.
- Wallet/top-up: paying from a federation with too little balance can now fall back to an on-chain deposit, where the federation accepts those. A deposit takes about two hours to confirm. Until it arrives, retrying the payment does not send bitcoin again.
- Wallet/engine: updated Fedimint from a development snapshot to v0.13.1. The first start converts each wallet to a new file format. Recovery words stay the same.
- Mesh: messages and attachments over 68 KB now arrive, and lost packets are requested again. The receiving phone needs this version.
- Security: updated all libraries with known vulnerabilities. Releases now stop if a library in the app has a known serious one.
- Toolchain: compiled against Android 37. OkHttp 5.5.1, Bouncy Castle 1.87, MessagePack 0.9.12, Lifecycle 2.11.1. MediaPipe stays at 0.10.26.1, because newer versions do not run on Android 8.

## v0.6.9 (2026-12-11)
- Mesh calls: updated the Concentus audio library to its latest version. It fixes silent playback of audio received at a higher sample rate than the one it is played at. Call audio at the two existing quality settings is unchanged.
- Release: v0.6.8 was not published on GitHub, so its entry below lists everything else new since v0.6.2.

## v0.6.8 (2026-12-11)
- Messages/reactions: iPhone tapbacks ("Loved", "Liked", iOS 18 emoji reactions, reactions to images, and removals) now appear as reactions on the right message instead of as separate texts, including in group chats. The ➕ button opens a full emoji picker.
- Messages/groups: the first send to a group asks whether to send separately or as a group MMS. Fixed a relaunched new group thread losing its participants.
- Messages/audio: added an inline player for MMS audio attachments, with seeking and a fallback to an external player.
- Messages/scheduling: scheduled messages are rescheduled after a reboot, an app update, or a time or time zone change.
- Messages: user-friendly send error messages; copying several messages includes their date and sender; the custom app font now applies to the conversation list, message bubbles, attachments and popup menus.
- Messages/MMS: lowered the default image size limit to 200 KB, updated mmslib to 1.0.1, added the missing MMS subject column and fixed the locked column in exports.
- Messages/performance: indexed messages by thread and date for faster conversation loading (messages database version 13).
- Messages/stability: fixed deleting the wrong message from an MMS notification, stale participants after a conversation's recipients change, and several crashes.
- Spam protection: community spam reputation shows a prominent disclosure and needs consent before the YACB database is downloaded. Numbers marked as spam or not spam are no longer sent to YACB; they stay on the device for local filtering. Installs that had it on without that consent have it switched off until the user accepts.
- Mesh: added an "Always-on mesh networking" switch. The mesh service runs in the background only while it is on; calls and other user actions still start mesh when needed. Its notification opens the mesh settings and has a Stop action.
- Mesh calls: added the microphone foreground service type, so call audio keeps working after leaving the call screen on Android 14+. Location permissions are now requested only on Android 12L and lower, where mesh discovery needs them.
- Setup: first launch asks to become the default Phone app first, then the default SMS app, then for runtime permissions.
- Wallet: fixed LNURL values staying undecoded on Android 12L and lower.
- Commons: disabled the automatic rate/donate prompt added in Fossify Commons 7.
- Toolchain: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.5.0, Fossify Commons 7.1.3, libphonenumber 9.0.45 and AndroidX updates.

## v0.6.2 (2026-03-31)
- Calling: fixed PSTN call launches that could fail with a generic "no valid app found" error by routing dial and call actions through Cyber Phone's own internal activities.
- Messages integration: aligned the thread call button with the same explicit internal dialer path so calls started from conversations resolve reliably.
- Android/Play readiness: removed the unused `FOREGROUND_SERVICE_DATA_SYNC` declaration while keeping the mesh connected-device foreground service path intact.
- Toolchain: merged the latest Android Gradle Plugin `9.1.0` and Gradle `9.4.0` updates into the release baseline.

## v0.6.1 (2026-03-04)
- Privacy/compliance: added a direct in-app link to the published Cyber Phone privacy policy from the About screen.
- Release/docs: published the Cyber Phone website and privacy-policy pages on GitHub Pages for store and release metadata use.
- Dependency maintenance: refreshed libphonenumber metadata components and the Fastlane/Robolectric toolchain used around release and test workflows.

## v0.6.0 (2026-02-28)
- Mesh reliability: rolled back the regressive small-message dual-path send behavior and replaced it with an active-link-only fast path plus safer direct-packet fallback, substantially reducing the remaining one-way delay/loss pattern.
- Mesh link health: added responsive-link checks for message fast-path routing so stale one-sided links stop hijacking text delivery after invoice/call activity.
- Mesh calls: stopped pinning call sessions to stale link IDs; control/audio now prefer the freshest destination-based active link mapping, improving post-invoice call stability.
- Fedimint runtime: replaced vendored WASM blobs with a source-built runtime pipeline (pinned submodule + build scripts), keeping the wallet reproducible and F-Droid-friendlier.
- Fedimint compatibility: fixed WebView runtime integration for the new generated client (`env` import issue and async `RpcHandler` construction), restoring working federation access.
- Lightning UX: added federation recurring LNURL generation support, capability detection, and wallet UI handling for reusable Lightning payment codes.
- Wallet identity/sharing: switched user-facing Lightning address display toward LNURL where available, reduced invoice clutter in the wallet UI, and expanded thread sharing flows for wallet/contact payloads.
- Release/docs: updated release metadata and F-Droid notes to reflect the new source-built Fedimint runtime path.

## v0.5.2 (2026-02-25)
- Stability: fixed the Settings crash caused by missing required bound layout IDs in settings includes.
- Install reliability: disabled release baseline-profile sidecar generation to avoid `INSTALL_BASELINE_PROFILE_FAILED` on affected Studio/device combinations.
- Release hardening: replaced post-build APK mutation with a safe `verifyReleaseUrlScrub` check to prevent dex/resource corruption.
- Metadata/privacy cleanup: removed upstream ecosystem/store links from packaged commons/license metadata while preserving Cyber Phone-owned links.
- About screen: restored explicit GitHub + Substack links and added safer external-link handling.
- Release automation: switched to deterministic asset naming (`CyberPhone-v<version>.apk`) and cleanup of legacy generic APK asset names.
- Fastlane metadata: aligned package ID to `org.cyberphone` and cleaned full-description footer links.

## v0.5.1 (2026-02-25)
- Appearance: removed the non-functional **App icon color** option from customization.
- Appearance: extended **App font** selection with additional detected system fonts while keeping built-in and custom file options.
- Customization hardening: patched Commons customization UI at runtime to keep Cyber Phone behavior consistent without forking the Commons dependency.

## v0.5 (2026-02-24)
- Wallet reliability: expanded Bitcoin Mainnet recovery with stronger Esplora endpoint failover/health scoring, fee-rate preflight hardening, and improved node restart/sync behavior to reduce "balance unavailable" and startup outages.
- Wallet/Fedimint: upgraded and hardened Fedimint compatibility/runtime probing, improved federation switching/join flows, and stabilized invoice/payment execution paths across mixed federation capabilities.
- Wallet UX: improved send/pay/invoice dialogs and overall wallet visual consistency with Fossify theme/accent/font settings, including refined amount-entry and action flows for exchange/mint/withdraw operations.
- Wallet conversions: rebuilt BTC mainnet on-chain/Lightning conversion UX with explicit amount handling and safer bidirectional conversion behavior.
- Wallet + messaging: enhanced payment request/approval flow in threads with stronger request/invoice validation (amount, destination, uniqueness) and cleaner inline message rendering.
- Wallet + threads: improved "send in messages" selection to better support mesh conversations and existing-thread dispatch from wallet actions.
- Contacts/identity: expanded wallet contact data support (including Lightning fields), improved QR/vCard payload handling, and reduced duplicate custom-field import issues.
- Mesh reliability: reduced asymmetric delivery delay with event-driven burst propagation windows and tuned sync behavior, improving message/call responsiveness without continuous high overhead.
- Mesh calls: fixed multiple mesh call stability regressions (answer-time crash, one-way lifecycle issues, and robustness around connect/disconnect handling).
- Mesh thread visibility: fixed missing mesh conversation discovery by adding DB backfill/self-heal for mesh conversation rows and category/visibility safeguards in conversation listing/pickers.
- Branding and app identity: normalized branding to **Cyber Phone** across repo/app assets and advanced package identity migration to `org.cyberphone` with compatibility fixes.
- Commons decoupling: removed or overrode ecosystem-specific commons behavior that is not appropriate for this fork, including fake-version popup paths.
- App stability: fixed settings startup crash caused by missing bound settings sections after package/branding refactors.
- Security hardening: strengthened wallet/secret backup and restore integrity paths, plus additional defensive validation from security/code-review sweeps.
- Release automation: added GitHub Actions workflow support for building and attaching signed APK assets to GitHub releases via repository secrets.
- Known issue: Fedimint withdrawals can still be unreliable on some federation/network states and may require retries.

## v0.4.4 (2026-02-22)
- Mesh reliability: added event-driven burst propagation sync (startup/announce/send/manual-trigger windows) with strict caps and exponential backoff to reduce delivery latency without sustained battery drain.
- Mesh transport/runtime: improved service/interface startup behavior and transport coordination across UDP multicast, BLE, Wi-Fi Direct, and Wi-Fi Aware paths.
- Wallet core: migrated and hardened Lightning runtime integration around `ldk-node` 0.7.x with compatibility wrappers and restart/recovery improvements.
- Wallet reliability: expanded Bitcoin Mainnet node/feerate/esplora failover handling and recovery paths to reduce balance/sync/payment outages across federation switches and retries.
- Wallet flows: rebuilt top-up and liquidity orchestration plumbing (`WalletFederationTopupManager`) and strengthened automatic route/bootstrap handling for pay/send operations.
- Wallet UI/UX: significant wallet surface polish (cards, send/pay dialogs, payment list rendering, federation selector behavior, and theme-accent consistency).
- Wallet + messaging integration: improved wallet protocol token handling in threads/direct reply and compacted mesh wallet payloads for more reliable mesh transport.
- Security hardening: introduced sensitive preference handling paths for private wallet/message data and tightened related persistence/restore handling.
- Settings/UI structure: refactored settings layout composition (modular sections) and aligned call/wallet/message surfaces with consistent app theming and typography behavior.
- Localization/resources: added wallet-core localized string sets across Fossify locales and performed a broad resource cleanup/reorganization (including launcher/art asset placement).
- Dev/testing/docs: added wallet compatibility tests/helpers and checked-in wallet federation/migration reference docs/data used during stabilization.
- Known issue: Fedimint withdrawals can still be unreliable on some federation/runtime combinations and may require retries.

## v0.4.3 (2026-02-21)
- Branding: normalized product naming to **Cyber Phone** across repo metadata/templates and app-facing assets.
- Wallet/Mesh: fixed Bitcoin over mesh delivery by switching wallet invoice messages to a compact payload format suitable for mesh transport.
- Reliability: backported upstream Phone/Messages fixes for long caller-name rendering (call screen + recents marquee) and unknown-number blocking behavior to avoid false global blocking on lookup/permission issues.
- Dependencies: updated key shared libs for compatibility and fixes (`org.fossify:commons` 6.1.5, `geocoder` 3.24, `libphonenumber` 9.0.24, `ez-vcard` 0.12.2).
- Contacts UX: aligned contact-profile icon tap selector behavior with upstream drawable handling.
- Customization: unlocked font-selection paths in this fork by disabling Google-relation gating and forcing local thank-you entitlement state for gated commons checks.

## v0.4.2 (2026-02-18)
- Wallet reliability: hardened Esplora endpoint handling with health scoring, remembered-good endpoint preference, retry-aware preflight checks, and stronger feerate recovery during startup/sync/balance refresh.
- Wallet reliability: fixed federation-switch behavior that could leave Bitcoin Mainnet in recurring "fee rates unavailable" states by adding safer restart/retry paths and federation-scoped balance snapshot handling.
- Fedimint payments: expanded `payInvoice` compatibility fallback (wrapper + raw RPC probing) across module/method/payload variations used by different runtime/API shapes.
- Fedimint payments: improved retry/error classification to continue probing on RPC discovery/shape mismatches while surfacing real payment execution failures earlier.
- Withdraw flow: improved receive-invoice creation resilience with deterministic stop/start handling and pre-invoice sync/recovery logic.
- Known issue: Fedimint withdrawals can still be unreliable on some federation/runtime combinations.

## v0.4.1 (2026-02-17)
- Wallet: major stabilization pass after v0.4.0 where wallet flows were partially broken; fixed multiple startup/sync failures that could leave balances unavailable or the wallet non-functional.
- Wallet: fixed Bitcoin Mainnet regressions around fee-rate updates and hardened LDK recovery with Esplora fee-estimate preflight + endpoint failover during startup/sync.
- Wallet: upgraded and hardened Fedimint runtime integration (startup/open/join lifecycle, federation compatibility handling, and improved error reporting paths).
- Wallet: expanded federation directory handling (remote feed integration, deduping/normalization, and improved federation switching behavior).
- Wallet: added liquidity provider management (auto/manual selection plus custom provider configuration) in Cyber Features.
- Wallet: added automatic federation top-up plumbing from Bitcoin Mainnet with quote/fee prompts and liquidity bootstrap orchestration.
- Wallet: added explicit balance transfer actions in the wallet UI (on-chain/Lightning exchange, federation Mint, federation Withdraw).
- Wallet: rebuilt wallet send/pay flows to support request/approve/deny handshakes for Fedimint payments in conversations.
- Wallet: improved message-side wallet token parsing/validation and request state tracking to prevent mismatched or duplicate invoice responses.
- Wallet: improved contact + identity integration for wallet/mesh data (including better QR/field handling and contact wallet metadata updates).
- Wallet UI: substantial redesign and theme integration across wallet screens, dialogs, and payment review surfaces.
- Known issue: Fedimint withdrawals are still unreliable and may fail or remain pending.

## v0.4.0 (2026-02-15)
- Wallet: introduced a full in-app wallet tab with federation selection, balance view, USD rate display, payment history scaffolding, and send/receive actions.
- Wallet: added dual-backend support for LDK (Bitcoin on-chain + Lightning) and Fedimint (Lightning + e-cash token flows), including runtime federation switching.
- Wallet: added contact-integrated wallet actions (pay, request, destination field) and message-thread wallet flows.
- Wallet: added encrypted wallet backups/restores (v2), federation-aware restore handling, and passphrase-gated import/export.
- Wallet: enforced sender-side policy controls, including secure-channel requirements for high-value flows and a hard 100 BTC single-transaction cap.
- Wallet: hardened federation directory handling (URL trust restrictions, certificate pinning, payload limits, rollback guards, and metadata integrity tracking).
- Wallet: improved Fedimint integration robustness with startup/retry hardening, compatibility handling, and sender-side spend-cancel scheduling.

## v0.3.0 (2026-02-08)
- Mesh Calls: fully functional voice calls over the mesh (in-app VoIP + Opus) with a native incoming call UI.
- Mesh Calls: major reliability improvements (link-request retries, INVITE/ACCEPT retries, implicit connect on first audio, and robust remote hangup propagation).
- Audio: low-latency playback (no queued stale audio), bounded jitter buffering, urgent-audio thread priorities, and Bluetooth headset routing with dynamic connect/disconnect handling.
- Mesh Files: file and media transfers over the mesh using Reticulum-compatible segmented resources, integrated with the standard attachment picker and thread rendering.
- Messages: the thread call button now chooses Mesh vs Telecom based on user mesh mode + stored mesh address, with optional fallback to PSTN.

## v0.2.2 (2026-02-05)
- Mesh: stabilized UDP transport (single socket + multicast join) and made peer unicast port-stable to prevent “works once” delivery failures.
- Mesh: added LAN unicast probing to bootstrap discovery on networks where broadcast/multicast is blocked.
- Mesh UX: added in-app QR scanner + save flow (select existing contact or create a new contact) and added a first-class “Mesh link” field in the contact editor.
- Permissions: marked BLE scan as `neverForLocation` to avoid unnecessary location coupling.
- Tests: fixed RNS loopback tests and added a UDP peer test to prevent regressions.

## v0.2.1 (2026-02-03)
- Moved all mesh controls into Cyber Features and renamed the Profile section.
- Added Wi‑Fi Direct discovery toggle and status readout (group/role/credentials).
- Added BLE mesh transport (advertise/scan + GATT) and toggle.
- Added Wi‑Fi Aware (NAN) transport with feature gating, toggle, and status.
- Added mesh diagnostics counters (packets/announces/last packet).

## v0.2.0 (2026-02-03)
- Added Reticulum-compatible link resource segmentation (multi‑segment transfers) and request/response resource support.
- Enabled mesh attachments (photos, videos, files) via LXMF fields with local persistence and thread rendering.
- Improved mesh fallback logic and attachment size handling when mesh is available.
- Added a changelog link to the README for easier release visibility.

## v0.1.11 (2026-02-02)
- Added opt-in YACB community reputation with auto-update toggle and last-refresh status.
- Added caller reputation line in the in-call UI (emoji + colored counts) with DB readiness messaging.
- Added thread ID subtitle in message threads for E2E debugging.
- Added Gradle build speedups (parallel/cache/vfs) and disabled minify for debug builds.

## v0.1.10 (2026-02-01)
- Refined About screen layout with dynamic version, Ariadne artwork, and updated feature list.
- Updated launcher monochrome icon handling and resized Ariadne asset for smaller APK footprint.
- Resolved build warnings and modernized deprecated Android/Kotlin APIs across app and messages modules.

## v0.1.2 (2026-01-31)
- Added Tapback-compatible message reactions (send + receive) with per-message emoji rendering.
- Added compact reaction picker (single-row emoji bar) for received messages only.
- Stored reactions in a dedicated Room table with migration and filtered Tapback system messages.

## v0.1.1 (2026-01-29)
- Added short-number filtering modes and a targeted short-code-only reclassification path.
- Added spam/not-spam actions with safe-number overrides, dynamic menu visibility, and STOP=spam+block handling.
- Added first-time YACB community rating submissions for spam/not-spam actions, including call-block flow.

## v0.1.0 (2026-01-28)
- Migrated Messages list to DB-driven category filtering (Main/OTP/Spam) and SQL sorting to avoid in-memory filtering.
- Added AI spam classifier framework with model manager (Edge/HF sources), settings toggles, and update flow.
- Implemented persistent message category cache (Room table + DAO) with cleanup and message-arrival updates.
- Improved Messages performance: debounced refreshes, throttled full syncs, and reduced redundant provider reads.
- Added mesh status indicators (connected node count + routing activity) and RNS node tracking fixes.
- Integrated libphonenumber for caller ID enrichment, plus OTP notification improvements (caller ID, larger code, copy action).
- Enhanced E2E encryption flow: key-set timestamps, selective decryption after key exchange, and persistent decrypted storage.
- Stabilized thread loading: limited initial message load, cooldown for full thread refresh, and layout manager reset.
- Updated Proguard rules to preserve Gson generic signatures and message attachment models (release crash fix).
