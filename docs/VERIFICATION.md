# Reading a SealView result

The status above the document is the reader's result. Page graphics are part of the file and can be misleading. A PDF can contain a green tick, a scanned signature or a question mark regardless of its actual signature status.

## What the apps check

Both readers check the original bytes before changing the preview. They look for a signature covering the entire file, check its cryptographic validity and build a certificate path to an accepted trust anchor. They check current validity and document-signing usage. A positive result applies to the reported signature. It does not certify every older signature in a multi-signed PDF.

- **Windows:** pyHanko validates the latest regular PDF signature, including its coverage and applicable modification policy. Trust material includes pinned CCA India 2022 and 2022 SPL roots and eligible Windows roots. The app also checks Windows' Disallowed store.
- **Android:** PDFBox reads the PDF and Bouncy Castle verifies a detached CMS signature. The app accepts supported SHA-256, SHA-384 and SHA-512 signatures with a path to a bundled CCA India root. The two editions have different trust stores and validation policies, so results can differ.

**Unverified** can mean missing certificates, unsupported encryption or algorithms, an expired certificate, an unsupported layout or changes after signing. A failure to establish trust alone does not prove fraud. A valid signer can also sign inaccurate content. Confirm the signer's identity and use the issuer's own service for current records.

## Automatic updates and revocation

Both editions include two signed CCA India lists published on 9 December 2026, with a next-update date of 15 January 2027. With automatic checks enabled, SealView checks for updates at launch and periodically while in use. A successful refresh is normally reused for 24 hours. Failed checks can retry sooner. No background service runs while the app is closed.

1. SealView checks the [2022](https://cca.gov.in/display_cert2022.php) and [2022 SPL](https://cca.gov.in/display_cert2022_SPL.php) CCA directories for new issuer certificates. A downloaded certificate must have the listed serial, CA signing authority, current validity and a signature from the corresponding bundled root. Online updates cannot add trusted roots.
2. It refreshes the signed [CCA India 2022](https://cca.gov.in/rw/resources/CCAIndia2022Latest.crl) and [2022 SPL](https://cca.gov.in/rw/resources/CCAIndia2022SPLLatest.crl) certificate revocation lists (CRLs). These cover issuing authorities. Downloaded lists must match their issuer, verify with its key, be current and pass date rollback checks.
3. When opening a trusted signature, SealView also checks available direct CRLs for the signer and intermediate issuers. Downloads use HTTPS and selected issuer domains. Some issuers offer only HTTP, OCSP, partitioned or unsupported lists. SealView does not send OCSP requests.
4. The apps check the project's latest stable GitHub release and offer to open the release page. They never install an update on their own.

**Checked against current lists** means each certificate below the trust anchor was checked against a signed list within its published validity window. A current cached list may be used. **Revocation incomplete** means some information was unavailable or stale, even if the signature itself passed. A known revocation blocks the green tick, including when it appears in an older cached list. Refresh and reopen the original after reconnecting. The last-update time applies to the CCA data, not to every individual signer.

Neither edition establishes historical validity at signing time, verifies identity documents against a government database, or validates QR codes.

## Privacy

PDF checks run locally. Android may use an app-private temporary file to render a PDF and removes its directory entry after opening it. Verification never uploads a PDF, password or document hash. GitHub, CCA India and supported certificate authorities receive ordinary request data such as your IP address. A request for a public revocation list can reveal which issuer or certificate group is relevant. No certificate serial is submitted for an individual lookup. Use the [offline setting](SETUP.md#updates-and-offline-use) to disable automatic network access. The creator link opens GitHub in a browser.

Print services, shared destinations and cloud storage providers you select can receive document contents. A marked copy is unlocked and unsigned. Store and share it accordingly.
