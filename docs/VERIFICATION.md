# Reading a SealView result

The status above the document is the reader's result. Page graphics are part of the file and can be misleading. A PDF can contain a green tick, a scanned signature or a question mark regardless of its actual signature status.

## What the apps check

Both readers check the original bytes before changing the preview. They look for a signature covering the entire file, check its cryptographic validity and build a certificate path to an accepted trust anchor. They check current validity and document-signing usage. A positive result applies to the reported signature. It does not certify every older signature in a multi-signed PDF.

- **Windows:** pyHanko validates the latest regular PDF signature, including its coverage and applicable modification policy. Trust material includes pinned CCA India 2022 and 2022 SPL roots and eligible Windows roots. The app also checks Windows' Disallowed store. There is no live revocation request.
- **Android:** PDFBox reads the PDF and Bouncy Castle verifies a detached CMS signature. The app accepts supported SHA-256, SHA-384 and SHA-512 signatures with a path to a bundled CCA India root. The two editions have different trust stores and validation policies, so results can differ.

**Unverified** can mean missing certificates, unsupported encryption or algorithms, an expired certificate, an unsupported layout or changes after signing. A failure to establish trust alone does not prove fraud. A valid signer can also sign inaccurate content. Confirm the signer's identity and use the issuer's own service for current records.

## Issuer list updates

Android includes two signed CCA India lists published on 9 December 2026, with a next-update date of 15 January 2027. Close the PDF and select **Update issuer lists** to refresh them. After confirmation, SealView downloads [CCA India 2022](https://cca.gov.in/rw/resources/CCAIndia2022Latest.crl) and [CCA India 2022 SPL](https://cca.gov.in/rw/resources/CCAIndia2022SPLLatest.crl). It checks each list's issuer, signature and dates before caching it.

These lists cover certificates revoked by those roots. They do not provide live individual signer status. Offline lists can become outdated. Neither edition establishes historical validity at signing time, verifies identity documents against a government database, or validates QR codes.

## Privacy

PDF checks run locally. Android may use an app-private temporary file to render a PDF, and removes its directory entry after opening it. Android list updates request the same public files for all users. CCA India receives ordinary connection information such as the IP address. The update requests contain no PDF bytes, passwords, signer information or identity numbers. The creator link opens GitHub in a browser.

Print services, shared destinations and cloud storage providers you select can receive document contents. A marked copy is unlocked and unsigned. Store and share it accordingly.
