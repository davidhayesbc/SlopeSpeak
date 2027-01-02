# M1 app defaults and conversation tags

Test while stationary on an Android 16 or newer Pixel with harmless messages.
The reader remains off whenever the process restarts; no real message text or
synthesized audio is persisted. Normal notification reading remains offline; only the separately enabled WB live lift source uses Internet during a ride.

1. Install the signed preview from the release page. Open Diagnostics and grant
   Android notification access plus permission for SlopeSpeak's own notifications.
   This is broad OS access; the reader processes supported message apps only in
   an explicitly started ride with verified playback route.
2. Rules > Apps: WhatsApp, WhatsApp Business, Messenger and SMS/RCS start at
   Brief alert (app name only), without adding conversations. Ignore disables
   every rule for that app; choose Sender only or Short message explicitly.
   Existing Preview 17 individual overrides keep their original mode and style.
3. Home: a sole connected headset is selected automatically. If several are connected, select the intended one (or a remembered exact preference). Choose Work or Leisure, then Start ride. It never starts by connection alone.
   Hear "SlopeSpeak ready" in the selected headset; then Announcements on.
   No manual test session. The startup phrase and each announcement verify
   the actual output while muted before supplying audible samples. If Android
   exposes a stable non-placeholder audio device address, a local hash
   remembers the preferred headset; this is not a route authorization. You
   can forget the preference. Use Diagnostics > Play sample (including delayed
   sample for locked screen) to verify disconnect/switch behavior with harmless
   speech. Hardware testing is still essential; routing can change abruptly.
   Home > Voice > Play sample auditions a fixed offline phrase through the current
   media output without headset or notification permissions. It is not a headset
   routing or gain test; stop/dismiss the dialog to stop playback. Verify it before
   pairing a headset, and use Diagnostics for the guarded headset check.
4. Receive harmless new messages in the supported apps without discovering each
   conversation. Brief alerts should speak only the app. Rules > Chats lists
   recent eligible conversations while a confirmed session runs. Mark one Work,
   one Important and one Muted. App default removes an override. Custom keeps an
   individual mode and speech style. Only selected overrides persist; recent
   titles and IDs are bounded to 48 in memory and can be cleared.
5. Rules > Tags: Work applies only in Work, Muted always denies, and Important
   defaults to both modes. Work/Important speech may inherit the app default or
   be changed once for all conversations with the tag. Important mode is
   configurable. An exact override never falls back to a broad allow.
   Edits cancel current and queued real announcements; new messages use the
   updated policy. Confirm a muted message does not speak, Work is silent in
   Leisure and read in Work, and untagged messages follow the default. Test
   changing an app to Ignore; all of its conversations must be silent.
6. Send two harmless normal messages, then a long string of nonsense characters, then another normal message. If synthesis fails or exceeds the ten-second audio limit, only that announcement is skipped, with a fixed diagnostic reason. Announcements stay on for the next fresh message if route/context remain valid. Confirm stale, duplicate, own, media-only, hidden and suspected credential
   notifications do not play. Revoke access or disconnect the headset and
   confirm the session stops. Mode changes clear pending and active speech immediately and apply the new
   policy to fresh messages. The Quick Settings tile stops a session or opens
   the app, never auto-starts. Rides expire after eight hours. Music should duck
   and recover. Diagnostics has a Copy diagnostics button that copies fixed
   status/reason strings, counts and source modes, not message text, aliases,
   device names or identifiers.
7. Home > Voice: choose an installed offline English voice, play sample through selected headset, and check the same voice during a ride. Automatic prefers device locale and voice quality; missing voice uses an eligible local fallback. Changes disabled during ride/sample. Speech volume 10-300%, default 120%; old quieter settings stay unchanged, legacy 100% upgrades to 120%. Above 100% applies soft peak limiting to PCM only. Test music duck/restore and headset audibility without changing system volume.
8. Check rules persist on restart and app update, the reader is off, and no
   backlog is read. The recent list is intentionally not a message history.

Known limits: supported message packages must expose a readable MessagingStyle
child. A stable Android shortcut/conversation-specific channel ID is needed
for tagging or sender/message speech. Missing IDs are eligible for an app-only
brief alert only when the app default is Brief and that source has no
conversation overrides. Once a rule is configured, unidentified notifications
for that source fail closed to avoid bypassing Work or Muted. Diagnostics
counts untaggable alerts. Never substitute an ambiguous title or generic
channel as conversation identity.
Notification metadata varies by originating app; actual phone
validation is required. No full message history, cloud AI, replies or direct
mountain feeds. Secret/low-importance, cross-profile, stale, summary, duplicate,
media-only and suspected credential text are suppressed. Heuristics cannot
identify all secrets: leave message text off for sensitive conversations.
Physical route/lock screen verification is not implied by emulator CI.
Android 29-35 retain the M0 synthetic test; actual reader needs Android 36.
## Diagnosing notification posts with no speech

An app notification callback may be a group summary, ongoing service notification or another event, rather than an incoming message. Copy diagnostics distinguishes all supported messaging-app posts from eligible message candidates and announcements played (including mountain alerts). It gives fixed per-app rejection reasons, not chat names, titles, message bodies, notification keys or identifiers. A missing category or social category is not itself a denial; it must still have the explicit, fresh MessagingStyle child and pass the existing profile, visibility, ranking, conversation ID, Work/Muted, sensitive-text and route rules. No plain title/text fallback. Group summaries, ongoing and secret notifications are still ignored and reported separately. Test a new harmless individual message and a group message while stationary, then verify Work-tagged and Muted chats remain silent in Leisure.
Speech gain above 100% has an adjustable maximum of 300%, default and saved values unchanged. Compare the ready phrase after stopping and starting the ride at two settings, or use Diagnostics > Play sample with the headset selected; the voice picker is a voice audition only. Increase gradually at a safe listening level. Copy diagnostics reports Last prepared speech (requested percent and estimated signal-level RMS change, not measured headset loudness or music ducking). Peak limiting never reduces an existing sample when requesting amplification, and no new full-scale peaks are introduced. System/music volume is not changed.

Rules > Apps: Announce group name can be turned on or off per source (on by default for WhatsApp/WhatsApp Business). Sender only and Short message include safe explicit group title when Android exposes a real group MessagingStyle and stable conversation ID. Brief alerts stay app-only; hidden/unsafe/ambiguous group titles are omitted. Rules > Chats: find by display name or app and optionally Groups only. Tag a group Work or Muted using the stable conversation ID, never by name alone; matching names remain independent. Only explicitly configured group rules/alias/type persist; recent titles and search text remain in memory. Test a real group and individual message, toggle group name off, and preserve Work/Muted behavior.
