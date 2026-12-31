# M0: test on a real Pixel and Bluetooth headset

This preview cannot announce actual messages. It contains a local, harmless
speech test and a notification-listener connectivity probe. No app message
contents, sender identifiers, or notification history are read or persisted.
No network permission, microphone, SMS, contacts or location permissions.

1. Install the signed preview from GitHub over the previous preview. Leave
   Announcements off; the real reader is not available in M0.
2. Connect the helmet headset and choose it on Home. Allow SlopeSpeak's own
   notifications so the short foreground test and Stop action are visible.
   Use normal ringer mode and turn DND off for the controlled test.
3. Set Speech volume (defaults to 100%; changes SlopeSpeak audio only, not system or music volume). Tap Test headset now while stationary. The fixed phrase should be audible
   only in the selected headset. Check Diagnostics for actual route and offline
   voice status. If the result says no offline English voice, install one via
   Android's text-to-speech settings; no cloud voice fallback.
4. With music playing in the headset, start Test in 10 seconds and lock the
   screen. Listen for music ducking and returning after the synthetic phrase.
   Test again with the phone unlocked but app backgrounded.
5. While the test waits, disconnect the headset or switch to another output.
   No phrase should play. Reconnect and reselect explicitly. If audio is
   audible anywhere unexpected, stop testing and report the scenario. The
   probe checks routing of its own AudioTrack, but even preferred devices can
   change; this test is not evidence of absolute privacy during route races.
6. In Diagnostics open Notification access settings. Android grants listener
   access to all app notifications: enable SlopeSpeak only if comfortable.
   If sideloaded Android restricts this setting, use the app-specific setting
   only if you trust this APK; do not weaken device-wide settings.
   On return confirm Granted and connected, then tap Send test notification.
   Synthetic notifications received should increase. Try disabling access:
   permission and connection status should reflect the change. The listener
   never extracts other app payloads or speaks anything.
7. Report the Pixel version, selected headset, whether the synthetic phrase
   was audible, duck/restore and lock-screen results, and non-sensitive
   diagnostic state. Do not share actual message screenshots.

M1 (real conversation allowlisting, Work/Leisure rule evaluator, queue,
deduplication and arming) remains gated on M0 hardware feedback.
Android 36+ reports all current AudioTrack routes; older versions report a
single current route, so this M0 synthetic-only probe does not establish
safety for private content on older Android. No background work starts
automatically or on process restart.
