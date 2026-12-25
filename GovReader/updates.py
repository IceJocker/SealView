"""Public update feeds. No PDF bytes, passwords or serial numbers in requests."""
import json
import os
import re
import ssl
import tempfile
import time
from datetime import datetime, timezone
from hashlib import sha256
from pathlib import Path
from urllib.request import build_opener, HTTPSHandler, HTTPRedirectHandler, Request

import certifi
from cryptography import x509
from cryptography.hazmat.primitives.serialization import Encoding

VERSION = '1.1.0'
LATEST = 'https://github.com/IceJocker/SealView/releases/latest'
API = 'https://api.github.com/repos/IceJocker/SealView/releases/latest'
CCA = 'https://cca.gov.in'
IDS = ('CCAIndia2022', 'CCAIndia2022SPL')
BASE = Path(__file__).parent
CACHE = Path(os.environ['LOCALAPPDATA']) / 'SealView' / 'updates'
DAY = 86400
LINK = re.compile(r'view([0-9a-f]{1,48})\(\)[^<]*</?[^\n]*?href="(/cca/sites/default/files/files/[\w.()%-]+\.cer)"', re.I)
# Distribution points are consulted only after a trusted path is established.
CRL_HOSTS = ('emudhra.com', 'e-mudhra.com', 'safescrypt.com', 'sifycorp.com', 'ncode.in',
             'nic.in', 'cdac.in', 'idsign.co.in', 'pantasign.com', 'capricornca.com',
             'proteantech.in', 'nsdl.co.in', 'csc.gov.in', 'rajasthan.gov.in', 'idrbt.ac.in')


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def get(url, limit=1024*1024):
    if not url.startswith('https://'):
        raise ValueError('HTTPS required')
    context = ssl.create_default_context()
    context.load_verify_locations(certifi.where())
    opener = build_opener(NoRedirect(), HTTPSHandler(context=context))
    with opener.open(Request(url, headers={'User-Agent': 'SealView/'+VERSION}), timeout=5) as response:
        body = response.read(limit+1)
        if response.status != 200 or len(body)>limit:
            raise ValueError('Unexpected update response')
        return body


def write(name, data):
    CACHE.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=CACHE, delete=False) as f:
        tmp = Path(f.name)
        f.write(data)
    try:
        tmp.replace(CACHE/name)
    finally:
        tmp.unlink(missing_ok=True)


def read(name):
    try:
        return (CACHE/name).read_bytes()
    except OSError:
        return b''


def stamp(name):
    try:
        return (CACHE/name).stat().st_mtime
    except OSError:
        return 0


def due(name, now):
    return not 0 <= now-stamp(name) < DAY


def newer(tag):
    if not re.fullmatch(r'v\d{1,6}\.\d{1,6}\.\d{1,6}', tag):
        return False
    return tuple(map(int, tag[1:].split('.'))) > tuple(map(int, VERSION.split('.')))


def release():
    tag = read('release').decode('ascii', 'ignore')
    return tag if newer(tag) else ''


def checked_crl(data, issuer, previous=None):
    crl = x509.load_der_x509_crl(data)
    now = datetime.now(timezone.utc)
    if (crl.issuer != issuer.subject or not crl.is_signature_valid(issuer.public_key())
            or crl.signature_hash_algorithm.name not in ('sha256','sha384','sha512')
            or not crl.next_update_utc or crl.last_update_utc > now
            or any(ext.critical or isinstance(ext.value, (x509.DeltaCRLIndicator,
                    x509.IssuingDistributionPoint)) for ext in crl.extensions)):
        raise ValueError('Invalid list')
    if previous is not None:
        if crl.next_update_utc <= now or crl.last_update_utc < previous.last_update_utc:
            raise ValueError('Expired or older list')
    return crl


def root_list(name, root):
    bundled = checked_crl((BASE/(name+'.crl')).read_bytes(), root)
    try:
        local = checked_crl(read(name+'.crl'), root)
        if local.last_update_utc >= bundled.last_update_utc:
            return local
    except Exception:
        pass
    return bundled


def valid_ca(cert, root):
    cert.verify_directly_issued_by(root)
    now = datetime.now(timezone.utc)
    if (not cert.extensions.get_extension_for_class(x509.BasicConstraints).value.ca
            or not cert.extensions.get_extension_for_class(x509.KeyUsage).value.key_cert_sign
            or not cert.not_valid_before_utc <= now <= cert.not_valid_after_utc):
        raise ValueError('Invalid issuer certificate')


