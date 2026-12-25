package in.sealview.reader;

import java.io.*;
import java.nio.file.*;
import java.security.cert.*;
import java.util.*;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

public class Smoke {
    static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
    }
    static X509CRL list(Path p,X509Certificate parent) throws Exception {
        try (InputStream in=Files.newInputStream(p)) { return IssuerLists.validated(in,parent); }
    }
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
        List<X509Certificate> bundled=new ArrayList<>();
        for (int i=1;i<=23;i++) bundled.add(cert(Paths.get("assets/issuers/"+i+".cer")));
        check(lists.get(0).isRevoked(bundled.get(17)),"known issuer revocation");
        check(IssuerLists.newer("v1.10.0") && !IssuerLists.newer("v1.1.0") &&
              !IssuerLists.newer("v2.0.0-beta") && !IssuerLists.newer("v1.0.9"),"version handling");
        for (String s:new String[]{"http://localhost/x.crl","http://emudhra.com.other.org/file.crl",
            "file:///fake.crl","https://crl.emudhra.com/list.crl?serial=abc","https://user@nic.in/a.crl"})
            check(IssuerLists.allowed(s)==null,"unsafe URL");
        Path dir=Files.createTempDirectory(folder,"checks");
        X509Certificate anchor=cert(folder.resolve("test.cer"));
        X509Certificate intermediate=cert(folder.resolve("issuer.cer"));
        X509Certificate leaf=cert(folder.resolve("leaf.cer"));
        List<X509Certificate> trust=Arrays.asList(anchor), chain=Arrays.asList(intermediate);
        List<X509CRL> clean=Arrays.asList(list(folder.resolve("root.crl"),anchor));
        List<X509CRL> blocked=Arrays.asList(list(folder.resolve("revoked-issuer.crl"),anchor));
        String[] reply={"clear"};
        int[] calls={0};
        IssuerLists cache=new IssuerLists(dir,trust,chain,clean,(url,max)->{
            calls[0]++;
            check(url.equals("https://crl.emudhra.com/test.crl"),"Unexpected request");
            if (reply[0].equals("offline")) throw new IOException();
            return Files.readAllBytes(folder.resolve(reply[0]+".crl"));
        });
        check(cache.signerList(leaf,intermediate,false)==null && calls[0]==0,"offline first run");
        reply[0]="expired";
        check(cache.signerList(leaf,intermediate,true)==null,"expired list accepted");
        reply[0]="root";
        check(cache.signerList(leaf,intermediate,true)==null,"wrong issuer accepted");
        reply[0]="clear";
        check(cache.signerList(leaf,intermediate,true)!=null,"valid list rejected");
        int previous=calls[0];
        check(cache.signerList(leaf,intermediate,true)!=null && calls[0]==previous,"unnecessary download");
        List<X509Certificate> partial=new ArrayList<>(bundled);
        X509Certificate removed=partial.remove(0);
        IssuerLists feeds=new IssuerLists(dir,roots,partial,lists,(url,max)->{
            if (url.equals(IssuerLists.API)) return "{\"tag_name\":\"v1.10.0\"}".getBytes("UTF-8");
            if (url.endsWith(".php")) {
                X509Certificate c=url.contains("_SPL") ? bundled.get(21) : removed;
                return ("view"+c.getSerialNumber().toString(16)+"()\">View </a> <a href=\"/cca/sites/default/files/files/new.cer\"").getBytes("UTF-8");
            }
            if (url.endsWith("new.cer")) return removed.getEncoded();
            return Files.readAllBytes(Paths.get("assets/"+(url.contains("SPL")?"CCAIndia2022SPL":"CCAIndia2022")+".crl"));
        });
        check(feeds.refresh(true).isEmpty() && feeds.release().equals("v1.10.0"),"refresh");
        check(feeds.issuers().contains(removed),"verified issuer was not cached");
        IssuerLists broken=new IssuerLists(dir,roots,partial,lists,(url,max)->new byte[]{0,1});
        check(!broken.refresh(true).isEmpty() && broken.release().equals("v1.10.0")
              && broken.issuers().contains(removed),"broken refresh damaged cache");
        if (args.length>1) {
            IssuerLists live=new IssuerLists(Files.createTempDirectory(folder,"live"),roots,partial,lists,IssuerLists::download);
            String failed=live.refresh(true);
            check(failed.isEmpty() && live.issuers().contains(removed),"live update: "+failed);
            System.out.println(live.summary());
        }
        for (String file:new String[]{"unsigned","signed","locked"}) {
            byte[] data=Files.readAllBytes(folder.resolve(file+".pdf"));
            try (PDDocument doc=PDDocument.load(data,file.equals("locked")?"test":"")) {
                SignatureCheck result=SignatureCheck.inspect(doc,data,trust,chain,clean,cache,false);
                System.out.println(file+" "+result.message);
                if ((result.verified==null)!=file.equals("unsigned")) throw new AssertionError(file);
                if (result.verified==null) continue;
                if (SignatureCheck.inspect(doc,data,roots,chain,lists).verified!=null)
                    throw new AssertionError("Test CA trusted");
                byte[] changed=data.clone(); changed[7]^=1;
                if (SignatureCheck.inspect(doc,changed,trust,chain,clean).verified!=null)
                    throw new AssertionError("Altered PDF accepted");
                check(SignatureCheck.inspect(doc,data,trust,chain,blocked).verified==null,"revoked issuer accepted");
                if (file.equals("locked")) {
                    for (File f:dir.toFile().listFiles()) if (f.getName().startsWith("list-")) f.setLastModified(1);
                    reply[0]="revoked";
                    check(SignatureCheck.inspect(doc,data,trust,chain,clean,cache,true).verified==null,"revoked signer accepted");
                    for (String state:new String[]{"offline","clear"}) {
                        for (File f:dir.toFile().listFiles()) if (f.getName().startsWith("list-")) f.setLastModified(1);
                        reply[0]=state;
                        check(SignatureCheck.inspect(doc,data,trust,chain,clean,cache,true).verified==null,"lost revocation");
                    }
                }
                if (!Appearance.apply(doc,result)) throw new AssertionError("Missing layered appearance");
                doc.setAllSecurityToBeRemoved(true);
                doc.save(folder.resolve(file+"-preview.pdf").toFile());
            }
        }
        System.out.println("Android verification and refresh checks passed");
    }
}
