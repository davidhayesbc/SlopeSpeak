# SlopeSpeak 🎧

A proposed Android notification-to-speech app for selected messages and mountain updates, designed for headphones and pocket-first use.

**Status: planning only.** No APK or production implementation yet.

## What it will do

- Speak selected WhatsApp, Messenger and SMS/RCS notifications without opening the phone.
- Filter by source, conversation, sender, keywords and context. Manual Work/Leisure mode keeps selected work conversations quiet off shift.
- Use a chosen Bluetooth audio device; fail silent when the output cannot be verified.
- Read optional mountain operations and selected lift changes from supported push notifications.
- Run the core reader locally with offline speech, no backend, login, ads, tracking or stored message history.

## Plan

[Implementation plan](docs/IMPLEMENTATION_PLAN.md) covers architecture, sources, privacy, rule precedence, UI, API constraints, milestones, estimated AI-agent time and acceptance criteria.

[Agent instructions](AGENTS.md) describe development and validation guardrails.

This is an independent project, not affiliated with any resort or notification provider. Actual Android notification metadata and Bluetooth routing must be validated on hardware. The public repository contains only generic examples, not personal group names, messages or credentials. License selection is pending before implementation.
