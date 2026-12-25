package in.sealview.reader;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.print.*;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;
import java.io.*;
import java.util.concurrent.*;

public final class ReaderActivity extends Activity {
    private static final int OPEN=1,SAVE=2,NAVY=0xff152b42,TEAL=0xff00756b;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Document doc;
    private PageView view;
    private TextView status, counter;
    private Button open,save,print,close,prev,next;
    private Button update;
    private boolean busy,saveMarked;
    private Uri source;
    private int page;
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView label(String s,int size) {
        TextView t=new TextView(this);
        t.setTextSize(size); t.setText(s); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
        return t;
    }
    private LinearLayout bar(LinearLayout root) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(NAVY);
        root.addView(row,-1,dp(54));
        return row;
    }
    private Button button(LinearLayout row,String name,Runnable action) {
        Button b=new Button(this);
        b.setAllCaps(false); b.setTextSize(14); b.setText(name);
        b.setPadding(0,0,0,0); b.setTextColor(Color.WHITE); b.setBackgroundColor(NAVY);
        b.setOnClickListener(v->action.run());
        row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        return b;
    }
    private void notice(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private void enabled(Button b,boolean on) { b.setEnabled(on); b.setAlpha(on ? 1f : .45f); }
    private void controls(boolean working) {
        busy=working;
        boolean ready=doc!=null && !busy;
        enabled(open,!busy); enabled(close,ready); enabled(save,ready);
        update.setVisibility(doc==null ? View.VISIBLE : View.GONE);
        enabled(update,!busy);
        enabled(print,ready && doc.printable);
        enabled(prev,ready && page>0); enabled(next,ready && page+1<doc.count);
        counter.setText(busy ? "…" : doc==null ? "– / –" : (page+1)+" / "+doc.count);
        status.setText(doc==null ? "Signature verification" : doc.check.message);
        boolean valid=doc!=null && doc.check.verified!=null;
        status.setBackgroundColor(doc==null ? Color.WHITE : valid ? 0xffd9f6eb : 0xfffff1d5);
        status.setTextColor(doc==null ? NAVY : valid ? 0xff006244 : 0xff834500);
        status.setCompoundDrawablesWithIntrinsicBounds(valid ? R.drawable.tick : 0,0,0,0);
    }
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(NAVY);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                         i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        LinearLayout top=bar(root);
        TextView brand=label("SealView",17); brand.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(brand,dp(92),-1);
        open=button(top,"Open",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf"),OPEN));
        open.setBackgroundColor(TEAL);
        save=button(top,"Save",this::saveOptions);
        print=button(top,"Print",this::printOptions);
        close=button(top,"Close",this::clear);
        status=label("",14); status.setMaxLines(2); status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(12),dp(9),dp(12),dp(9)); status.setCompoundDrawablePadding(dp(8));
        status.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(doc==null?"SealView":doc.name)
            .setMessage(status.getText()+"\n\nOffline check of the latest PDF signature against CCA India. "
                +"Confirm the signer is the expected issuer. No live revocation or Aadhaar status check.")
            .setPositiveButton("OK",null).show());
        root.addView(status,-1,-2);
        view=new PageView(this,this::turn);
        root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        update=new Button(this);
        update.setText("Update issuer lists"); update.setAllCaps(false);
        update.setTextColor(Color.WHITE); update.setBackgroundColor(TEAL);
        update.setOnClickListener(v->updateLists());
        root.addView(update,-1,dp(48));
        LinearLayout bottom=bar(root);
        prev=button(bottom,"‹",()->turn(-1)); prev.setContentDescription("Previous page");
        counter=label("",14); bottom.addView(counter,dp(78),-1);
        next=button(bottom,"›",()->turn(1)); next.setContentDescription("Next page");
        button(bottom,"−",()->view.zoom(.8f)).setContentDescription("Zoom out");
        button(bottom,"Fit",()->view.zoom(0));
        button(bottom,"+",()->view.zoom(1.25f)).setContentDescription("Zoom in");
        TextView footer=label("Offline check  •  No live revocation or Aadhaar status check",11);
        footer.setBackgroundColor(Color.WHITE); footer.setTextColor(NAVY);
        footer.setPadding(0,dp(6),0,dp(6)); root.addView(footer,-1,-2);
        TextView credit=label("Created by IceJocker",13);
        credit.setTypeface(Typeface.DEFAULT_BOLD); credit.setTextColor(TEAL);
        credit.setBackgroundColor(Color.WHITE);
        credit.setOnClickListener(v->{
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/IceJocker"))); }
            catch (ActivityNotFoundException e) { notice("github.com/IceJocker"); }
        });
        root.addView(credit,-1,dp(32));
        root.setOnDragListener((v,event)->{
            if (event.getAction()==DragEvent.ACTION_DRAG_STARTED)
                return !busy && event.getClipDescription().hasMimeType("application/pdf");
            if (event.getAction()==DragEvent.ACTION_DROP) {
                if (busy || event.getClipData().getItemCount()!=1) return false;
                DragAndDropPermissions grant=requestDragAndDropPermissions(event);
                read(event.getClipData().getItemAt(0).getUri(),grant);
            }
            return true;
        });
        setContentView(root);
        controls(false);
        Intent intent=getIntent();
        if (Intent.ACTION_VIEW.equals(intent.getAction())) read(intent.getData(),null);
        if (Intent.ACTION_SEND.equals(intent.getAction())) read(intent.getParcelableExtra(Intent.EXTRA_STREAM),null);
    }
    private void updateLists() {
        new AlertDialog.Builder(this).setTitle("Connect to CCA India?")
            .setMessage("Download two signed lists of revoked issuing authorities from cca.gov.in. "
                +"No PDF, password or signer details are sent. This does not check individual signer revocation.")
            .setNegativeButton("Cancel",null).setPositiveButton("Update",(d,i)->{
                controls(true); status.setText("Checking signed issuer lists…");
                worker.execute(()->{
                    try {
                        java.util.Date next=IssuerLists.update(this);
                        String date=java.text.DateFormat.getDateInstance().format(next);
                        runOnUiThread(()->{ controls(false); notice("Lists verified. Refresh by "+date); });
                    } catch (Exception e) { fail("Could not refresh both lists. Offline checks remain available."); }
                });
            }).show();
    }
    private void clear() {
        Document old=doc;
        doc=null; source=null; page=0; view.show(null); controls(false);
        if (old!=null) worker.execute(old::close);
    }
    protected void onDestroy() {
        if (doc!=null) worker.execute(doc::close);
        worker.shutdown();
        super.onDestroy();
    }
    private void fail(String message) {
        runOnUiThread(()->{ if (!isDestroyed()) { controls(false); notice(message); } });
    }
    private void read(Uri uri,DragAndDropPermissions grant) {
        if (uri==null || !"content".equals(uri.getScheme()) || busy) {
            if (grant!=null) grant.release();
            notice("Select a PDF in Files."); return;
        }
        controls(true);
        status.setText("Opening PDF…"); status.setCompoundDrawables(null,null,null,null);
        status.setBackgroundColor(Color.WHITE); status.setTextColor(NAVY);
        worker.execute(()->{
            String name="Document.pdf";
            try (Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if (c!=null && c.moveToFirst() && c.getString(0)!=null)
                    name=c.getString(0).replaceAll("[/\\\\\\p{C}]","_");
            } catch (Exception ignored) {}
            try (InputStream in=getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream buffer=new ByteArrayOutputStream()) {
                byte[] block=new byte[65536];
                int n;
                while ((n=in.read(block))!=-1) {
                    if (buffer.size()+n>32*1024*1024) { fail("This edition supports PDFs up to 32 MB."); return; }
                    buffer.write(block,0,n);
                }
                load(uri,buffer.toByteArray(),name,"");
            } catch (Exception | OutOfMemoryError e) { fail("Could not read this PDF."); }
            finally { if (grant!=null) grant.release(); }
        });
    }
    private void load(Uri uri,byte[] bytes,String name,String password) {
        try {
            Document opened=new Document(this,bytes,name,password);
            runOnUiThread(()->{
                if (isDestroyed() || isFinishing()) { opened.close(); return; }
                clear(); doc=opened; source=uri;
                turn(0);
            });
        } catch (InvalidPasswordException e) {
            runOnUiThread(()->{
                if (isDestroyed() || isFinishing()) return;
                EditText input=new EditText(this);
                input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
                new AlertDialog.Builder(this).setTitle(password.isEmpty()?"PDF password":"Incorrect password · Try again")
                    .setView(input).setNegativeButton("Cancel",(d,i)->controls(false))
                    .setOnCancelListener(d->controls(false)).setPositiveButton("Open",(d,i)->{
                        String pass=input.getText().toString();
                        worker.execute(()->load(uri,bytes,name,pass));
                    }).show();
            });
        } catch (Exception | OutOfMemoryError e) { fail("Unable to open this PDF. Check the file or its encryption."); }
    }
    private void turn(int by) {
        int index=page+by;
        if (busy || doc==null || index<0 || index>=doc.count) return;
        controls(true);
        Document current=doc;
        int edge=Math.min(3200,Math.max(2000,Math.max(view.getWidth(),view.getHeight())*2));
        worker.execute(()->{
            try {
                Bitmap bitmap=current.preview(index,edge);
                runOnUiThread(()->{
                    if (isDestroyed()) { bitmap.recycle(); return; }
                    page=index; view.show(bitmap); controls(false);
                });
            } catch (Exception | OutOfMemoryError e) { fail("Unable to render this page."); }
        });
    }
    private void saveOptions() {
        if (!doc.marked) { chooseOutput(false); return; }
        new AlertDialog.Builder(this).setTitle("Keep the green tick?")
            .setMessage("The marked copy is unsigned and has no password. Keep the original to verify the signature.")
            .setPositiveButton("Marked copy",(d,i)->chooseOutput(true))
            .setNegativeButton("Exact copy",(d,i)->chooseOutput(false))
            .setNeutralButton("Cancel",null).show();
    }
    private void chooseOutput(boolean marked) {
        saveMarked=marked;
        String title=doc.name.replaceFirst("(?i)\\.pdf$","")+(marked?" - SealView copy.pdf":" - copy.pdf");
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,title),SAVE);
    }
    protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        if (request==OPEN) read(uri,null);
        else if (request==SAVE && doc!=null) {
            if (uri.equals(source)) { notice("Choose a different file to preserve your original."); return; }
            controls(true);
            Document current=doc;
            worker.execute(()->{
                try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if (saveMarked) current.export(this,out,null,new PageRange[]{PageRange.ALL_PAGES},
                        0,current.count,new CancellationSignal());
                    else out.write(current.original);
                } catch (Exception | OutOfMemoryError e) { fail("Save failed. Check space and file access."); return; }
                runOnUiThread(()->{ controls(false); notice("Copy saved"); });
            });
        }
    }
    private void printOptions() {
        new AlertDialog.Builder(this).setTitle("Print PDF")
            .setItems(new String[]{"All pages","Current page ("+(page+1)+")"},(d,i)->{
                PrintManager pm=getSystemService(PrintManager.class);
                if (pm==null) { notice("Printing is unavailable on this device."); return; }
                pm.print(doc.name,new PrintJob(doc,i==0?0:page,i==0?doc.count:1),null);
            }).show();
    }
    private final class PrintJob extends PrintDocumentAdapter {
        final Document current;
        final int first,pages;
        PrintAttributes attrs;
        PrintJob(Document current,int first,int pages) {
            this.current=current; this.first=first; this.pages=pages;
        }
        public void onLayout(PrintAttributes old,PrintAttributes next,CancellationSignal cancel,
                             LayoutResultCallback callback,Bundle extras) {
            if (cancel.isCanceled()) { callback.onLayoutCancelled(); return; }
            attrs=next;
            callback.onLayoutFinished(new PrintDocumentInfo.Builder(current.name).setPageCount(pages)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(),!next.equals(old));
        }
        public void onWrite(PageRange[] ranges,ParcelFileDescriptor dest,CancellationSignal cancel,
                            WriteResultCallback callback) {
            worker.execute(()->{
                try (OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(dest)) {
                    current.export(ReaderActivity.this,out,attrs,ranges,first,pages,cancel);
                } catch (OperationCanceledException e) { callback.onWriteCancelled(); return; }
                catch (Exception | OutOfMemoryError e) { callback.onWriteFailed("Unable to print these pages."); return; }
                callback.onWriteFinished(ranges);
            });
        }
    }
}
