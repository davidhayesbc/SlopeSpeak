# M2 — Mountain notifications preview

This is the notification-based milestone, not a direct resort feed. The app has no Internet permission, does not poll, does not sign into resort accounts, and cannot make an in-app alert into an Android notification. Android 16+ and a verified headset ride are still required. All mountain sources start **Off**.

## Setup and phone test

While stationary:

1. Install the signed preview from its GitHub release page; preserve the existing app/settings.
2. In My Epic select Whistler Blackcomb, enable relevant resort notifications in the source app and Android settings. Peak Live Android is a separate optional source; enable its notifications if offered. The standard Android app's push availability is not confirmed. Android Notification History can verify that an alert actually arrived; an item in an in-app alert bell/feed is not enough. Do not send private screenshots or raw notification bodies in diagnostics.
3. In SlopeSpeak > Rules > Mountain alerts, set My Epic and/or Peak Live to Both modes, Work only, or Leisure only. Choose operations/alpine zone alerts and which explicit lift states (open/reopened, closed, hold/delay) and alpine lifts to hear. Off silences that source; other messaging rules are unchanged.
4. Connect the intended headset and Start ride. Confirm the ready phrase. Existing notifications are not replayed. When a real source notification arrives, listen for the source-labelled announcement. Check diagnostics for mountain received/queued and fixed suppression reasons; unknown format means the notification was not recognized. If there is no arrival, inspect Android notification history while stopped. Do not claim per-lift push coverage from the app's in-app feed.
5. Verify both modes, disabled source, unselected lift, closure and hold if observed. Repeat identical alerts should not play again during the same ride unless the lift reports a different recognized state. With Open/reopened selected alone, a fresh explicit closure or hold for a selected lift stays silent, invalidates older queued or active speech for that lift, and allows a subsequent reopening to play once. Other lifts and normal messages are unaffected. Test the previously confirmed messages, recovery and voice settings using [M1 checklist](M1_READER_TEST.md).
6. For the official resort SMS service, opt in yourself if desired (message rates may apply); use SMS/RCS app rules and tag the verified conversation in Chats. No auto-subscription, short-code assumption, SMS interception or special bypass. Staff chats use the existing Work tag.

## Adapter contract and limits

Verified Android package identities: [My Epic](https://play.google.com/store/apps/details?id=com.vailresorts.epicmix), [Whistler Peak Live](https://play.google.com/store/apps/details?id=io.gonative.android.eobkdz). My Epic [advertises mountain alerts](https://www.whistlerblackcomb.com/my-epic-app.aspx) but exact Android notification formats and per-lift push delivery are unverified. [Peak Live Pro](https://whistlerpeak.com/pro/) lists customizable push alerts for iOS; neither Android Pro nor equivalent standard-app push alerts are established. [Official WB operations](https://www.whistlerblackcomb.com/the-mountain/mountain-conditions/terrain-and-lift-status.aspx) lists SMS updates. SlopeSpeak never reads in-app feeds or private accounts.

Current classifier is intentionally conservative, with fabricated contract tests (not captured real notifications). Examples:

- Title “Whistler Blackcomb: Lift update”, body “Glacier Express is now open” → My Epic reports Glacier Express open (only if enabled/selected).
- Title “Whistler Blackcomb: Glacier Express”, body “On hold” → My Epic reports Glacier Express on hold.
- Title “WBOPS”, body “High winds are affecting mountain operations.” → short source-labelled bulletin.
- Explicit alpine zone title and short complete body → source-labelled zone bulletin.
- “Glacier Express may open soon”, conflicting statuses, multi-lift bulletins, long messages, hidden content, unrelated promotions/account/lessons, unknown layouts and unverified other-resort notifications → ignored. No app-wide fallback, no claim that an unknown notification means a lift is closed, and no direct transition prediction.

Lift names are a starter Whistler Blackcomb catalogue. Change the selection freely; other resorts/catalogue adapters are future work. A status announcement relays an explicit notification; it does not independently verify live status or imply a previously observed transition. Never use alerts instead of lift signs or patrol guidance. Freshness is tied to the ride/rules and posted notification timestamps. Duplicate lift status across sources and identical operations text are suppressed in bounded RAM, as are stale events. No body, device identifier, personal data or raw payload in exported diagnostics. Existing route, audio-focus, interruption, permission and queue guards still apply. Synthesis failures skip only the failed event when safe.

Future: consider authenticated or public structured sources only after verifying permitted use and actual source reliability. Keep direct polling optional and independent of the offline reader. A user-authorized Home Assistant push can be explored separately. No new network capability in this milestone.
