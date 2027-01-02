# SlopeSpeak 🎧

A proposed Android notification-to-speech app for selected messages and mountain updates, designed for headphones and pocket-first use.

**Status: M2 opt-in mountain alerts and direct lift-feed preview.** Manual mode and exact conversation rules, offline speech, user-armed foreground sessions, one-tap ride start with headset route verification, and notification diagnostics. Physical validation is still needed. See [M1 reader test](docs/M1_READER_TEST.md).

## What it will do

- Speak selected WhatsApp, Messenger and SMS/RCS notifications without opening the phone.
- Automatically list installed known messaging apps and suggest additional apps from conversation notifications during a verified ride. New sources are ignored until enabled; package scope stays local. Filter by source, conversation, sender, keywords and context. Manual Work/Leisure mode keeps selected work conversations quiet off shift.
- Use a chosen Bluetooth audio device; fail silent when the output cannot be verified.
- An optional, permission-based WB structured lift feed observes selected changes during active rides; 30-second or 1/2/5/10/15/30/60-minute polling with one-minute default, silent baseline and backoff. See [M2 mountain alert test guide](docs/M2_MOUNTAIN_TEST.md).
- Run the core reader locally with offline speech, no backend, login, ads, tracking or stored message history.

## Builds

[GitHub Actions](https://github.com/davidhayesbc/SlopeSpeak/actions) · [APK releases](https://github.com/davidhayesbc/SlopeSpeak/releases) · [Release and signing setup](docs/RELEASE_SETUP.md)

Home, Rules and Diagnostics support a manual Work/Leisure mode and explicit reader session. Choose your headset and tap Start ride. A harmless ready announcement verifies the audio route, then enables fresh notifications automatically. No repeated test session. Copy diagnostics exports only status and counters. See [the M1 reader test checklist](docs/M1_READER_TEST.md). The preview release is gated on a dedicated persistent key, successful tests and verified signature.

## Plan

[Implementation plan](docs/IMPLEMENTATION_PLAN.md) covers architecture, sources, privacy, rule precedence, UI, API constraints, milestones, estimated AI-agent time and acceptance criteria.

[Agent instructions](AGENTS.md) describe development and validation guardrails.

This is an independent project, not affiliated with any resort or notification provider. Actual Android notification metadata and Bluetooth routing must be validated on hardware. The public repository contains only generic examples, not personal group names, messages or credentials. License selection is pending before implementation.

Rules now use app-wide brief-alert defaults after explicit headset confirmation, automatic recent conversations, and shared Work/Important/Muted tags. See docs/M1_READER_TEST.md for the test and privacy limits.
