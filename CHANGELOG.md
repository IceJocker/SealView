# Release history

## [1.1.0](https://github.com/IceJocker/SealView/releases/tag/v1.1.0) · 25 December 2026

- Daily updates for issuer certificates and signed CCA India revocation lists while the app is in use. Trust roots remain fixed.
- Supported signer list checks over HTTPS with local caching. A known revocation blocks verification. A missing or stale list gives an explicit warning.
- Last CCA refresh and next list update dates, manual refresh and an offline switch.
- In-app notifications for new stable GitHub releases. Downloads and installation remain under your control.
- Background signature checking on Windows and tests for offline operation, updates, revocations and rejected rollbacks.

Version 1.0 users need to [install this update manually](docs/SETUP.md). The Android package retains the original signing certificate.

## [1.0.0](https://github.com/IceJocker/SealView/releases/tag/v1.0.0) · 25 December 2026

First public Windows and Android release.

- Offline checks of embedded PDF signatures, with signer information and explanations of verification failures.
- Password prompts, zoom, page navigation, exact copies and printing.
- Green tick in supported layered signature fields, with optional unsigned visual copies and no extra footer.
- Windows x64 installer with optional desktop shortcut and File Explorer integration.
- Android file picker, share and open handlers, touch navigation and optional CCA issuer list refresh.

See [verification limits](docs/VERIFICATION.md) and [installation instructions](docs/SETUP.md).
