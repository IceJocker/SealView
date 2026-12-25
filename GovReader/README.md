# SealView for Windows

Drop one PDF anywhere on the SealView window, drag it onto the desktop shortcut, or right-click a PDF in File Explorer and choose **Open with → SealView**. Windows may list it under **Choose another app**. Registration is per user and leaves the default PDF app unchanged. Run `shortcut.py` again if you move the installation.

Launch **SealView** from the desktop. **Save** (Ctrl+S) saves an exact copy of any open PDF under a new name. When a verified tick appears inside a supported signature box and printing is allowed, choose **Yes** to keep that tick or **No** to preserve the original file contents. The marked copy retains the page dimensions, is unsigned and has no password. Retain the original for independent verification.

Double-click **Start Reader.bat**. Use **Open PDF** (Ctrl+O), enter the document password if prompted, and use the arrows to change pages. **Print** (Ctrl+P) prints the current page or all pages using the chosen printer's defaults. Printing renders page images. Save printouts under a new name; they do not carry the original cryptographic signature.

Use the status bar above the page to check the result and signer. After successful verification, SealView can update the question mark and status text in supported layered signature boxes for display, printing and marked copies. Exact copies retain the original appearance. Flat images, scans and other layouts can still show a question mark. Marks inside a page alone are not proof of verification.

The green tick means the latest regular PDF signature covers the entire file and passed offline checks against bundled CCA India roots or eligible roots in Windows. SealView uses pyHanko for validation and Windows certificate stores for additional certificates. It checks certificate purposes and the Windows Disallowed store. Compare the displayed signer with the expected issuer. Anyone with a suitable trusted signing certificate can sign a PDF. A tick alone does not establish government approval or the accuracy of the contents.

SealView does not contact UIDAI, verify QR codes, confirm identity or verify whether an Aadhaar number is active. Missing intermediate certificates, expired certificates, unsupported files and scans can all result in no tick. Do not infer fraud from a missing tick.

Trust material: [CCA India root certificates](https://cca.gov.in/root_certificate.html) (2022 and 2022 SPL) and [CA certificates](https://cca.gov.in/ca_certificates.html) under those roots. The **Updates** control shows the last CCA refresh. New issuer certificates, signed lists and GitHub release information are checked automatically. Supported signer lists are retrieved on demand after trust validation. Turn off automatic checks to use local data only. See [scope and privacy](../docs/VERIFICATION.md).

To reinstall dependencies on Windows with Python 3.12, run in this folder:

```bat
py -3.12 -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt
.venv\Scripts\python shortcut.py
.venv\Scripts\python -m unittest test_reader
```
