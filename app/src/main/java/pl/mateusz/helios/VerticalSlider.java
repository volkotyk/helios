package pl.mateusz.helios;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/**
 * Fork feature: a tall, finger-sized vertical slider for LightPanel (0 at the bottom, max at the top), drawn in code.
 * The value follows the finger; the listener gets every move and one release. setValue does not move it while it is
 * under the finger, so a state refresh never fights the user.
 */
final class VerticalSlider extends View {
    interface Listener {
        void onMove(VerticalSlider slider,int value);
        void onRelease(VerticalSlider slider,int value);
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private int max=100,value;private boolean dragging;
    private int[] gradient; // bottom, top; null = accent fill over the raised track
    private Listener listener;

    VerticalSlider(Context context){super(context);}

    void setListener(Listener l){listener=l;}
    void setMax(int m){max=Math.max(1,m);value=Math.min(value,max);invalidate();}
    void setValue(int v){if(dragging)return;value=Math.max(0,Math.min(max,v));invalidate();}
    int value(){return value;}
    boolean dragging(){return dragging;}
    /** Paints the whole track from bottom to top colour (colour temperature); the thumb shows the value. */
    void setGradient(int bottom,int top){gradient=new int[]{bottom,top};invalidate();}
    @Override public void setEnabled(boolean on){super.setEnabled(on);setAlpha(on?1f:.4f);if(!on)dragging=false;}

    @Override protected void onDraw(Canvas c){
        Theme t=Theme.current();
        float w=getWidth(),h=getHeight(),r=Math.min(w,h)/5f,thumb=Theme.dp(getContext(),6),y=h-h*value/(float)max;
        rect.set(0,0,w,h);paint.setStyle(Paint.Style.FILL);
        if(gradient!=null){paint.setShader(new LinearGradient(0,h,0,0,gradient[0],gradient[1],Shader.TileMode.CLAMP));c.drawRoundRect(rect,r,r,paint);paint.setShader(null);}
        else{
            paint.setColor(t.raised);c.drawRoundRect(rect,r,r,paint);
            c.save();c.clipRect(0,y,w,h);paint.setColor(t.accent);c.drawRoundRect(rect,r,r,paint);c.restore();
        }
        float ty=Math.max(thumb,Math.min(h-thumb,y)),inset=w*.15f;
        rect.set(inset,ty-thumb/2,w-inset,ty+thumb/2);paint.setColor(gradient!=null?t.background:t.text);c.drawRoundRect(rect,thumb/2,thumb/2,paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                dragging=true;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);follow(e.getY());return true;
            case MotionEvent.ACTION_MOVE:
                if(dragging)follow(e.getY());return true;
            case MotionEvent.ACTION_UP:
                if(!dragging)return true;
                follow(e.getY());dragging=false;if(listener!=null)listener.onRelease(this,value);return true;
            case MotionEvent.ACTION_CANCEL:
                dragging=false;return true;
            default:return true;
        }
    }
    private void follow(float y){
        float h=Math.max(1,getHeight());
        int v=Math.max(0,Math.min(max,Math.round((1f-y/h)*max)));
        if(v!=value){value=v;invalidate();}
        if(listener!=null)listener.onMove(this,value);
    }
}
