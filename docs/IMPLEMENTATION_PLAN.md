# SlopeSpeak: implementation plan

Status: M2 notification-based mountain preview implementation; see [M2 test checklist](M2_MOUNTAIN_TEST.md) and [M1 test checklist](M1_READER_TEST.md). M0 headset and ducking confirmed on the Pixel; locked-event integration and per-app adapters require physical validation. Android-first; Pixel 10/11 and Bluetooth ski-helmet speakers are the initial hardware validation targets. The goal is a general-purpose notification reader, not an official resort application.

## 1. Product outcomes and scope

Hear the useful things while the phone stays in a pocket: messages from selected people and groups; operational updates; selected lift changes. Make Work mode an explicit manual choice, with a single-tap way to stop all announcements. Do not require an account, a server, a subscription, root, accessibility automation, or a cloud AI service. The initial app should work offline whenever the originating notification arrives and an offline speech voice is available.

- Sources first: WhatsApp (including group chats/channels if surfaced in notifications), Facebook Messenger, SMS/RCS (Google Messages initially), plus generic Android app notifications.
- Per-app, per-conversation, optional sender and keyword filtering. Example: announce a selected resort staff conversation in Work mode only; announce selected personal conversations in both Work and Leisure.
- Mountain updates: support existing push notifications for mountain operations, specific lifts and alpine zones. Add independent feeds only if a supported, permitted interface is available.
- Bluetooth-device-aware delivery, explicit arming, low distraction, concise speech, automatic suppression on disconnect or ambiguous output. No screen interaction needed for routine announcements.
- Music behavior: duck currently playing music for each announcement and restore it afterwards, once route and audio focus are verified. This is the chosen default; optional alternate policies can come later. No forced system-volume changes.
- Later: an optional schedule/context provider, authenticated feed adapters and media controls. No automatic replies in initial scope.

Non-goals: reading a messenger's message database, registering a WhatsApp Business number, downloading chat history, circumventing OS notification redaction, GPS tracking, mining private channels, automating safety decisions, interrupting emergency calls, replacing official signage or patrol information. Android work-profile policies may restrict notification access; do not attempt to bypass them.

## 2. User experience

### Onboarding

1. Short explanation with an example utterance and privacy disclosure: Android's notification access is broad, although the app only processes locally allowlisted sources.
2. Button opens Android's notification access settings. The user enables this app explicitly. Show actual granted/connected status; no UI automation.
3. Choose a paired audio device using Nearby devices permission when needed. Distinguish connected from actively routed. A test button speaks a harmless, synthetic phrase only when routing checks pass. Permit changing device selection. Automatically select a sole connected headset; connection alone never arms the reader.
4. Review app-wide defaults: Brief alert starts enabled for supported message apps after explicitly starting a ride and successful headset route verification. Choose Ignore, Sender only or Short message as needed. New eligible conversations appear automatically in a bounded, RAM-only recent list. Set Work, Important, Muted or Custom on exceptions; no mandatory discovery. Do not imply that an entire WhatsApp channel directory can be enumerated.
5. Choose an installed offline English voice (or Automatic); the same local choice is used for the harmless sample and real announcements. The foreground voice picker offers a fixed synthetic voice audition via the current media output even before headset setup; this does not verify a route, arm the reader, or require notification permission. The separate Diagnostics sample still verifies selected-headset routing and gain. Speech gain 10-150% uses ordinary track volume up to 100% and smoothly limited PCM boost above unity; 120% default, legacy quieter preferences retained. Android owns music duck amount; never change system media volume. Then add Quick Settings tile. Default disabled until the user explicitly starts a ride. Start ride automatically speaks a harmless ready phrase through the selected verified playback route, then activates the reader. No mandatory test session or confirmation taps. If Android exposes a stable device address, remember a local hash for convenience; this does not authorize future speech. Every speech event still checks actual route. Individual malformed, overlong, or failed synthesis before playback skips only that message once the ride is active; startup and routing/audio-context failures stop the ride.

### Dashboard