def cached_cas(roots):
    for path in CACHE.glob('issuer-*.der'):
        try:
            cert = x509.load_der_x509_certificate(path.read_bytes())
            valid_ca(cert, next(r for r in roots if r.subject == cert.issuer))
        except Exception:
            continue
        yield cert


def update_issuers(roots, known):
    for page, root in zip(('2022','2022_SPL'),roots):
        html = get(CCA+'/display_cert'+page+'.php').decode('utf8', 'replace')
        links = LINK.findall(html)
        if not links or len(links)>100 or len(links)!=len(re.findall(r'\.cer"', html, re.I)):
            raise ValueError('Unknown certificate index format')
        for serial, path in links:
            number = int(serial,16)
            if (root.subject, number) in known:
                continue
            raw = get(CCA+path, 65536)
            try:
                cert = x509.load_der_x509_certificate(raw)
            except ValueError:
                import base64
                cert = (x509.load_pem_x509_certificate(raw) if b'-----BEGIN' in raw else
                        x509.load_der_x509_certificate(base64.b64decode(raw)))
            if cert.serial_number != number:
                raise ValueError('Unexpected issuer')
            valid_ca(cert,root)
            write('issuer-'+page+'-'+serial+'.der', cert.public_bytes(Encoding.DER))
    write('issuers-checked',b'ok')


def refresh(roots, issuers, force=False):
    errors = []
    now = time.time()
    for name, root in zip(IDS,roots):
        try:
            current = root_list(name,root)
            if force or due(name+'.crl',now) or current.next_update_utc.timestamp()<=now:
                raw = get(CCA+'/rw/resources/'+name+'Latest.crl')
                checked_crl(raw,root,current)
                write(name+'.crl',raw)
        except Exception:
            errors.append(name)
    if force or due('issuers-checked',now):
        try:
            update_issuers(roots,{(c.issuer,c.serial_number) for c in issuers})
        except Exception:
            errors.append('issuer directory')
    if force or due('release',now):
        try:
            tag = json.loads(get(API))['tag_name']
            if not re.fullmatch(r'v\d{1,6}\.\d{1,6}\.\d{1,6}',tag):
                raise ValueError('Invalid release version')
            write('release',tag.encode('ascii'))
        except Exception:
            errors.append('GitHub')
    return errors


def summary(roots):
    last = min(stamp(n) for n in ('issuers-checked', *(i+'.crl' for i in IDS)))
    date = datetime.fromtimestamp(last).strftime('%d %b %Y %H:%M') if last else 'bundled data'
    until = min(root_list(i,r).next_update_utc for i,r in zip(IDS,roots))
    status = 'expired' if until <= datetime.now(timezone.utc) else 'next update'
    return f'CCA: {date}  ·  {status} {until:%d %b %Y}'


def points(cert):
    try:
        dp = cert.extensions.get_extension_for_class(x509.CRLDistributionPoints).value
    except x509.ExtensionNotFound:
        return
    for entry in dp:
        if entry.reasons or entry.crl_issuer:
            continue
        for uri in entry.full_name or ():
            if not isinstance(uri, x509.UniformResourceIdentifier):
                continue
            match = re.fullmatch(r'https?://([a-z0-9.-]+)(/[a-z0-9_./%-]+\.crl)',uri.value,re.I)
            if not match:
                continue
            host, path = match.groups()
            if any(host.lower()==h or host.lower().endswith('.'+h) for h in CRL_HOSTS):
                yield 'https://'+host+path


def signer_list(cert, parent, online):
    url = next(points(cert), None)
    if not url:
        return None
    name = 'list-'+sha256(parent.public_bytes(Encoding.DER)+url.encode()).hexdigest()+'.crl'
    try:
        current = checked_crl(read(name),parent)
    except Exception:
        current = None
    if online and (current is None or due(name,time.time()) or current.next_update_utc.timestamp()<=time.time()):
        try:
            raw = get(url, 8*1024*1024)
            candidate = checked_crl(raw,parent,current)
            if candidate.next_update_utc > datetime.now(timezone.utc):
                current = candidate
                write(name,raw)
        except Exception:
            pass
    return current


def revocation(chain, roots, online):
    """chain is ordered from the trust anchor to the document signer."""
    missing = len(chain)<2
    for parent, child in zip(chain,chain[1:]):
        if parent in roots:
            name = IDS[roots.index(parent)]
            crl = root_list(name,parent)
        else:
            crl = signer_list(child,parent,online)
        if crl is not None and crl.get_revoked_certificate_by_serial_number(child.serial_number):
            return False, 'Certificate revoked'
        if crl is None or crl.next_update_utc <= datetime.now(timezone.utc):
            missing = True
    return True, 'Revocation incomplete' if missing else 'Checked against current lists'
