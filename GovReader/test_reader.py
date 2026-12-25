import unittest
from datetime import datetime, timedelta, timezone
from io import BytesIO
from unittest.mock import patch

from asn1crypto import keys, x509 as asn
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization as ser
from cryptography.hazmat.primitives.asymmetric import rsa
from pyhanko.pdf_utils.writer import PdfFileWriter, PageObject
from pyhanko.pdf_utils.generic import StreamObject
from pyhanko.sign import signers
from pyhanko_certvalidator.registry import SimpleCertificateStore

from check import verify, ValidationContext
from appearance import preview_bytes
from pyhanko.pdf_utils import generic as g
from pyhanko.pdf_utils.writer import init_xobject_dictionary
from pyhanko.sign.fields import SigFieldSpec
from pyhanko.stamp import TextStamp
import pypdfium2 as pdf


def legacy_appearance(stamp, widget):
    def form(commands, **children):
        objects = g.DictionaryObject({g.pdf_name('/'+k): v for k, v in children.items()})
        resources = g.DictionaryObject({g.pdf_name('/XObject'): objects})
        return stamp.writer.add_object(init_xobject_dictionary(commands, 100, 100, resources))

    frame = form(b'/n1 Do /n2 Do /n4 Do',
                 n1=form(b'1 1 0 rg 10 10 80 80 re f'),
                 n2=form(b'0 0 1 rg 2 2 5 5 re f'),
                 n4=form(b''))
    normal = form(b'/FRM Do', FRM=frame)
    widget[g.pdf_name('/AP')] = g.DictionaryObject({g.pdf_name('/N'): normal})


class ReaderTests(unittest.TestCase):
    def test_signed_pdf(self):
        self.check_signer('Unique Identification Authority of India')

    def test_other_signer(self):
        self.check_signer('Example Department')

    def check_signer(self, organization):
        writer = PdfFileWriter()
        content = writer.add_object(StreamObject(stream_data=b'0 0 50 50 re f'))
        writer.insert_page(PageObject(content, [0, 0, 300, 500]))
        unsigned = BytesIO()
        writer.write(unsigned)
        self.assertEqual(verify(unsigned.getvalue(), None)[1], 'Unsigned PDF')
        key = rsa.generate_private_key(65537, 2048)
        name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, 'Local test only'),
                          x509.NameAttribute(x509.NameOID.ORGANIZATION_NAME, organization)])
        now = datetime.now(timezone.utc)
        cert = (x509.CertificateBuilder().issuer_name(name).subject_name(name)
                .public_key(key.public_key()).serial_number(1)
                .not_valid_before(now-timedelta(days=1)).not_valid_after(now+timedelta(days=1))
                .add_extension(x509.KeyUsage(True, True, False, False, False, False, False,
                                             None, None), critical=True)
                .sign(key, hashes.SHA256()))
        anchor = asn.Certificate.load(cert.public_bytes(ser.Encoding.DER))
        private = keys.PrivateKeyInfo.load(key.private_bytes(
            ser.Encoding.DER, ser.PrivateFormat.PKCS8, ser.NoEncryption()))
        signer = signers.SimpleSigner(anchor, private, SimpleCertificateStore())
        writer.encrypt('owner', 'test')
        with patch.object(TextStamp, 'apply_appearance', legacy_appearance):
            signed = signers.sign_pdf(writer, signers.PdfSignatureMetadata(field_name='Test'),
                                      new_field_spec=SigFieldSpec('Test', box=(100, 100, 200, 200)),
                                      signer=signer).getvalue()
        self.assertFalse(verify(signed, 'test')[0])
        with patch('check.context', lambda: ValidationContext(trust_roots=[anchor])):
            result = verify(signed, 'test')
            self.assertTrue(result[0], result)
            self.assertIn(organization, result[2])
            preview = preview_bytes(signed, 'test')
            self.assertIsNotNone(preview)
            with pdf.PdfDocument(preview, password='test') as doc:
                doc.init_forms()
                image = doc[0].render(draw_annots=True).to_pil().convert('RGB')
                colors = image.getcolors(100000)
                self.assertTrue(any(green > red+60 and green > blue+60
                                    for _, (red, green, blue) in colors))
                self.assertIn((25, (0, 0, 255)), colors)
            self.assertFalse(verify(signed+b'\n%modified', 'test')[0])
            self.assertFalse(verify(signed[:7]+b'9'+signed[8:], 'test')[0])


if __name__ == '__main__':
    unittest.main()
