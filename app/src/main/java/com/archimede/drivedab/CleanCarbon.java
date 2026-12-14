package com.archimede.drivedab;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** One verified in-memory carbon sample, native orientation and scale.
 * Only inserted material receives tonal correction. Original raster pixels are untouched.
 */
final class CleanCarbon {
    private static WeakReference<Bitmap> owner=new WeakReference<>(null);
    private static Bitmap cachedSample;
    private static float cachedMean;
    private static final Map<Integer,Float> edgeTones=new HashMap<>();
    private static int luminance(int c){return (54*Color.red(c)+183*Color.green(c)+19*Color.blue(c))/256;}
    private static synchronized Bitmap sample(Context context,Bitmap skin){
        if(owner.get()!=skin||cachedSample==null){
            int[] p=context.getResources().getIntArray(R.array.dab_carbon_sample);
            if(p.length!=4||p[0]<0||p[1]<0||p[2]<=0||p[3]<=0||
                p[0]+p[2]>skin.getWidth()||p[1]+p[3]>skin.getHeight())
                throw new IllegalStateException("Invalid verified carbon sample");
            cachedSample=Bitmap.createBitmap(skin,p[0],p[1],p[2],p[3]);
            int[] pixels=new int[p[2]*p[3]];
            cachedSample.getPixels(pixels,0,p[2],0,0,p[2],p[3]);
            float sum=0;for(int pixel:pixels)sum+=luminance(pixel);
            cachedMean=sum/pixels.length;
            edgeTones.clear();
            owner=new WeakReference<>(skin);
        }
        return cachedSample;
    }
    private final Bitmap skin;
    private final BitmapShader shader;
    private final float mean;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint tonePaint=new Paint();
    private final Matrix matrix=new Matrix();
    CleanCarbon(Context context,Bitmap skin){
        this.skin=skin;
        shader=new BitmapShader(sample(context,skin),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        synchronized(CleanCarbon.class){mean=cachedMean;}
        paint.setShader(shader);
    }
    /** Robust local tone: dark neutral material only, never copy a source edge,
     * reflection, red glow or lettering. Sample both sides separately.
     */
    private float edgeTone(int row,int direction){
        int key=row*2+(direction>0?1:0);
        synchronized(CleanCarbon.class){
            if(owner.get()==skin&&edgeTones.containsKey(key))return edgeTones.get(key);
        }
        int[] values=new int[(skin.getWidth()/3+1)*8];
        int n=0;
        for(int dy=0;dy<8;dy++){
            int y=Math.max(0,Math.min(skin.getHeight()-1,row+direction*dy));
            for(int x=0;x<skin.getWidth();x+=3){
                int c=skin.getPixel(x,y),r=Color.red(c),g=Color.green(c),b=Color.blue(c);
                int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b));
                int v=luminance(c);
                if(hi-lo<=18&&v>=3&&v<=65&&r<=Math.max(g,b)+7)values[n++]=v;
            }
        }
        float target=mean;
        if(n>=32){
            Arrays.sort(values,0,n);
            int a=n/5,z=n-n/5;
            float total=0;for(int i=a;i<z;i++)total+=values[i];
            target=total/(z-a);
        }
        synchronized(CleanCarbon.class){if(owner.get()==skin)edgeTones.put(key,target);}
        return target;
    }
    // A neutral overlay changes local tone smoothly, retaining the actual weave.
    private int tone(float target){
        if(target<mean){
            int alpha=Math.round(255*Math.min(.80f,(mean-target)/Math.max(1f,mean)));
            return Color.argb(alpha,0,0,0);
        }
        int alpha=Math.round(255*Math.min(.25f,(target-mean)/Math.max(1f,255f-mean)));
        return Color.argb(alpha,255,255,255);
    }
    void draw(Canvas canvas,float l,float t,float r,float b,float scale,float phaseX,float phaseY){
        if(scale<=0||r<=l||b<=t)return;
        matrix.setScale(scale,scale);
        matrix.postTranslate(-phaseX,-phaseY);
        shader.setLocalMatrix(matrix);
        canvas.drawRect(l,t,r,b,paint);
    }
    private void grade(Canvas canvas,float l,float t,float r,float b,float top,float bottom){
        if(b<=t||r<=l)return;
        int a=tone(top),z=tone(bottom);
        if(a==z){
            tonePaint.setShader(null);tonePaint.setColor(a);
        }else{
            tonePaint.setColor(Color.WHITE);
            tonePaint.setShader(new LinearGradient(0,t,0,b,new int[]{a,tone((top+bottom)/2),z},
                new float[]{0f,.5f,1f},Shader.TileMode.CLAMP));
        }
        canvas.drawRect(l,t,r,b,tonePaint);
        tonePaint.setShader(null);
    }
    void drawGap(Canvas canvas,float l,float t,float r,float b,float scale,int split,float phaseX,float phaseY){
        draw(canvas,l,t,r,b,scale,phaseX,phaseY);
        grade(canvas,l,t,r,b,edgeTone(split-1,-1),edgeTone(split,1));
    }
    Drawable background(View host){
        return new Drawable(){
            @Override public void draw(Canvas canvas){
                Rect b=getBounds();
                int w=b.width()-host.getPaddingLeft()-host.getPaddingRight();
                int h=b.height()-host.getPaddingTop()-host.getPaddingBottom();
                float scale=Math.min(w/(float)UnifiedNightGeometry.WIDTH,h/(float)UnifiedNightGeometry.HEIGHT);
                CleanCarbon.this.draw(canvas,b.left,b.top,b.right,b.bottom,scale,0,0);
                // The camera/cutout stays safe. Match the top exposed carbon to
                // the header's original tone rather than leave a separate dark stripe.
                float top=edgeTone(0,1),bottom=edgeTone(skin.getHeight()-1,-1);
                grade(canvas,b.left,b.top,b.right,b.bottom,top,bottom);
            }
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        };
    }
}
