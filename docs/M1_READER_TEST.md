# M1 selected conversation reader preview

Start with a stationary test on a Pixel running Android 16 or newer. Use only
harmless sample messages until the notification and headset paths are verified
on your own hardware. No message content is logged or persisted by SlopeSpeak.
The installed offline English TTS engine is used for local synthesis.

1. Install the signed preview from the release page. The app is OFF after launch
   or process restart. Keep your previous speech volume; no extra boost was added.
2. Open Diagnostics. Enable SlopeSpeak in Android Notification access settings
   yourself. This is a broad permission; the reader ignores other apps and
   disallowed conversations, and processes selected message text only after an
   explicit armed session and rule. If Android blocks the setting on a sideloaded
   app, assess the app-specific restricted-setting prompt; never weaken
   device-wide security. Allow SlopeSpeak to show its own notifications too.
3. Open Rules. Choose WhatsApp, WhatsApp Business, Messenger or SMS/RCS, and tap
   Discover conversation. While the 60-second discovery is open, receive a new
   harmless message in that app. Select the matching title; the app requires a
   stable Android shortcut/conversation ID, not just a same-named group. No
   ID exposed, muted notification, summary or unsupported payload means no
   readout; no guessing or direct chat access. Add only conversations you
   actually want. New rules are Off until you choose Both modes, Work only or
   Leisure only. Default Brief alert announces only the app. Sender only and
   Short message are explicit choices; don't select private/sensitive chats.
4. Home: choose the Bluetooth headset, Work or Leisure, and Arm reader.
   A visible foreground session starts in **test-only** mode. Tap Test
   notification in 10 seconds, lock the phone while stationary, and listen.
   The actual notification listener must receive the self-posted harmless
   notification after lock and hand it to the active reader session. The
   audio engine uses in-memory synthesis, transient ducking, silent route
   validation and short streaming writes after actual route confirmation.
   Unlock and confirm that you heard it in the selected headset before pressing
   I heard it — enable selected messages. If test status is incomplete or
   playback is wrong, stop; no actual text is enabled.
5. While stationary, repeat a synthetic test and disconnect or switch output
   during speech to check for speaker leakage. The service should stop;
   re-arm explicitly. Android can reroute before an app sees callbacks, so
   one test cannot prove absolute privacy. Keep real readouts brief until
   you have tested this on the actual headset; do not use confidential messages.
6. After an explicitly verified session, send harmless sample messages from
   each selected conversation, one allowed Work-only group and an unselected
   conversation, while locked. Confirm only the selected rules fire, music
   ducks and resumes, repeat notification updates don't replay, and changing
   mode or revoking permission stops the session. Check diagnostics for
   generic skipped/played/queue state only. No real screenshots needed.
7. Optional: add the SlopeSpeak Quick Settings tile using Android's own edit
   screen. It stops an active reader; when inactive, it opens the app for
   explicit device selection and arming. It never silently starts the service.
   Sessions stop after two hours or on audio context/permission loss and do not
   auto-restart. No background foreground-service startup is attempted.

Known limits: only explicitly allowlisted stable IDs and MessagingStyle
notifications from the four message packages; no generic fallback from raw
title/body guesses, no full history, no direct live feed, no replies or cloud
AI. Secret/low-importance, cross-profile, stale, duplicate, unsupported,
media-only and suspected code/credential payloads are suppressed. Heuristics
cannot identify all secrets; don't select a sensitive conversation. No message
text, audio, notification history or contact data is sent externally or written
to files by the app; selected rules and titles remain in app-private preferences.
Audio focus, Bluetooth routing, locked-event and per-app payload behavior are
physical-device gates, not guaranteed by CI. Android 29–35 retain the M0
synthetic headset test; real notifications require Android 36 route enumeration.
Mountain sources are M2.