- Top: large Start ride / Stop ride control; clear active mode (Leisure or Work); selected audio device, connected/routed state and reason if not speaking.
- Primary actions: test sound, pause/resume, change mode. Add a system Quick Settings toggle for arming and a second optional mode tile; active state visible. Use accessible labels, large touch targets and high contrast.
- Rules screen: Apps (Ignore, Brief alert, Sender only, Short message); Chats (recent eligible conversations and saved overrides); Tags (shared Work-only, Important and Muted policies). Work and Important can inherit app speech or use a shared explicit style; Important has a shared mode. Muted always denies. Legacy custom overrides retain their mode and style. A separate Mountain alerts section exposes opt-in per-source modes, categories, lift state and lift selection. Current M2 supports conservative Whistler Blackcomb notification shapes from verified My Epic/Peak Live package IDs; Android push delivery is not yet validated.
- Diagnostics: permission and listener status, audio route, TTS engine/offline voice, last non-sensitive decision/reason, queue depth, duplicate and dropped counts, feed freshness. Copy diagnostics exports fixed non-sensitive reason strings and counts. No notification body, contact metadata or device identifiers in logs or reports. A controlled in-app preview can use synthetic messages.
- Future settings: local-only export/import of rules, opt-in with preview (personal conversation aliases are private), scheduled mode activation, quiet hours and optional media behavior. The initial UI is deliberately small; no mandatory account screen.

Do not encourage a user to interact with the screen while moving on a slope. Keep announcements brief and volume within user settings; preserve ambient awareness.

## 3. Domain and rules

Use a pure Kotlin rule evaluator and test it without Android. Inputs are normalized notifications or feed events:

- event ID (source identity, stable notification key or feed event identifier, message fingerprint)
- source package or feed ID; category; timestamp; received timestamp
- conversation ID if available (package/user scoped shortcut ID or conversation channel ID, not the app-wide Android channel), display alias, participant/sender when available
- message body (ephemeral, nullable; never reconstruct missing/redacted text); group/summary indicator
- optional feed item fields: resort, lift identifier, previous and new observed statuses, event timestamp, source label
- current context: armed, mode, permitted route, time, optional quiet hours

Rule objects: stable ID, enabled, target source, exact conversation/alias or approved category/lift, optional sender/keyword filters, active modes, speech policy, priority, max chars, cooldown. Source adapters determine capabilities. Unavailable fields never count as a match for a specific selector. Exact normalized alias matching is a fallback only after the user has selected or verified an observed conversation; collision or ambiguous identity must fail closed.

Precedence, deterministic and unit tested:
1. Hard stop: disarmed, no confirmed authorized audio route, sensitive/redacted content, system interruption, expired event, explicit exclusion. Respect silent/DND policy by default; never change DND or ringer settings.
2. Explicit deny rules override any allow. A conversation designated Work-only must not accidentally be allowed by a generic app-wide rule in Leisure. Unknown packages and ambiguous stable conversation identities default deny. A missing stable ID permits only a generic app brief alert, and only if that source is set to Brief with no conversation overrides; never tag or speak sender/body from that fallback. A new stable conversation in a supported enabled app inherits its source default unless an exact override exists. App Ignore is a hard stop.
3. For eligible events, select the most specific applicable rule (conversation+sender > conversation > source/category), resolve ties deterministically by explicit priority and stable rule order.
4. Render only allowed fields; sender-only remains useful when message text is absent but sender is known. Bound message lengths, omit URL/code/attachment noise, and speak the source or group only where it helps. No passwords, OTPs, protected notifications, or sensitive work-profile notifications.

Example matrix (synthetic names; stored configuration is local):

| Source / target | Leisure | Work | Speech |
| --- | --- | --- | --- |
| WhatsApp / Personal group | on | on | sender + short body |
| WhatsApp / Resort staff group | off | on | group, sender + short body |
| Messenger / selected conversation | on | on | sender + short body |
| SMS/RCS / selected sender | on | on | sender + short body |
| Mountain operations / operational alerts | on | on | brief text |
| Mountain lift / selected lifts | on | configurable | lift + new status |
| Unmatched stable eligible conversations in enabled message apps | on | on | app default brief; other apps and unsupported notifications ignored |

