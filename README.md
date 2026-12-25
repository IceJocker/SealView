# SealView

**Read, verify, save and print PDFs on Windows and Android.**

Created by [IceJocker](https://github.com/IceJocker) · [Release notes](https://github.com/IceJocker/SealView/releases/tag/v1.1.0) · [Installation guide](docs/SETUP.md) · [How verification works](docs/VERIFICATION.md)

| Download SealView v1.1.0 | Requirements | SHA-256 |
| --- | --- | --- |
| **[Download for Windows PC (.exe)](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Windows-x64-Setup.exe)** | Windows 10 or 11, x64 | [Windows checksum](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Windows-x64-Setup.exe.sha256) |
| **[Download for Android (.apk)](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Android.apk)** | Android 8.0 or later | [Android checksum](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Android.apk.sha256) |

Run the Windows installer or tap the APK in Android Files. Windows may show an unknown-publisher warning because the installer is unsigned. The APK is signed by the project and distributed directly through GitHub.

<a href="https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Android.apk"><img src="docs/android-qr.png" width="155" alt="Scan to download the SealView Android APK from this GitHub release"></a>

**Scan with your phone** to download the Android APK. The PC can be turned off.

## New in 1.1

Install this update once if you use 1.0. Both apps now check daily while in use for new issuer certificates, signed revocation lists and GitHub releases. **Updates** shows when CCA data was refreshed and lets you turn off online checks or refresh manually. The apps never install software automatically.

PDFs and passwords stay on your device during verification. [Read what gets requested online](docs/VERIFICATION.md#privacy).

![Windows Updates panel with automatic checks, manual refresh and GitHub release options](docs/screenshots/windows-updates.png)

## What does the green tick mean?

Open the **original signed PDF** and read the status bar. A green tick means the app verified a signature covering the file against a trusted certificate chain. Check that the displayed signer matches the issuer you expect. For example, if someone sends you a digitally signed e-Aadhaar, check the issuer before relying on it.

**Revocation incomplete** means at least one certificate lacks a current supported list. Check with the issuer before relying on that signature. SealView is an independent reader. It does not query UIDAI, validate an Aadhaar number, read a secure QR code or establish whether the document's claims are true. An unsigned scan can still be opened and printed.

## Windows screenshots

[![SealView showing the signer and green tick for a signed demonstration report](docs/screenshots/windows-reader.png)](docs/screenshots/windows-reader.png)

| Open or drop a PDF | Same report without a signature |
| --- | --- |
| [![Windows file drop area](docs/screenshots/windows-home.png)](docs/screenshots/windows-home.png) | [![Unsigned PDF warning](docs/screenshots/windows-unsigned.png)](docs/screenshots/windows-unsigned.png) |

Captured in version 1.0 with a fictional report. The signing example uses a temporary test certificate trusted only for the demonstration. Neither build includes the test trust anchor. Version 1.1 adds revocation information and an Updates control.

## Android quick guide

[![Illustration of opening a file, inspecting the signer and saving a copy in SealView on Android](docs/android-guide.png)](docs/android-guide.png)

Illustrated walkthrough of version 1.0. The issuer list button is now called **Updates**. Tap the status bar for signer details. Pinch to zoom, double-tap to fit or enlarge, and swipe between pages when fitted.

## Features

| | Windows | Android |
| --- | --- | --- |
| Open a PDF | Open, drag and drop, desktop shortcut, File Explorer **Open with** | Files, **Open with**, **Share**, supported drag and drop |
| Password-protected PDFs | Yes | Yes, up to 32 MB per PDF |
| Offline signature check | CCA India and eligible Windows trust roots | CCA India |
| Revocation information | CCA and supported signer lists, offline cache | CCA and supported signer lists, offline cache |
| Save | Exact copy or supported marked copy | Exact copy or supported marked copy |
| Print | Current page or all pages | Android print service, current page or all pages |

**Keep the original.** An exact copy preserves the signature and password. When a verified PDF uses supported layered signature artwork and allows printing, SealView can also save an image-based copy with the tick in the signature box. That copy has no added footer, no password and no embedded signature. A visible tick in a PDF can be copied. Verify the signed original whenever authenticity matters.

## Documentation

- [Install, update, print and troubleshoot](docs/SETUP.md)
- [Verification limits, privacy and certificates](docs/VERIFICATION.md)
- [Build and test both applications](docs/DEVELOPMENT.md)
- [Release history](CHANGELOG.md) · [Credits and dependencies](CREDITS.md) · [Security reporting](SECURITY.md)

Original SealView code © 2026 [IceJocker](https://github.com/IceJocker), released under the [MIT License](LICENSE). Third-party components retain their own licenses.
