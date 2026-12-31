# M1 app defaults and conversation tags

Test while stationary on an Android 16 or newer Pixel with harmless messages.
The reader remains off whenever the process restarts; no real message text or
synthesized audio is persisted. The notification-only reader has no Internet permission.

1. Install the signed preview from the release page. Open Diagnostics and grant
   Android notification access plus permission for SlopeSpeak's own notifications.
   This is broad OS access; the reader processes supported message apps only in
   an explicitly armed, confirmed session.
2. Rules > Apps: WhatsApp, WhatsApp Business, Messenger and SMS/RCS start at
   Brief alert (app name only), without adding conversations. Ignore disables
   every rule for that app; choose Sender only or Short message explicitly.
   Existing Preview 17 individual overrides keep their original mode and style.
3. Home: select the Bluetooth headset and Work or Leisure, then Arm reader.
   Tap Test notification in 10 seconds and lock the phone. Only if the harmless
   notification plays through the chosen headset, unlock and tap I heard it -
   enable notifications. Test disconnect/switch mid-phrase using only synthetic
   speech; Android routing callbacks can race, so hardware testing is essential.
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
6. Confirm stale, duplicate, own, media-only, hidden and suspected credential
   notifications do not play. Revoke access or disconnect the headset and
   confirm the session stops. Mode changes disarm and require explicit rearming.
   The Quick Settings tile stops a session or opens the app, never auto-starts.
   Sessions expire after two hours. Music should duck and recover.
7. Check rules persist on restart and app update, the reader is off, and no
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