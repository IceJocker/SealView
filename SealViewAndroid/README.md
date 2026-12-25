# SealView for Android

Copy `SealView.apk` to a phone running Android 8 or newer. Tap the APK in Files to install. If prompted, temporarily allow Files to install this APK and turn that permission off afterward. Android may restrict installation on managed devices.

- Open PDFs up to 32 MB via **Open**, Android **Open with**, **Share**, or single-file drag-and-drop on supported devices. A locked PDF prompts for its password.
- Swipe when fitted to change pages. Pinch, double-tap, drag to pan or use the zoom buttons. Tap the status bar for signer details.
- **Save** makes an exact copy. For a verified PDF with a supported layered signature and printing permission, choose a marked copy to retain the green tick in the signature box without a footer. This image-based copy is unsigned and unprotected. Retain the original.
- **Print** sends the current page or all pages to the Android print service. Printers, cloud print services and storage destinations you choose can receive document content.

## What gets checked

This Android edition checks a detached PDF signature covering the complete file, using SHA-256/384/512, CMS signature verification, certificate usage and current PKIX trust to the bundled CCA India 2022 roots. It loads the issuer certificates included in the app. It checks cached CCA issuer revocations. Review the issuer and signer yourself. The app does not query UIDAI, validate Aadhaar numbers, verify QR codes, use Windows trust settings, or perform historical timestamp validation or the full desktop pyHanko policy checks. Offline or stale lists may miss revocations. Some genuine documents may show as unverified.

**Updates** appears when no PDF is open. By default the app checks CCA India certificate directories, signed lists and GitHub releases daily while in use. It requests supported public signer revocation lists when opening trusted signatures. No PDF or password is uploaded. **Revocation incomplete** warns that at least one current list could not be checked. Use **Updates** to turn off automatic network access or run a one-time refresh. See [scope and privacy](../docs/VERIFICATION.md).

## Build and test

Windows PowerShell, JDK 17, Android SDK platform 35 and Build Tools 35.0.0. `setup.ps1` prepares the temporary tool directory with checksum-pinned downloads. If the Microsoft JDK download has changed, supply an extracted JDK 17 under `%TEMP%\opencode\sealbuild\jdk-17...`. `build.ps1` packages the Java code, PDFBox Android and Bouncy Castle with aapt2, javac and D8 and verifies the signed APK. The local signing key and Windows-protected password are under `%LOCALAPPDATA%\SealViewSigning`. Keep both private and preserve access to the Windows account for updates. A differently signed APK cannot update this installation in place.

`test.ps1` uses the Windows reader's Python environment to create temporary synthetic documents and runs JVM checks of signature validation, altered files, trust, revocation list authentication and layered signature rendering data. Test certificates and sample files are excluded from the app. These are host checks, not Android device tests.
