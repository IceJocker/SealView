package in.sealview.reader;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.os.CancellationSignal;
import android.print.*;
import android.print.pdf.PrintedPdfDocument;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm;
import java.io.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.*;

/** All rendering, export and close calls run on the same worker thread. */
final class Document implements Closeable {
    final byte[] original;
    final String name;
    final SignatureCheck check;
    final boolean printable, marked;
    final PdfRenderer renderer;
    final int count;

    static X509Certificate cert(Context context,String asset) throws Exception {
        try (InputStream in=context.getAssets().open(asset)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    Document(Context context, byte[] bytes, String name, String password, Future<?> refresh) throws Exception {
        original=bytes;
        this.name=name;
        File file=File.createTempFile("preview-", ".pdf",context.getCacheDir());
        try {
            try (PDDocument doc=PDDocument.load(bytes,password)) {
                printable=doc.getCurrentAccessPermission().canPrint();
                boolean online=context.getSharedPreferences("updates",0).getBoolean("auto",true);
                if (online && refresh!=null && !doc.getSignatureDictionaries().isEmpty()) {
                    try { refresh.get(8,TimeUnit.SECONDS); }
                    catch (ExecutionException | TimeoutException ignored) { /* use cached issuers */ }
                }
                IssuerLists cache=IssuerLists.open(context);
                check=SignatureCheck.inspect(doc,bytes,cache.roots,cache.issuers(),cache.read(),cache,online);
                boolean changed=Appearance.apply(doc,check);
                PDAcroForm form=doc.getDocumentCatalog().getAcroForm(null);
                boolean hasFields=form!=null && !form.getFields().isEmpty();
                if (doc.isEncrypted() || hasFields) {
                    if (hasFields) form.flatten();
                    doc.setAllSecurityToBeRemoved(true);
                    doc.save(file);
                } else {
                    try (OutputStream out=new FileOutputStream(file)) { out.write(bytes); }
                }
                marked=changed && hasFields && printable && form.getFields().isEmpty();
            }
            ParcelFileDescriptor source=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            try {
                renderer=new PdfRenderer(source);
            } catch (Exception e) {
                source.close();
                throw e;
            }
        } finally {
            // Android keeps the opened descriptor readable after unlinking the cache file.
            file.delete();
        }
        count=renderer.getPageCount();
        if (count<1) { close(); throw new IOException("No pages"); }
    }
    public void close() { renderer.close(); }

    private Bitmap bitmap(PdfRenderer.Page page,int edge,boolean printing) {
        double scale=Math.min((double)edge/Math.max(page.getWidth(),page.getHeight()),
            Math.sqrt(6000000.0/page.getWidth()/page.getHeight()));
        int w=Math.max(1,(int)Math.round(page.getWidth()*scale));
        int h=Math.max(1,(int)Math.round(page.getHeight()*scale));
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        result.eraseColor(Color.WHITE);
        page.render(result,null,null,printing ? PdfRenderer.Page.RENDER_MODE_FOR_PRINT :
                                              PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        return result;
    }
    Bitmap preview(int index,int edge) {
        try (PdfRenderer.Page page=renderer.openPage(index)) { return bitmap(page,edge,false); }
    }

    void export(Context context, OutputStream out, PrintAttributes attrs, PageRange[] ranges,
                int first,int pages,CancellationSignal cancel) throws IOException {
        if (!printable || (attrs==null && !marked)) throw new IOException("Export unavailable");
        android.graphics.pdf.PdfDocument pdf=attrs==null ? new android.graphics.pdf.PdfDocument()
                : new PrintedPdfDocument(context,attrs);
        try {
            for (int i=0;i<pages;i++) {
                cancel.throwIfCanceled();
                boolean selected=false;
                for (PageRange range:ranges) if (range.getStart()<=i && range.getEnd()>=i) selected=true;
                if (!selected) continue;
                try (PdfRenderer.Page src=renderer.openPage(first+i)) {
                    Bitmap image=bitmap(src,3000,true);
                    android.graphics.pdf.PdfDocument.Page dest=attrs==null ?
                        pdf.startPage(new android.graphics.pdf.PdfDocument.PageInfo.Builder(
                            src.getWidth(),src.getHeight(),i).create()) :
                        ((PrintedPdfDocument)pdf).startPage(i);
                    try {
                        Rect rect=dest.getInfo().getContentRect();
                        Matrix fit=new Matrix();
                        fit.setRectToRect(new RectF(0,0,image.getWidth(),image.getHeight()),
                            new RectF(0,0,rect.width(),rect.height()),Matrix.ScaleToFit.CENTER);
                        dest.getCanvas().drawBitmap(image,fit,new Paint(Paint.FILTER_BITMAP_FLAG));
                    } finally {
                        pdf.finishPage(dest);
                        image.recycle();
                    }
                }
            }
            cancel.throwIfCanceled();
            pdf.writeTo(out);
        } finally { pdf.close(); }
    }
}