A Work/Leisure toggle is explicit, local, and independent of the arming switch. Changing mode during a ride immediately cancels pending and current speech; don't replay old Work notifications in Leisure. Disarm clears pending messages. Do not silently re-arm when the app process dies, after reboot, or an unknown headset connects. In later milestones a ContextProvider interface can support a locally configured shift schedule, calendar consent, or optional geofences, with explicit override and no assumption that location means the user is working.

## 4. Android implementation

### Stack
Kotlin, Jetpack Compose Material 3, coroutines/Flow, AndroidX lifecycle and DataStore (versioned local preferences/Proto or JSON schema); Android Gradle Plugin and Kotlin versions pinned to compatible stable versions at bootstrap. Target the current supported Android SDK, initially validate on Android 16/17 and use a practical minSdk (29 suggested, lower only if justified and tested). No Internet permission in the first notification-only build. No account or runtime AI. Use offline TextToSpeech voices (Voice.isNetworkConnectionRequired == false); if unavailable explain how to install a voice and do not fall back to a cloud voice silently.

Suggested initial organization: one Android app module with packages for platform adapters, rules, speech, context, settings and Compose UI; optional pure Kotlin core module for the evaluator and tests. Keep dependency direction from platform adapter to domain, not domain to Android. Prefer simple constructor DI and interfaces over a heavyweight framework.

### Event pipeline
NotificationListenerService -> NotificationAdapter -> NormalizedEvent -> RuleEngine + ContextProvider -> SpeechFormatter -> bounded SpeechQueue -> RouteGuard -> LocalSpeechEngine/AudioPlayer.

NotificationListenerService receives posted/removed events; permission is explicit. Extract package name, shortcut ID/conversation channel if exposed, Notification.MessagingStyle messages and Person/sender fields when available; fallback to extras (title/text/big text) only for validated adapter shapes. Observe actual app versions and layouts with tester-approved redacted examples. WhatsApp channels may surface differently from chats and groups; app notifications do not guarantee stable IDs or full text. Disabled or muted notifications cannot be reliably read. Google Messages provides SMS/RCS text only to the extent present in notification; no SMS/contact storage permission needed. Handle package variants (WhatsApp Business if explicitly enabled), conversations with same display name, summaries versus child messages, silent updates and reposted notification histories. Avoid speaking the entire MessagingStyle history; emit only new children. Maintain bounded ephemeral seen keys and fingerprints (prefer per-device keyed hashes if persistent de-dup absolutely necessary, never store raw text). On initial listener connect or recovery, baseline existing notifications, do not speak the backlog. Distinguish new notification events from updates; replay only by explicit request when route remains authorized.

### Audio and lifecycle (highest-risk spike)
Bluetooth connection alone is insufficient: use AudioManager output devices and route-change callbacks, Nearby devices consent / Bluetooth profiles as appropriate, and verify the actual media audio route. Consider synthesize-to-file into private app cache then AudioTrack or a local playback implementation which exposes active routing. Delete immediately; use in-memory PCM if supported. On Android versions exposing multiple routed outputs, require every output to be authorized; fail silent if speaker, car, another device, no route, or unknown device is present. setPreferredDevice is a preference, not a guarantee. Start muted/silent playback and verify active route before audible data, monitor route changes, mute/stop on ambiguity. Hardware route changes may race with callbacks; do not claim private/exclusive routing until tested, and use sender-only or no speech when uncertainty cannot be safely handled. Never play private content as a route test.

Use system audio focus with platform-compliant playback lifetime. Android 15+ restricts focus requests for apps without top activity or a suitable foreground service; explicitly armed playback service with visible notification may be necessary, subject to target SDK and start restrictions. Stop service when disarmed; no always-on microphone or boot-time playback service. Prefer normal media output and modest, user-set volume; avoid forcibly setting communication routing or competing with calls/navigation; on focus loss pause/stop and expire stale announcements. Chosen default: obtain transient audio focus with ducking (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) where supported; release focus promptly on success, failure, disarm or route loss so the music can resume its prior level. Do not manipulate the global media volume, force music to resume if the user has paused it, or promise that every music player implements ducking identically. If focus or routing cannot be verified, suppress the announcement. Validate this behavior with actual music playback after the basic routing spike. TTS callbacks are async; use serialized queue/cancellation with bounded age and size, e.g. 60s message TTL, 120s operational alert TTL as configurable defaults; priority + aging, short cooldown, no flood. Pause while call/audio context unavailable; expire rather than play stale content. Persist only settings; keep pending body and replay buffer in RAM, clear on disarm/mode change/disconnect.

