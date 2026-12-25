"""Create isolated, short-lived test documents. Nothing here is packaged."""
import sys
from pathlib import Path
from unittest.mock import patch
from datetime import datetime, timedelta, timezone
from io import BytesIO
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization as ser
from cryptography.hazmat.primitives.asymmetric import rsa
from asn1crypto import x509 as asn, keys
from pyhanko.pdf_utils.writer import PdfFileWriter, PageObject
from pyhanko.pdf_utils.generic import StreamObject
from pyhanko.sign import signers
from pyhanko.sign.fields import SigFieldSpec
from pyhanko.stamp import TextStamp
from pyhanko_certvalidator.registry import SimpleCertificateStore

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'GovReader'))
from test_reader import legacy_appearance

folder = Path(sys.argv[1])
folder.mkdir(exist_ok=True)
now = datetime.now(timezone.utc)

def make(label, ca, parent=None, cdp=None):
    key = rsa.generate_private_key(65537, 2048)
    name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, label)])
    cert = (x509.CertificateBuilder().issuer_name(parent[0].subject if parent else name)
            .subject_name(name).public_key(key.public_key()).serial_number(x509.random_serial_number())
            .not_valid_before(now - timedelta(days=1)).not_valid_after(now + timedelta(days=1))
            .add_extension(x509.BasicConstraints(ca, None), True)
            .add_extension(x509.KeyUsage(True, not ca, False, False, False, ca, ca, None, None), True))
    if cdp:
        point=x509.DistributionPoint([x509.UniformResourceIdentifier(cdp)], None, None, None)
        cert=cert.add_extension(x509.CRLDistributionPoints([point]),False)
    return cert.sign(parent[1] if parent else key, hashes.SHA256()), key

root = make("SealView temporary test CA", True)
issuer=make('Temporary issuer', True, root)
cert,key=make("Test signer only",False,issuer,'http://crl.emudhra.com/test.crl')
for label,c in (('test',root[0]),('issuer',issuer[0]),('leaf',cert)):
    (folder/(label+'.cer')).write_bytes(c.public_bytes(ser.Encoding.DER))
for name,authority,revoked,age in [
    ('root',root,None,1),('revoked-issuer',root,issuer[0],1),
    ('clear',issuer,None,2),('revoked',issuer,cert,1),('expired',issuer,None,48)]:
    crl=(x509.CertificateRevocationListBuilder().issuer_name(authority[0].subject)
         .last_update(now-timedelta(hours=age)).next_update(now+timedelta(hours=24-age)))
    if revoked:
        entry=(x509.RevokedCertificateBuilder().serial_number(revoked.serial_number)
               .revocation_date(now-timedelta(hours=3)).build())
        crl=crl.add_revoked_certificate(entry)
    (folder/(name+'.crl')).write_bytes(crl.sign(authority[1],hashes.SHA256()).public_bytes(ser.Encoding.DER))
signer = signers.SimpleSigner(asn.Certificate.load(cert.public_bytes(ser.Encoding.DER)),
    keys.PrivateKeyInfo.load(key.private_bytes(ser.Encoding.DER,ser.PrivateFormat.PKCS8,ser.NoEncryption())),
    SimpleCertificateStore())
for locked in (True, False):
    writer = PdfFileWriter()
    stream = writer.add_object(StreamObject(stream_data=b'0 0 50 50 re f'))
    writer.insert_page(PageObject(stream, [0,0,300,500]))
    if locked:
        writer.encrypt('owner','test',pdf_mac=False)
    else:
        out=BytesIO()
        writer.write(out)
        (folder/'unsigned.pdf').write_bytes(out.getvalue())
    with patch.object(TextStamp,'apply_appearance',legacy_appearance):
        data = signers.sign_pdf(writer,signers.PdfSignatureMetadata(field_name='Sample'),
            new_field_spec=SigFieldSpec('Sample',box=(100,100,200,200)),signer=signer).getvalue()
    (folder/('locked.pdf' if locked else 'signed.pdf')).write_bytes(data)
