# Install and use SealView

[Windows](#windows) · [Android](#android) · [Troubleshooting](#troubleshooting) · [Downloads](../README.md)

## Windows

1. Download [SealView for Windows x64](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Windows-x64-Setup.exe). No Python installation is required.
2. Check the file hash below. This release does not have an Authenticode certificate. If you do not trust the file, stop and review the [source build instructions](DEVELOPMENT.md).
3. Run the installer. Choose whether to create a desktop shortcut and register **Open with**. Installation is for the current user and leaves your default PDF reader unchanged.
4. Start SealView, drop a PDF onto the window or use **Open PDF**. In Explorer, right-click a PDF and choose **Open with → SealView**. Windows may list it under **Choose another app**.

| Action | Shortcut |
| --- | --- |
| Open PDF | Ctrl+O |
| Previous or next page | Left or right arrow |
| Save a copy | Ctrl+S |
| Print | Ctrl+P |

Use **−**, **Fit** and **+** to adjust the page. To remove the installed app, open **Settings → Apps → Installed apps → SealView → Uninstall**.

## Android

1. On the phone, download the [signed APK](https://github.com/IceJocker/SealView/releases/download/v1.1.0/SealView-v1.1.0-Android.apk) or scan the [download QR code](android-qr.png).
2. Open the download in Files. If you trust the source and Android asks, allow that app to install this package. Turn the permission back off afterward. Managed devices can restrict APK installation.
3. Choose **Install** or **Update**, then **Open**. Use the file picker, or select a PDF in another app and choose **Share → SealView** or **Open with → SealView**.
4. Tap the status bar to read the result. Close the PDF to see **Updates** and the last CCA refresh time. [See what it checks](VERIFICATION.md).

The package ID is `in.sealview.reader`. Install future releases over the current app to retain the cached lists. Android checks that the signing key matches. If Android reports a mismatch, stop and check the download source.

## Updates and offline use

On Windows, click **Updates** at the bottom of the window. On Android, close the PDF and tap **Updates**. Choose **Check now** to contact CCA India and GitHub immediately. Reopen a document after refreshing so it is checked again. The date alongside CCA describes the most recent complete refresh of issuer data. The next date is the earliest expiry of the two root lists.

Automatic checks are enabled by default. Clear **Automatic updates and online revocation checks** for local-only verification on future checks. An in-progress request may finish. **Check now** still performs a one-time refresh. Previously downloaded public certificates and lists remain available offline.

When a newer stable version is available, open the GitHub release from SealView and download the matching installer. Close the old Windows app before running Setup. On Android, choose **Update**. Version 1.0 users need to download 1.1 manually to start receiving notifications.

## Save and print

Choose **Save** and give your copy a new name. If SealView offers a marked copy, choose **No** on Windows or **Exact copy** on Android to preserve the cryptographic signature. Choose **Yes** or **Marked copy** only for a visual record that anyone with access to the file can read.

Choose **Print**, then select the current page or the whole document. Use the system print service on Android or the installed printer list on Windows. Print-to-PDF produces a rendered copy. Never replace the original with it.

## Check your download

In PowerShell, from the download folder:

```powershell
Get-FileHash .\SealView-v1.1.0-Windows-x64-Setup.exe -Algorithm SHA256
Get-FileHash .\SealView-v1.1.0-Android.apk -Algorithm SHA256
```

Compare the relevant result with the [release checksums](https://github.com/IceJocker/SealView/releases/tag/v1.1.0). A matching hash confirms you received the published bytes. Android APK signing certificate SHA-256:

```text
5519818ae20908ce33dab4292e6a75f60d0833531d1f0378ddb87829d40a780e
```

## Troubleshooting

| Symptom | What to try |
| --- | --- |
| Yellow question mark on the page | Read the status bar. Some PDFs contain a static graphic that never changes. |
| No option for a marked copy | Check the signature result, permission to print and signature layout. Flat graphics and unsupported layouts cannot be updated. |
| Missing issuer or expired certificate | Check the device date and download the original PDF again from the issuer. Ask the issuer for a current signed copy. |
| No embedded signature | A scan, screenshot or printout cannot carry the original PDF signature. Request the signed file. |
| PDF won't open on Android | Check the 32 MB limit, password and storage access. Try the original download on Windows. |
| Printer missing | Enable a print service on Android or install the Windows printer driver. |
| Update fails | Check the connection and device clock. Offline checks continue with the previously available lists. |
| Revocation incomplete | Check the connection, refresh, then reopen the original. Some issuers do not publish supported HTTPS lists. Contact the issuer if you need current confirmation. |
| Certificate revoked | Do not rely on the signature. Obtain a new document directly from the issuer. |

For support, use [GitHub Issues](https://github.com/IceJocker/SealView/issues). Include the OS version and exact status text. Remove identifying information and never post a personal document or password.