Headset buttons via MediaSession only if the platform delivers events to this app and only when active; don't globally claim media controls or steal playback from another app. Later, explicit user-triggered voice replies through notification RemoteInput only where that action exists and user confirms destination/content. Not a guaranteed control surface. Avoid accessibility services, overlays and unneeded microphone permissions.

## 5. Whistler mountain information

**Preferred first implementation: use notifications already delivered to the phone.** This is event-driven, avoids redundant network polling and doesn't require credentials or scraping.

| Candidate | Verified publisher capability | Integration |
| --- | --- | --- |
| Whistler Peak Live Pro | Lists optional WBOPS, lift, alpine zone and grooming push alerts on iOS; Android Pro availability unverified | Do not depend on Pro for Android; check standard Peak Live notification capabilities on the handset |
| My Epic app | Official real-time lift/terrain data and mountain alerts | User enables desired notifications; map actual observed operations content; exact per-lift push capability not assumed |
| Official WB text updates | Resort website advertises texting WBLIFT to 686677 (message rates may apply) | Optional, user-controlled opt-in; SMS adapter treats verified sender/format as a distinct source; no subscription action by this app |
| Mountain Operations X feed | Official resort site links to the feed | Optional native X notification delivery if user wants, no unofficial API or scraping |
| Home Assistant Companion | User-controlled server may already aggregate lift/weather data | Optional later: send a narrowly scoped notification via existing Companion app; SlopeSpeak can consume that notification locally. Document generic example only; never embed a real server address, token or household data |

