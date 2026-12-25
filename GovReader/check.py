from hashlib import sha256
from datetime import datetime, timezone
from io import BytesIO
from pathlib import Path
import ssl
import unicodedata
from cryptography import x509
from cryptography.hazmat.primitives.serialization import Encoding
import updates

from asn1crypto.x509 import Certificate
from pyhanko.keys import load_cert_from_pemder
from pyhanko.pdf_utils.reader import PdfFileReader
from pyhanko.pdf_utils.crypt import AuthStatus
from pyhanko.sign.validation import validate_pdf_signature
from pyhanko.sign.validation.status import SignatureCoverageLevel
from pyhanko.sign.validation.settings import KeyUsageConstraints
from pyhanko_certvalidator import ValidationContext

HERE = Path(__file__).parent
ROOTS = {
    'CCAIndia2022.cer': '2427c86a7f7e7bbe1684b75cfe96537ab080d00b7d6acf0c4453b438f246e0ee',
    'CCAIndia2022SPL.cer': '6e92017ece0e2e752a59b37c0ebf0fb958311cc585deda1fdf12790eb99b3caf',
}


DOCUMENT_USES = {
    '2.5.29.37.0',                 # Any extended key usage
    '1.3.6.1.5.5.7.3.36',         # RFC 9336 document signing
    '1.3.6.1.4.1.311.10.3.12',    # Microsoft document signing
    '1.2.840.113583.1.1.5',       # Adobe authentic documents
}


def windows_certs(store):
    for der, encoding, uses in ssl.enum_certificates(store):
        if encoding != 'x509_asn':
            continue
        if uses is not True and not DOCUMENT_USES.intersection(uses):
            continue
        try:
            cert = Certificate.load(der)
            if cert.ca:
                yield cert
        except ValueError:
            continue


def cca_roots():
    roots = []
    for name, digest in ROOTS.items():
        path = HERE / name
        if sha256(path.read_bytes()).hexdigest() != digest:
            raise ValueError('Unexpected trust anchor')
        roots.append(load_cert_from_pemder(str(path)))
    return [x509.load_der_x509_certificate(c.dump()) for c in roots]


def cca_issuers(roots):
    return [x509.load_der_x509_certificate(load_cert_from_pemder(str(p)).dump())
            for p in (HERE / 'issuers').glob('*.cer')] + list(updates.cached_cas(roots))


def context():
    pinned = cca_roots()
    roots = [Certificate.load(c.public_bytes(Encoding.DER)) for c in pinned]
    issuers = [Certificate.load(c.public_bytes(Encoding.DER)) for c in cca_issuers(pinned)]
    roots.extend(windows_certs('ROOT'))
    issuers.extend(windows_certs('CA'))
    return ValidationContext(trust_roots=roots, other_certs=issuers,
                             allow_fetching=False, revocation_mode='soft-fail')


def signer_name(cert):
    subject = cert.subject.native
    parts = []
    for field in ('common_name', 'organization_name'):
        value = subject.get(field)
        if isinstance(value, str):
            clean = ''.join(c for c in value if not unicodedata.category(c).startswith('C'))
            clean = ' '.join(clean.split())
            if clean and clean not in parts:
                parts.append(clean)
    return ' / '.join(parts)[:120] or f'Certificate serial {cert.serial_number:X}'


def verify(data, password, online=False):
    try:
        reader = PdfFileReader(BytesIO(data))
        if reader.encrypted and reader.decrypt(password or '').status == AuthStatus.FAILED:
            return False, 'Verification unavailable', 'PDF authentication failed.'
        signatures = reader.embedded_regular_signatures
        if not signatures:
            return False, 'Unsigned PDF', 'No digital signature found. Open the original signed download, not a scan or printout.'
        sig = signatures[-1]
        status = validate_pdf_signature(
            sig, signer_validation_context=context(),
            key_usage_settings=KeyUsageConstraints(
                key_usage={'non_repudiation', 'digital_signature'}, match_all_key_usages=False))
        if not status.intact or not status.valid:
            return False, 'Invalid signature', 'The signature or signed content failed validation.'
        if status.coverage != SignatureCoverageLevel.ENTIRE_FILE:
            return False, 'Incomplete coverage', 'The signature does not cover the entire current file.'
        if not status.bottom_line:
            cert = sig.signer_cert
            now = datetime.now(timezone.utc)
            if cert.not_valid_after < now:
                return False, 'Certificate expired', f'Expired {cert.not_valid_after:%d %b %Y}. Try a newly issued PDF.'
            if cert.not_valid_before > now:
                return False, 'Certificate not yet valid', 'Check your computer’s date and time.'
            reason = getattr(status.trust_problem_indic, 'name', '')
            if reason == 'NO_CERTIFICATE_CHAIN_FOUND':
                return False, 'Unverified signer', 'Missing issuer certificate or no trusted path to CCA India or Windows roots.'
            if 'CRYPTO_CONSTRAINTS' in reason:
                return False, 'Unsupported signature', 'The signature algorithm does not meet current security requirements.'
            return False, 'Unverified signer', reason.replace('_', ' ').capitalize() or 'Certificate validation failed.'
        blocked = {der for der, _, _ in ssl.enum_certificates('Disallowed')}
        chain = []
        for cert in status.validation_path.iter_certs(include_root=True):
            chain.append(x509.load_der_x509_certificate(cert.dump()))
            if cert.dump() in blocked:
                return False, 'Untrusted certificate', 'Windows explicitly blocks a certificate in the signing chain.'
            purposes = cert.extended_key_usage_value
            if purposes is not None and not any(oid.dotted in DOCUMENT_USES for oid in purposes):
                return False, 'Certificate purpose mismatch', 'The certificate does not permit document signing.'
        allowed, revocation = updates.revocation(chain, cca_roots(), online)
        if not allowed:
            return False, revocation, 'A signed revocation list blocks this certificate chain.'
        title = 'Latest signature verified' if len(signatures) > 1 else 'Signature verified'
        return True, title+' · '+revocation, 'Signer: '+signer_name(sig.signer_cert)
    except Exception as exc:
        return False, 'Verification unavailable', f'Could not validate the PDF or certificate ({type(exc).__name__}).'
