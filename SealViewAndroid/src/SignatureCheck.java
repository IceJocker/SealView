package in.sealview.reader;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import java.io.*;
import java.security.*;
import java.security.cert.*;
import java.security.interfaces.*;
import java.util.*;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.asn1.cms.SignedData;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.*;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/** Check the original bytes before any display transformations. */
final class SignatureCheck {
    final PDSignature verified;
    final String message;
    private SignatureCheck(PDSignature sig, String message) {
        this.verified = sig;
        this.message = message;
    }
    private static SignatureCheck failed(String reason) {
        return new SignatureCheck(null, reason);
    }
    private static final List<String> DOCUMENT_USES = Arrays.asList(
        "2.5.29.37.0", "1.3.6.1.5.5.7.3.36", "1.3.6.1.4.1.311.10.3.12", "1.2.840.113583.1.1.5");

    private static boolean covers(PDSignature sig, byte[] data) {
        int[] b = sig.getByteRange();
        byte[] value = sig.getContents();
        if (b.length != 4 || b[0]!=0 || b[1]<=0 || b[3]<=0 ||
            b[2]+(long)b[3]!=data.length || b[2]-b[1]!=2L*value.length+2 ||
            data[b[1]]!='<' || data[b[2]-1]!='>') return false;
        // Only the actual hex-encoded CMS container may be excluded.
        for (int i=0, p=b[1]+1; i<value.length; i++) {
            int hi=Character.digit(data[p++],16), lo=Character.digit(data[p++],16);
            if (hi<0 || lo<0 || (hi*16+lo)!=(value[i]&255)) return false;
        }
        return true;
    }

    private static boolean suitable(X509Certificate cert) throws Exception {
        List<String> uses = cert.getExtendedKeyUsage();
        if (uses!=null && Collections.disjoint(uses,DOCUMENT_USES)) return false;
        PublicKey k = cert.getPublicKey();
        return (k instanceof RSAKey && ((RSAKey)k).getModulus().bitLength()>=2048) ||
               (k instanceof ECKey && ((ECKey)k).getParams().getOrder().bitLength()>=256);
    }