Sources: [Whistler Peak Live Pro](https://whistlerpeak.com/pro/), [WB lift status and alerts](https://www.whistlerblackcomb.com/the-mountain/mountain-conditions/terrain-and-lift-status.aspx), [My Epic app](https://www.whistlerblackcomb.com/my-epic-app.aspx). Exact source prices, current notification payloads and third-party data usage rights must be checked before implementation. No paid source is required by SlopeSpeak itself.

Lift preferences are configurable by resort and lift, not hardwired to this one resort. Starter example: Peak, Harmony, Symphony, Glacier, Seventh Heaven, Crystal, Showcase (names/IDs verified against the chosen feed). Choose opening, closing, hold/delay, reopening separately; suppress routine unchanged status and notification storms; announce e.g. "Whistler: Peak Express has opened" only for a verified transition and fresh source, not a prediction. For lost connection or stale/missing status, show unavailable; never represent it as closed/open or synthesize facts. Operational announcements may have priority above normal chat but must not override route/privacy rules.

Future FeedProvider contract: observe or refresh authorized source, normalize fresh events and snapshots, emit state transitions from a previously verified snapshot only, maintain last state/time and health without storing private message content. Initial snapshot is quiet; no changed-state event until baseline. Polling only with provider permission/documented APIs, conditional requests, rate limiting, exponential backoff, freshness limits and caching, and explicit opt-in. Android WorkManager periodic work is inexact (minimum 15-minute period), not reliable for real-time alpine openings; prefer actual push. For a direct feed integration, separate flavor or opt-in Internet capability with source-scoped credentials securely stored, no app-owned backend required. Offline core never depends on fetching a feed. No private resort accounts, staff group names, screenshots or credentials in public examples.

### Public feed investigation (2026-12-30)

- The resort's [legacy lift XML](https://secure.whistlerblackcomb.com/ls/lifts.aspx) returned HTTP 200 (text/xml), 29 lift records and a current update timestamp. Observed fields: mountain, LiftGUID, name, status, speed, avgspeed, waitstatusid and waitstatus; root has updated/friendlyupdated. This is a strong structured candidate for direct lift transition detection, not a guarantee of an officially supported or licensed integration. Validate timestamps and status semantics including STANDBY/UNKNOWN; do not silently equate a missing lift to CLOSED.
- The [Whistler Peak lift page](https://whistlerpeak.com/lifts/) redirects to whistlerlifts.com, whose browser requests [block-lifts-grid.php](https://whistlerlifts.com/block-lifts-grid.php) (HTML). The Android web view requests its own [lifts_main.php](https://whistlerpeak.com/livelifts/lifts_main.php?peakApp=android), then [block-live-lifts.php](https://whistlerpeak.com/livelifts/block-live-lifts.php?peakApp=android) (HTML). These are observed site-internal browser calls, not documented public integration APIs. They link to the official mountain operations X account; upstream server implementation is not visible.
- The [ops page](https://whistlerpeak.com/updates/) loads a script which fetches [operations_main.php?source=live](https://whistlerpeak.com/updates/operations_main.php?source=live). A one-time read returned HTTP 200, HTML bulletin rows with UTC timestamps and an X-Update-Day header. The upstream bulletin acquisition method is unverified. The home page also uses block-operations-lifts.php?bulletin=1. Don't assume all messages originate from X or that there is a supported feed for redistribution.
- The [temperature page](https://whistlerpeak.com/temps/) uses /temps/getWeatherData.php?station= (observed request pattern), /temps/block-temps-grid.php, and the home page calls snow-refresh.php. The site labels WB station observations separately from Open-Meteo modelled history and shows Epic-sourced snow. The forecast page presents RWDI, Open-Meteo and Snow-Forecast, among others. Peak Live Pro release notes describe comparing WB lightboard and Epic lift states, and identify the Epic snow report as Vail's API. The actual upstream Vail API endpoint is not established.
- Platform correction: [Peak Live Pro](https://whistlerpeak.com/pro/) currently advertises its free iOS App Store version; [the developer's Android listing](https://play.google.com/store/apps/developer?id=whistlerbrad) lists standard Peak Live, not Pro. Do not assume Pro alerts are available on Android. Check actual normal Android app notification features, My Epic and official text alerts before relying on them.

Recommendation: distinguish the resort's structured XML from Peak's rendered HTML; prefer the official XML for an optional direct lift adapter **if** permitted and maintained, with user-configured push/Home Assistant as an alternative. Validate provider terms and permission for automated use before establishing polling or publishing an adapter; publicly reachable is not synonymous with open data. [Resort website terms](https://www.whistlerblackcomb.com/Policies.aspx) limit reuse of website content. No ongoing polling, scraping, credentials or consumption of paid/private feeds has been authorized. A small user-controlled Home Assistant integration, if authorized later, can turn source transitions into Android notifications without adding network permission to the core app; direct phone updates need a supported source and an explicit active session, and WorkManager is not realtime. Keep WBOPS as a distinct textual source, separate from derived lift transitions, and deduplicate cross-source announcements conservatively.

## 6. Validation and delivery milestones

Implement one milestone at a time. Each milestone has an APK and explicit review gate; never claim physical Bluetooth behavior from an emulator alone. Estimate is AI-agent active time, excluding build/CI waits, approval and handset testing.

| Milestone | Scope and acceptance | Agent time |
| --- | --- | --- |
| M0 – feasibility spike | Android skeleton, synthetic event, permission/route diagnostics, offline TTS; test Chips 3.0 active, locked, disconnected, phone speaker, car/second headphone and screen off. Fail closed on uncertain route. Publish signed test APK only after synthetic checks. | 1–2h |
| M1 – useful reader | WhatsApp, Messenger, SMS/RCS and generic source adapters; app-wide defaults, automatic recent conversations, shared tags, exact deny and Work/Leisure overrides, arming tile, serialized queue/dedupe, diagnostics. Unit tests and controlled phone fixture from each app; Work group denied in Leisure and allowed in Work. | 3–5h |
| M2 – mountain alert sources | Verify available Android notification sources (My Epic, standard Peak Live, official SMS) with tester's consent; validate official XML integration permission and evaluate direct adapter versus user-controlled push; configurable WBOPS/lifts/zones; opening/closing/delay distinction, stale/dedup rules; test with synthetic scenarios then real incoming notifications. No scraping. | 2–4h |
| M3 – polish/reliability | Accessible UI, speaker/route/focus edge cases, reboots/permission revocation/battery handling, pause and skip, safe music ducking, diagnostics counters, regression tests and signed upgrade rehearsal. | 3–5h |
| M4 – optional extensions | Schedule provider, extra resort feed adapters, declarative rule export, verified headset controls/voice reply if desired. Implement only after separate prioritization and feasibility tests. | estimate per feature |

Approximate M0–M3: 9–16 AI-agent hours. Separate expected human review/testing: M0 15–30 min, M1 15–30 min, M2 real alert observation dependent on conditions, M3 15–30 min. CI/build elapsed time is measurable per run, initial dependency downloads may be much longer than cached builds. No release date implied.

CI: use pinned Gradle wrapper, JDK/SDK versions and dependency checks; PR lint, JVM rules tests, emulator UI/instrumentation tests; synthetic notification source fixture (no real messages), route/focus fakes and app process restart tests. Sign preview builds consistently using GitHub Actions secrets or authorized release keystore; never expose the key. Use semantic version and monotonically increasing versionCode, versioned APK asset with checksum and GitHub release page only after tests pass. Verify upgrade preserves settings and allowlists, doesn't auto-arm or replay older alerts; explicitly separate emulator versus physical verification. Publish a release only when authorized. Use USB or Android Studio wireless debugging to a development machine for device validation only with the tester's explicit pairing consent; revoke when done. Do not enable permissions remotely or inspect unrelated device data.

### Test matrix (minimum)
- Work-only group rule cannot fall through to broad allow; identical display names/unknown group identity fail closed; group summary with child messages, multi-message updates, duplicate repost, out-of-order and stale events.
- Permission denied/revoked, listener disconnected/reconnected, process death/reboot, offline TTS voice missing, notification text redacted, call, DND, silent notification, focus loss, background and lock screen.
- Selected headset versus speaker/second Bluetooth/car; connection but inactive route; disconnect and route switch mid-utterance; multi-output; active music must duck then recover on completion, cancellation and route loss without changing user volume; test audio with synthetic phrase only until route proven.
- Mountain first snapshot, unchanged state, closed-to-open and open-to-hold, stale/missing data, repeated provider updates and out-of-order status. Never announce a speculative status.
- UI: one-handed, large text, dark/light themes, TalkBack, clear visible state, no interaction during riding. No accidental speech after mode change or disarm.

## 7. Open decisions and defaults

Confirmed: manual Work mode first, Android/Kotlin, multiple messaging apps, conversation-specific rules, mountain ops/lift updates, public planning repository, music ducks during announcements and restores afterwards. Default: local-first, no backend/network in core; supported apps use brief alerts after explicit session confirmation. Unknown packages deny; missing stable IDs only allow a generic Brief alert when that source has no conversation overrides. Full messages require explicit source/tag/custom speech policy. Recent titles/IDs are RAM-only; user-defined overrides are local. To validate during M0/M1: reliable route on actual hardware, exact source notification fields, preferred speech length, whether user wants a timed Work-mode expiration; use explicit manual off until policy selected. Confirm an open-source license before publishing app code. Names and exact private chat selectors are configured on device only, not checked in.

## 8. Technical references

- [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService), [MessagingStyle](https://developer.android.com/reference/android/app/Notification.MessagingStyle), [Android conversations](https://developer.android.com/develop/ui/views/notifications/conversations)
- [TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech), [Voice](https://developer.android.com/reference/android/speech/tts/Voice), [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting), [AudioTrack](https://developer.android.com/reference/android/media/AudioTrack), [audio focus](https://developer.android.com/media/optimize/audio-focus)
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Quick Settings TileService](https://developer.android.com/reference/android/service/quicksettings/TileService), [WorkManager scheduling](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work), [ADB](https://developer.android.com/tools/adb)
