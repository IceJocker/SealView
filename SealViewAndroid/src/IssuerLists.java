package in.sealview.reader;

import android.content.Context;
import java.io.*;
import java.math.BigInteger;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.cert.*;
import java.text.DateFormat;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;

/** Validated public data only. The app's two trust anchors never come from a download. */
final class IssuerLists {
    static final String VERSION="1.1.0";
    static final String RELEASES="https://github.com/IceJocker/SealView/releases/latest";
    static final String API="https://api.github.com/repos/IceJocker/SealView/releases/latest";
    static final String CCA="https://cca.gov.in";
    static final String[] IDS={"CCAIndia2022","CCAIndia2022SPL"};
    private static final String[] PAGES={"2022","2022_SPL"};
    private static final long DAY=86400000L;
    private static final Pattern LINK=Pattern.compile(
        "view([0-9a-f]{1,48})\\(\\)[^<]*</?[^\\n]*?href=\"(/cca/sites/default/files/files/[\\w.()%-]+\\.cer)\"",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG=Pattern.compile("v\\d{1,6}\\.\\d{1,6}\\.\\d{1,6}");
    private static final Pattern CRL_URL=Pattern.compile("https?://([a-z0-9.-]+)(/[a-z0-9_./%-]+\\.crl)",Pattern.CASE_INSENSITIVE);
    private static final String[] HOSTS={"emudhra.com","e-mudhra.com","safescrypt.com","sifycorp.com",
        "ncode.in","nic.in","cdac.in","idsign.co.in","pantasign.com","capricornca.com","proteantech.in",
        "nsdl.co.in","csc.gov.in","rajasthan.gov.in","idrbt.ac.in"};
    interface Fetch { byte[] get(String url,int limit) throws Exception; }
    final Path dir;
    final List<X509Certificate> roots;
    final List<X509Certificate> bundled;
    final List<X509CRL> initial;
    private final Fetch fetch;

    IssuerLists(Path dir,List<X509Certificate> roots,List<X509Certificate> bundled,
                List<X509CRL> initial,Fetch fetch) {
        this.dir=dir; this.roots=roots; this.bundled=bundled; this.initial=initial; this.fetch=fetch;
    }
    static IssuerLists open(Context ctx) throws Exception {
        List<X509Certificate> roots=new ArrayList<>(), issuers=new ArrayList<>();
        List<X509CRL> lists=new ArrayList<>();
        for (String id:IDS) {
            X509Certificate root=Document.cert(ctx,id+".cer");
            roots.add(root);
            try (InputStream in=ctx.getAssets().open(id+".crl")) { lists.add(validated(in,root)); }
        }
        for (String name:ctx.getAssets().list("issuers"))
            issuers.add(Document.cert(ctx,"issuers/"+name));
        return new IssuerLists(ctx.getFilesDir().toPath(),roots,issuers,lists,IssuerLists::download);
    }
    static byte[] download(String url,int limit) throws Exception {
        HttpsURLConnection connection=(HttpsURLConnection)new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestProperty("User-Agent","SealView/"+VERSION);
        connection.setUseCaches(false);
        try {
            if (connection.getResponseCode()!=200) throw new IOException("Service unavailable");
            try (InputStream in=connection.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192]; int n;
                while ((n=in.read(buf))!=-1) {
                    if (out.size()+n>limit) throw new IOException("Size limit");
                    out.write(buf,0,n);
                }
                return out.toByteArray();
            }
        } finally { connection.disconnect(); }
    }
    private void save(String name,byte[] data) throws IOException {
        Path tmp=Files.createTempFile(dir,"refresh-",".tmp");
        try {
            Files.write(tmp,data);
            Files.move(tmp,dir.resolve(name),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }
    private long stamp(String name) { return dir.resolve(name).toFile().lastModified(); }
    private boolean due(String name) {
        long age=System.currentTimeMillis()-stamp(name);
        return age<0 || age>=DAY;
    }
    static boolean newer(String tag) {
        if (!TAG.matcher(tag).matches()) return false;
        String[] parts=tag.substring(1).split("\\."), installed=VERSION.split("\\.");
        for (int i=0;i<3;i++) {
            int diff=Integer.parseInt(parts[i])-Integer.parseInt(installed[i]);
            if (diff!=0) return diff>0;
        }
        return false;
    }
    String release() {
        try {
            String tag=new String(Files.readAllBytes(dir.resolve("release")),StandardCharsets.US_ASCII);
            if (newer(tag)) return tag;
        } catch (IOException ignored) {}
        return "";
    }
    static X509CRL validated(InputStream in,X509Certificate root) throws Exception {
        X509CRL list=(X509CRL)CertificateFactory.getInstance("X.509").generateCRL(in);
        if (!list.getIssuerX500Principal().equals(root.getSubjectX500Principal())
            || list.getThisUpdate().after(new Date()) || list.getNextUpdate()==null
            || list.hasUnsupportedCriticalExtension() || list.getExtensionValue("2.5.29.27")!=null
            || list.getExtensionValue("2.5.29.28")!=null
            || !list.getSigAlgName().replace("-","").toUpperCase(Locale.ROOT).matches("SHA(256|384|512)WITH.*"))
            throw new IOException("Unexpected issuer list");
        list.verify(root.getPublicKey());
        return list;
    }
    private X509CRL cached(String name,X509Certificate parent,X509CRL fallback) {
        try (InputStream in=Files.newInputStream(dir.resolve(name))) {
            X509CRL local=validated(in,parent);
            if (fallback==null || !local.getThisUpdate().before(fallback.getThisUpdate())) return local;
        } catch (Exception invalid) { /* retain the bundled list */ }
        return fallback;
    }
    List<X509CRL> read() {
        List<X509CRL> result=new ArrayList<>();
        for (int i=0;i<IDS.length;i++) result.add(cached(IDS[i]+".crl",roots.get(i),initial.get(i)));
        return result;
    }
    private X509CRL refreshList(String name,String url,X509Certificate parent,X509CRL previous) throws Exception {
        byte[] bytes=fetch.get(url,8*1024*1024);
        X509CRL updated=validated(new ByteArrayInputStream(bytes),parent);
        if (!updated.getNextUpdate().after(new Date()) || (previous!=null &&
            updated.getThisUpdate().before(previous.getThisUpdate()))) throw new IOException("Outdated list");
        save(name,bytes);
        return updated;
    }
    private static X509Certificate validateCA(byte[] bytes,X509Certificate root) throws Exception {
        CertificateFactory factory=CertificateFactory.getInstance("X.509");
        X509Certificate ca;
        try { ca=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(bytes)); }
        catch (CertificateException rawBase64) {
            ca=(X509Certificate)factory.generateCertificate(new ByteArrayInputStream(Base64.getMimeDecoder().decode(bytes)));
        }
        if (!ca.getIssuerX500Principal().equals(root.getSubjectX500Principal()) || ca.getBasicConstraints()<0 ||
            ca.getKeyUsage()==null || !ca.getKeyUsage()[5]) throw new CertificateException("Invalid issuer");
        ca.checkValidity();
        ca.verify(root.getPublicKey());
        return ca;
    }
    List<X509Certificate> issuers() throws IOException {
        List<X509Certificate> result=new ArrayList<>(bundled);
        for (int i=0;i<IDS.length;i++) {
            try (DirectoryStream<Path> files=Files.newDirectoryStream(dir,"issuer-"+i+"-*.der")) {
                for (Path path:files) {
                    try { result.add(validateCA(Files.readAllBytes(path),roots.get(i))); }
                    catch (Exception invalid) { /* never trust a malformed cache entry */ }
                }
            }
        }
        return result;
    }
    private void refreshCAs() throws Exception {
        List<X509Certificate> known=issuers();
        for (int i=0;i<IDS.length;i++) {
            X509Certificate root=roots.get(i);
            String html=new String(fetch.get(CCA+"/display_cert"+PAGES[i]+".php",1048576),StandardCharsets.UTF_8);
            Matcher links=LINK.matcher(html);
            int count=0;
            while (links.find()) {
                if (++count>100) throw new IOException("Large index");
                BigInteger serial=new BigInteger(links.group(1),16);
                boolean found=false;
                for (X509Certificate c:known)
                    if (c.getIssuerX500Principal().equals(root.getSubjectX500Principal()) &&
                        c.getSerialNumber().equals(serial)) found=true;
                if (found) continue;
                X509Certificate ca=validateCA(fetch.get(CCA+links.group(2),65536),root);
                if (!serial.equals(ca.getSerialNumber())) throw new CertificateException("Wrong serial");
                save("issuer-"+i+"-"+serial.toString(16)+".der",ca.getEncoded());
            }
            if (count==0 || count!=html.toLowerCase(Locale.ROOT).split("\\.cer\"",-1).length-1)
                throw new IOException("Unknown directory format");
        }
        save("issuers-checked",new byte[]{1});
    }
    String refresh(boolean force) {
        List<String> errors=new ArrayList<>();
        List<X509CRL> current=read();
        for (int i=0;i<IDS.length;i++) {
            String id=IDS[i];
            if (force || due(id+".crl") || !current.get(i).getNextUpdate().after(new Date())) {
                try { refreshList(id+".crl",CCA+"/rw/resources/"+id+"Latest.crl",roots.get(i),current.get(i)); }
                catch (Exception e) { errors.add(id); }
            }
        }
        if (force || due("issuers-checked")) {
            try { refreshCAs(); } catch (Exception e) { errors.add("issuer directory"); }
        }
        if (force || due("release")) {
            try {
                String json=new String(fetch.get(API,1048576),StandardCharsets.UTF_8);
                Matcher m=Pattern.compile("\"tag_name\"\\s*:\\s*\"(v[0-9.]+)\"").matcher(json);
                if (!m.find() || !TAG.matcher(m.group(1)).matches()) throw new IOException("Invalid version");
                save("release",m.group(1).getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) { errors.add("GitHub"); }
        }
        return String.join(", ",errors);
    }
    String summary() {
        long last=stamp("issuers-checked");
        Date next=null;
        for (String id:IDS) last=Math.min(last,stamp(id+".crl"));
        for (X509CRL list:read())
            if (next==null || list.getNextUpdate().before(next)) next=list.getNextUpdate();
        return "CCA: "+(last==0?"bundled data":DateFormat.getDateTimeInstance(3,3).format(new Date(last)))
            +(next.after(new Date())?" · next update ":" · expired ")+DateFormat.getDateInstance(3).format(next);
    }
    static String allowed(String uri) {
        Matcher m=CRL_URL.matcher(uri);
        if (!m.matches()) return null;
        String host=m.group(1).toLowerCase(Locale.ROOT);
        for (String suffix:HOSTS)
            if (host.equals(suffix) || host.endsWith("."+suffix)) return "https://"+host+m.group(2);
        return null;
    }
    private static String point(X509Certificate cert) throws Exception {
        org.bouncycastle.asn1.x509.Extension ext=new JcaX509CertificateHolder(cert)
            .getExtension(org.bouncycastle.asn1.x509.Extension.cRLDistributionPoints);
        if (ext==null) return null;
        for (DistributionPoint dp:CRLDistPoint.getInstance(ext.getParsedValue()).getDistributionPoints()) {
            DistributionPointName name=dp.getDistributionPoint();
            if (name==null || name.getType()!=DistributionPointName.FULL_NAME ||
                dp.getReasons()!=null || dp.getCRLIssuer()!=null) continue;
            for (GeneralName item:GeneralNames.getInstance(name.getName()).getNames()) {
                if (item.getTagNo()!=GeneralName.uniformResourceIdentifier) continue;
                String url=allowed(item.getName().toString());
                if (url!=null) return url;
            }
        }
        return null;
    }
    X509CRL signerList(X509Certificate cert,X509Certificate parent,boolean online) {
        X509CRL current=null;
        try {
            String url=point(cert);
            if (url==null) return null;
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            hash.update(parent.getEncoded());
            String name="list-"+new BigInteger(1,hash.digest(url.getBytes(StandardCharsets.UTF_8))).toString(16)+".crl";
            current=cached(name,parent,null);
            if (online && (current==null || due(name) || !current.getNextUpdate().after(new Date())))
                return refreshList(name,url,parent,current);
        } catch (Exception unavailable) { /* leave the last authenticated list in effect */ }
        return current;
    }
}
