package in.sealview.reader;

import java.io.*;
import java.nio.file.*;
import java.security.cert.*;
import java.util.*;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

public class Smoke {
    static X509Certificate cert(Path path) throws Exception {
        try (InputStream input=Files.newInputStream(path)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
    }
    public static void main(String[] args) throws Exception {
        Path folder=Paths.get(args[0]);
        List<X509CRL> lists=new ArrayList<>();
        List<X509Certificate> roots=new ArrayList<>();
        for (String id:new String[]{"CCAIndia2022","CCAIndia2022SPL"}) {
            X509Certificate ca=cert(Paths.get("assets/"+id+".cer"));
            roots.add(ca);
            try (InputStream in=new FileInputStream("assets/"+id+".crl")) {
                lists.add(IssuerLists.validated(in,ca));
            }
        }
        for (String file:new String[]{"unsigned","signed","locked"}) {
            byte[] data=Files.readAllBytes(folder.resolve(file+".pdf"));
            try (PDDocument doc=PDDocument.load(data,file.equals("locked")?"test":"")) {
                List<X509Certificate> trust=Arrays.asList(cert(folder.resolve("test.cer")));
                SignatureCheck result=SignatureCheck.inspect(doc,data,trust,Collections.emptyList(),lists);
                System.out.println(file+" "+result.message);
                if ((result.verified==null)!=file.equals("unsigned")) throw new AssertionError(file);
                if (result.verified==null) continue;
                if (SignatureCheck.inspect(doc,data,roots,Collections.emptyList(),lists).verified!=null)
                    throw new AssertionError("Test CA trusted");
                byte[] changed=data.clone(); changed[7]^=1;
                if (SignatureCheck.inspect(doc,changed,trust,Collections.emptyList(),lists).verified!=null)
                    throw new AssertionError("Altered PDF accepted");
                if (!Appearance.apply(doc,result)) throw new AssertionError("Missing layered appearance");
                doc.setAllSecurityToBeRemoved(true);
                doc.save(folder.resolve(file+"-preview.pdf").toFile());
            }
        }
    }
}
