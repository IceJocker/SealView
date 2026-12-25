package in.sealview.reader;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.net.URL;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class IssuerLists {
    private static final String[] IDS={"CCAIndia2022","CCAIndia2022SPL"};
    static X509CRL validated(InputStream in,X509Certificate root) throws Exception {
        X509CRL list=(X509CRL) CertificateFactory.getInstance("X.509").generateCRL(in);
        if (!list.getIssuerX500Principal().equals(root.getSubjectX500Principal())
            || list.hasUnsupportedCriticalExtension() || list.getNextUpdate()==null
            || list.getExtensionValue("2.5.29.27")!=null) throw new IOException("Unexpected issuer list");
        list.verify(root.getPublicKey());
        return list;
    }
    private static AtomicFile cache(Context ctx,String id) {
        return new AtomicFile(new File(ctx.getFilesDir(),id+".crl"));
    }
    static List<X509CRL> read(Context ctx) throws Exception {
        List<X509CRL> result=new ArrayList<>();
        for (String id:IDS) {
            X509Certificate root=Document.cert(ctx,id+".cer");
            X509CRL list;
            try (InputStream in=ctx.getAssets().open(id+".crl")) { list=validated(in,root); }
            try (InputStream in=cache(ctx,id).openRead()) {
                X509CRL local=validated(in,root);
                if (local.getThisUpdate().after(list.getThisUpdate())) list=local;
            } catch (FileNotFoundException absent) { /* first use */ }
            result.add(list);
        }
        return result;
    }
    static Date update(Context ctx) throws Exception {
        List<X509CRL> existing=read(ctx);
        Date expiry=null, now=new Date();
        for (int i=0;i<IDS.length;i++) {
            String id=IDS[i];
            URL url=new URL("https://cca.gov.in/rw/resources/"+id+"Latest.crl");
            HttpsURLConnection connection=(HttpsURLConnection)url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setUseCaches(false);
            byte[] bytes;
            try {
                if (connection.getResponseCode()!=200) throw new IOException("CCA unavailable");
                try (InputStream in=connection.getInputStream(); ByteArrayOutputStream buffer=new ByteArrayOutputStream()) {
                    byte[] block=new byte[8192]; int n;
                    while ((n=in.read(block))!=-1) {
                        if (buffer.size()+n>1048576) throw new IOException("Unexpected issuer list size");
                        buffer.write(block,0,n);
                    }
                    bytes=buffer.toByteArray();
                }
            } finally { connection.disconnect(); }
            X509CRL updated=validated(new ByteArrayInputStream(bytes),Document.cert(ctx,id+".cer"));
            if (updated.getThisUpdate().after(now) || !updated.getNextUpdate().after(now)
                || updated.getThisUpdate().before(existing.get(i).getThisUpdate()))
                throw new IOException("Outdated list");
            AtomicFile file=cache(ctx,id);
            FileOutputStream out=file.startWrite();
            try { out.write(bytes); file.finishWrite(out); }
            catch (IOException e) { file.failWrite(out); throw e; }
            if (expiry==null || updated.getNextUpdate().before(expiry)) expiry=updated.getNextUpdate();
        }
        return expiry;
    }
}
