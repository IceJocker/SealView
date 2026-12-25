# Build and test

The release was built on Windows x64. The Windows and Android app sources live in `GovReader` and `SealViewAndroid`. The private signing key is outside the repository. No test certificates are trusted by release builds.

## Windows application

Install Python 3.12 x64 with Tcl/Tk and the Python launcher. In PowerShell, from the repository root:

```powershell
py -3.12 -m venv GovReader\.venv
GovReader\.venv\Scripts\python.exe -m pip install -r GovReader\requirements.txt
GovReader\.venv\Scripts\python.exe -m unittest discover -s GovReader
GovReader\.venv\Scripts\python.exe packaging\test_window.py
GovReader\.venv\Scripts\python.exe GovReader\reader.py
```

The optional `GovReader\shortcut.py` compiles a small launcher with .NET Framework, creates a desktop shortcut and registers the local checkout in **Open with**. Skip it if you already use the installer.

To package the standalone app, install Inno Setup 6 and run:

```powershell
GovReader\.venv\Scripts\python.exe -m pip install pyinstaller==6.22.3 pyinstaller-hooks-contrib==2026.11
.\packaging\windows.ps1
```

Use `-ISCC` for a custom compiler location. The standalone folder is `build\dist\SealView`. The installer goes to `release`. PyInstaller includes Python, PDFium, Tcl/Tk, trust material, drag-and-drop support and library notices. The installer is per-user and does not require a system Python installation.

## Android application

Run the following on Windows with `curl.exe` and `tar.exe` available. Review the Android SDK and JDK license terms before downloading the tools.

```powershell
.\SealViewAndroid\setup.ps1
.\SealViewAndroid\test.ps1
.\SealViewAndroid\test.ps1 -Live
.\SealViewAndroid\build.ps1
```

Run each command from the repository root. The scripts fetch pinned tool and library archives, test the signature logic on a JVM and build `SealViewAndroid\SealView.apk`. The fixture generator reuses the Windows Python environment. `-Live` additionally contacts the CCA India and GitHub endpoints and checks whether a missing issuer can be retrieved. It requires internet access and valid public lists. All test authorities, keys and simulated CRLs stay outside the releases. For tool paths, dependencies and signing details see the [Android developer notes](../SealViewAndroid/README.md).

The first build generates an Android signing key in `%LOCALAPPDATA%\SealViewSigning` and protects its random password with Windows DPAPI. Keep a secure backup and retain access to the Windows account. Your build will have a different certificate from the published APK. Never upload keys or password files.

## Release checks

1. Run the Python and Java tests with generated unsigned, signed, password-protected and modified PDFs. Confirm that an unrelated trust root fails.
2. Launch the standalone Windows executable with a PDF path containing spaces. Check the signer, drop target, keyboard shortcuts, print dialog and both save options.
3. Check the APK with `apksigner verify --verbose --print-certs`, compare its certificate with the previous release and test an update on a device.
4. Confirm the APK has no test documents or private keys. Compute SHA-256 for both packages, then compare the public downloads with the local builds.

The tests are development checks. They do not cover every PDF producer, certificate chain, device or printer.
