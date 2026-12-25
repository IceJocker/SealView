# Credits

**Created by [IceJocker](https://github.com/IceJocker)** · [SealView](https://github.com/IceJocker/SealView)

The original application code is released under the [MIT License](LICENSE). Third-party components and public certificate material retain their respective terms.

## Windows

- [Python](https://www.python.org/) and Tcl/Tk for the desktop application.
- [pyHanko](https://github.com/MatthiasValvekens/pyHanko), pyhanko-certvalidator, cryptography and asn1crypto for PDF signatures and certificate validation.
- [pypdfium2](https://github.com/pypdfium2-team/pypdfium2) and PDFium for rendering. [Pillow](https://python-pillow.org/) and [ReportLab](https://www.reportlab.com/) for images and marked copies.
- [pywin32](https://github.com/mhammond/pywin32) and [tkinterdnd2](https://github.com/Eliav2/tkinterdnd2) for printing and drag-and-drop.
- [PyInstaller](https://pyinstaller.org/) and [Inno Setup](https://jrsoftware.org/isinfo.php) for packaging.

See the [version list](GovReader/requirements.txt) and the installed `licenses` directory for notices.

## Android

- Android SDK, Android PDF renderer and print framework.
- [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android), based on Apache PDFBox and FontBox, under [Apache 2.0](SealViewAndroid/assets/Apache-2.0.txt).
- [Bouncy Castle](https://www.bouncycastle.org/) for CMS verification. [License](SealViewAndroid/assets/BouncyCastle.txt).
- [Liberation Fonts](SealViewAndroid/assets/LiberationFonts.txt).

## Public certificate material

[Controller of Certifying Authorities, India](https://cca.gov.in/) publishes the [roots and revocation lists](https://cca.gov.in/root_certificate.html) and [issuing authority certificates](https://cca.gov.in/ca_certificates.html). SealView is independent of the CCA, UIDAI, Adobe and other issuers or reader vendors. Inclusion of public certificates does not imply endorsement.
