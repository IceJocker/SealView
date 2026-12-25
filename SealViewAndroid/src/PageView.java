package in.sealview.reader;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class PageView extends View {
    private Bitmap bitmap;
    private float zoom=1, dx, dy;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final GestureDetector touch;
    interface Turn { void by(int amount); }

    PageView(Context context, Turn turn) {
        super(context);
        setBackgroundColor(0xffe3eaf0);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            public boolean onScale(ScaleGestureDetector d) {
                zoom(d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        touch=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { return true; }
            public boolean onDoubleTap(MotionEvent e) {
                zoom(zoom>1 ? 0 : 2.4f,e.getX(),e.getY());
                return true;
            }
            public boolean onScroll(MotionEvent a, MotionEvent b,float x,float y) {
                if (zoom>1 && !pinch.isInProgress()) { dx-=x; dy-=y; invalidate(); }
                return true;
            }
            public boolean onFling(MotionEvent a,MotionEvent b,float x,float y) {
                if (zoom==1 && Math.abs(x)>Math.max(450,Math.abs(y)*1.5)) turn.by(x<0 ? 1 : -1);
                return true;
            }
        });
    }
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        touch.onTouchEvent(e);
        return true;
    }
    void show(Bitmap next) {
        bitmap=next;
        zoom(0);
    }
    void zoom(float ratio) { zoom(ratio,getWidth()/2f,getHeight()/2f); }
    private void zoom(float ratio,float x,float y) {
        float old=zoom;
        zoom=Math.min(6,Math.max(1,old*ratio));
        dx=(dx-x+getWidth()/2f)*zoom/old+x-getWidth()/2f;
        dy=(dy-y+getHeight()/2f)*zoom/old+y-getHeight()/2f;
        if (zoom==1) dx=dy=0;
        invalidate();
    }
    protected void onDraw(Canvas canvas) {
        float w=getWidth(), h=getHeight(), dp=getResources().getDisplayMetrics().density;
        if (bitmap==null) {
            paint.setColor(0xff152b42);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(18*dp);
            canvas.drawText("Open or drop a PDF here",w/2,h/2,paint);
            paint.setTextSize(13*dp);
            paint.setColor(0xff00756b);
            canvas.drawText("Offline signature verification",w/2,h/2+30*dp,paint);
            return;
        }
        float factor=zoom*Math.min((w-18*dp)/bitmap.getWidth(),(h-18*dp)/bitmap.getHeight());
        float bw=bitmap.getWidth()*factor,bh=bitmap.getHeight()*factor;
        float limitX=Math.max(0,(bw-w)/2),limitY=Math.max(0,(bh-h)/2);
        dx=Math.max(-limitX,Math.min(limitX,dx));
        dy=Math.max(-limitY,Math.min(limitY,dy));
        float x=(w-bw)/2+dx,y=(h-bh)/2+dy;
        canvas.drawBitmap(bitmap,null,new RectF(x,y,x+bw,y+bh),paint);
    }
}
