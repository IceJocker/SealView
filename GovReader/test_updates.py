import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from asn1crypto.x509 import Certificate
from cryptography import x509
from cryptography.hazmat.primitives.serialization import Encoding
from pyhanko_certvalidator import ValidationContext

import updates
from check import verify, cca_roots, cca_issuers


class UpdateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp=tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.samples=Path(tmp.name)
        script=Path(__file__).resolve().parents[1]/'SealViewAndroid/test/fixtures.py'
        subprocess.run([sys.executable,str(script),tmp.name],check=True)
        cls.roots=cca_roots()
        cls.cas=cca_issuers(cls.roots)

    def setUp(self):
        tmp=tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        cache=patch.object(updates,'CACHE',Path(tmp.name))
        cache.start()
        self.addCleanup(cache.stop)

    def test_stable_releases_only(self):
        self.assertTrue(updates.newer('v1.10.0'))
        for tag in ('v1.1.0','v1.0.99','v2.0.0-rc','http://other','v2.0.0/foo'):
            self.assertFalse(updates.newer(tag))

    def test_refresh_cache_and_failure(self):
        def request(url,*args):
            if url==updates.API:
                return json.dumps({'tag_name':'v1.10.0'}).encode()
            if url.endswith('.php'):
                parent=self.roots[int('_SPL' in url)]
                cert=next(c for c in self.cas if c.issuer==parent.subject)
                return (f'view{cert.serial_number:x}()">View </a> '
                        '<a href="/cca/sites/default/files/files/new.cer">').encode()
            if url.endswith('.crl'):
                return (updates.BASE/url.split('/')[-1].replace('Latest','')).read_bytes()
            return next(c for c in self.cas if c.issuer==self.roots[0].subject).public_bytes(Encoding.DER)
        partial=[c for c in self.cas if c.issuer==self.roots[1].subject]
        with patch.object(updates,'get',side_effect=request) as get:
            self.assertEqual(updates.refresh(self.roots,partial),[])
            self.assertEqual(len(list(updates.cached_cas(self.roots))),1)
            self.assertEqual(updates.release(),'v1.10.0')
            self.assertNotIn('bundled',updates.summary(self.roots))
            get.reset_mock()
            self.assertEqual(updates.refresh(self.roots,partial),[])
            get.assert_not_called()
        saved={p.name:p.read_bytes() for p in updates.CACHE.iterdir()}
        for error in (False,True):
            with patch.object(updates,'get',return_value=b'damaged',side_effect=OSError if error else None):
                self.assertEqual(len(updates.refresh(self.roots,[],True)),4)
            self.assertEqual(saved,{p.name:p.read_bytes() for p in updates.CACHE.iterdir()})
        updates.write('issuer-fake.der',(self.samples/'issuer.cer').read_bytes())
        self.assertEqual(len(list(updates.cached_cas(self.roots))),1)

    def test_real_cca_revocation(self):
        ca=x509.load_der_x509_certificate((updates.BASE.parent/'SealViewAndroid/assets/issuers/18.cer').read_bytes())
        self.assertFalse(updates.revocation([self.roots[0],ca],self.roots,False)[0])
        with self.assertRaises(ValueError):
            updates.checked_crl((updates.BASE/'CCAIndia2022.crl').read_bytes(),self.roots[1])

    def test_unapproved_urls(self):
        for url in ('http://127.0.0.1/list.crl','https://nic.in.evil.invalid/list.crl',
                    'https://nic.in/list.crl?serial=1','file:///local.crl','https://user@nic.in/a.crl'):
            point=x509.DistributionPoint([x509.UniformResourceIdentifier(url)],None,None,None)
            from unittest.mock import Mock
            cert=Mock()
            cert.extensions.get_extension_for_class.return_value.value=[point]
            self.assertEqual(list(updates.points(cert)),[])

    def test_signed_pdf_revocation_and_rollback(self):
        def read(name):
            return (self.samples/name).read_bytes()
        root=x509.load_der_x509_certificate(read('test.cer'))
        issuer=x509.load_der_x509_certificate(read('issuer.cer'))
        leaf=x509.load_der_x509_certificate(read('leaf.cer'))
        rootlist=updates.checked_crl(read('root.crl'),root)
        def test_context():
            return ValidationContext(trust_roots=[Certificate.load(read('test.cer'))],
                other_certs=[Certificate.load(read('issuer.cer'))],allow_fetching=False,revocation_mode='soft-fail')
        data=read('locked.pdf')
        with patch('check.context',test_context),patch('check.cca_roots',return_value=[root]), \
                patch('updates.root_list',return_value=rootlist),patch('updates.get') as fetch:
            self.assertIn('incomplete',verify(data,'test')[1])
            fetch.assert_not_called()
            for invalid in ('root.crl','expired.crl'):
                fetch.return_value=read(invalid)
                self.assertIsNone(updates.signer_list(leaf,issuer,True))
            fetch.return_value=read('clear.crl')
            result=verify(data,'test',True)
            self.assertTrue(result[0],result)
            self.assertIn('current lists',result[1])
            self.assertEqual(fetch.call_args.args[0],'https://crl.emudhra.com/test.crl')
            cache=next(updates.CACHE.glob('list-*.crl'))
            for state in ('revoked.crl','clear.crl',None):
                os.utime(cache,(1,1))
                if state:
                    fetch.return_value=read(state)
                else:
                    fetch.side_effect=OSError('offline')
                self.assertEqual(verify(data,'test',True)[1],'Certificate revoked')
            fetch.reset_mock()
            self.assertFalse(verify(data,'test')[0])
            fetch.assert_not_called()


if __name__=='__main__':
    unittest.main()