    static SignatureCheck inspect(PDDocument doc, byte[] data, Collection<X509Certificate> roots,
                                  Collection<X509Certificate> issuers, List<X509CRL> lists) {
        return inspect(doc,data,roots,issuers,lists,null,false);
    }
    static SignatureCheck inspect(PDDocument doc, byte[] data, Collection<X509Certificate> roots,
                                  Collection<X509Certificate> issuers, List<X509CRL> lists,
                                  IssuerLists cache,boolean online) {
        try {
            List<PDSignature> signatures = doc.getSignatureDictionaries();
            if (signatures.isEmpty()) return failed("Unsigned PDF · No embedded digital signature");
            PDSignature sig = null;
            for (PDSignature candidate:signatures) {
                if (covers(candidate,data)) {
                    if (sig!=null) return failed("Unverified · Ambiguous signature fields");
                    sig=candidate;
                }
            }
            if (sig==null)
                return failed("Unverified · The signature does not cover the entire PDF");
            String type = sig.getSubFilter();
            if (!"adbe.pkcs7.detached".equals(type) && !"ETSI.CAdES.detached".equals(type))
                return failed("Unverified · Unsupported PDF signature type");
            // PDF signing tools reserve a larger /Contents slot and pad it with zeroes.
            ContentInfo info;
            try (ASN1InputStream slot=new ASN1InputStream(sig.getContents())) {
                info=ContentInfo.getInstance(slot.readObject());
                for (int n=slot.read();n!=-1;n=slot.read()) {
                    if (n!=0) return failed("Unverified · Unexpected signature padding");
                }
            }
            if (SignedData.getInstance(info.getContent()).getEncapContentInfo().getContent()!=null)
                return failed("Unverified · Expected a detached signature");
            CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(sig.getSignedContent(data)),info);
            Collection<SignerInformation> signers = cms.getSignerInfos().getSigners();
            if (signers.size()!=1) return failed("Unverified · Unsupported signer count");
            SignerInformation signer = signers.iterator().next();
            if (!Arrays.asList("2.16.840.1.101.3.4.2.1","2.16.840.1.101.3.4.2.2",
                    "2.16.840.1.101.3.4.2.3").contains(signer.getDigestAlgOID()))
                return failed("Unverified · Requires SHA-256, SHA-384 or SHA-512");
            BouncyCastleProvider bc = new BouncyCastleProvider();
            JcaX509CertificateConverter convert = new JcaX509CertificateConverter().setProvider(bc);
            List<X509Certificate> chain = new ArrayList<>(issuers);
            X509Certificate leaf = null;
            for (X509CertificateHolder h : cms.getCertificates().getMatches(null)) {
                X509Certificate c = convert.getCertificate(h);
                chain.add(c);
                if (signer.getSID().match(h)) {
                    if (leaf!=null) return failed("Unverified · Ambiguous signing certificate");
                    leaf = c;
                }
            }
            if (leaf==null) return failed("Unverified · Missing signing certificate");
            if (!signer.verify(new JcaSimpleSignerInfoVerifierBuilder().setProvider(bc).build(leaf)))
                return failed("Invalid signature · Content check failed");
            leaf.checkValidity();
            boolean[] ku = leaf.getKeyUsage();
            if (leaf.getBasicConstraints()>=0 || ku==null || (!ku[0] && !ku[1]) || !suitable(leaf))
                return failed("Unverified · Unsuitable document signing certificate");
            Set<TrustAnchor> anchors = new HashSet<>();
            for (X509Certificate root : roots) {
                root.checkValidity();
                anchors.add(new TrustAnchor(root,null));
            }
            X509CertSelector target = new X509CertSelector();
            target.setCertificate(leaf);
            PKIXBuilderParameters options = new PKIXBuilderParameters(anchors,target);
            options.setRevocationEnabled(false);
            options.addCertStore(CertStore.getInstance("Collection",new CollectionCertStoreParameters(chain)));
            PKIXCertPathBuilderResult result = (PKIXCertPathBuilderResult) CertPathBuilder.getInstance("PKIX").build(options);
            X509Certificate parent=result.getTrustAnchor().getTrustedCert();
            List<? extends java.security.cert.Certificate> path=result.getCertPath().getCertificates();
            boolean missing=false;
            for (int i=path.size()-1;i>=0;i--) {
                X509Certificate c = (X509Certificate)path.get(i);
                String alg = c.getSigAlgName().toUpperCase(Locale.ROOT).replace("-","");
                if (!suitable(c) || alg.contains("SHA1") || alg.contains("MD5"))
                    return failed("Unverified · Certificate policy check failed");
                X509CRL list=null;
                if (i==path.size()-1) {
                    for (X509CRL candidate:lists)
                        if (candidate.getIssuerX500Principal().equals(parent.getSubjectX500Principal()))
                            list=candidate;
                } else if (cache!=null) list=cache.signerList(c,parent,online);
                if (list!=null && list.isRevoked(c))
                    return failed("Unverified · Certificate revoked");
                if (list==null || !list.getNextUpdate().after(new Date())) missing=true;
                parent=c;
            }
            String name = leaf.getSubjectX500Principal().getName().replaceAll("\\p{C}","");
            return new SignatureCheck(sig, (signatures.size()>1 ? "Latest signature verified" : "Signature verified")
                + (missing ? " · Revocation incomplete" : " · Checked against current lists") + "\n" + name);
        } catch (CertificateExpiredException e) {
            return failed("Unverified · Certificate expired");
        } catch (CertificateNotYetValidException e) {
            return failed("Unverified · Certificate not yet valid");
        } catch (CertPathBuilderException e) {
            return failed("Unverified · No trusted certificate path to CCA India");
        } catch (CMSSignerDigestMismatchException e) {
            return failed("Invalid signature · Document content changed");
        } catch (Exception e) {
            return failed("Unverified · Could not validate this PDF signature");
        }
    }
}
