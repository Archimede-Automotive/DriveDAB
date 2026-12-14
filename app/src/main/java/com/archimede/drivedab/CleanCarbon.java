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
    private static final int COLUMNS=17;
    private static final Map<Integer,float[]> edgeProfiles=new HashMap<>();
    private static final Map<Integer,Bitmap> gapMaps=new HashMap<>();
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
            edgeProfiles.clear();gapMaps.clear();
            owner=new WeakReference<>(skin);
        }
        return cachedSample;
    }
    private final Bitmap skin;
    private final BitmapShader shader;
    private final float mean;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint tonePaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF gradeBounds=new RectF();
    private final Matrix matrix=new Matrix();
    CleanCarbon(Context context,Bitmap skin){
        this.skin=skin;
        shader=new BitmapShader(sample(context,skin),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        synchronized(CleanCarbon.class){mean=cachedMean;}
        paint.setShader(shader);
    }
    /** Measure clean material independently across the width of each seam.
     * Reject bright, colored and strongly discontinuous pixels; use a trimmed mean
     * and interpolate missing bins instead of copying a chrome edge.
     */
    private float[] edgeProfile(int row,int direction){
        int key=row*2+(direction>0?1:0);
        synchronized(CleanCarbon.class){
            if(owner.get()==skin&&edgeProfiles.containsKey(key))return edgeProfiles.get(key);
        }
        float[] profile=new float[COLUMNS];
        Arrays.fill(profile,Float.NaN);
        int[] values=new int[512];
        for(int col=0;col<COLUMNS;col++){
            int cx=Math.round(col*(skin.getWidth()-1f)/(COLUMNS-1));
            int n=0;
            for(int dy=0;dy<10;dy++){
                int y=Math.max(0,Math.min(skin.getHeight()-1,row+direction*dy));
                for(int x=Math.max(1,cx-30);x<Math.min(skin.getWidth()-1,cx+31);x+=2){
                    int c=skin.getPixel(x,y),r=Color.red(c),g=Color.green(c),b=Color.blue(c);
                    int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b)),v=luminance(c);
                    if(hi-lo>18||v<3||v>65||r>Math.max(g,b)+7)continue;
                    if(Math.abs(luminance(skin.getPixel(x-1,y))-v)>12||
                       Math.abs(luminance(skin.getPixel(x+1,y))-v)>12)continue;
                    values[n++]=v;
                }
            }
            if(n>=24){
                Arrays.sort(values,0,n);
                int l=n/5,h=n-n/5;
                float sum=0;for(int i=l;i<h;i++)sum+=values[i];
                profile[col]=sum/(h-l);
            }
        }
        for(int i=0;i<COLUMNS;i++)if(Float.isNaN(profile[i])){
            int l=i-1,r=i+1;
            while(l>=0&&Float.isNaN(profile[l]))l--;
            while(r<COLUMNS&&Float.isNaN(profile[r]))r++;
            if(l>=0&&r<COLUMNS)profile[i]=profile[l]+(profile[r]-profile[l])*(i-l)/(r-l);
            else profile[i]=l>=0?profile[l]:r<COLUMNS?profile[r]:mean;
        }
        float[] smooth=profile.clone();
        for(int i=0;i<COLUMNS;i++)
            smooth[i]=(profile[Math.max(0,i-1)]+2*profile[i]+profile[Math.min(COLUMNS-1,i+1)])/4f;
        synchronized(CleanCarbon.class){if(owner.get()==skin)edgeProfiles.put(key,smooth);}
        return smooth;
    }
    private Bitmap seamMap(int split){
        synchronized(CleanCarbon.class){if(owner.get()==skin&&gapMaps.containsKey(split))return gapMaps.get(split);}
        float[] top=edgeProfile(split-1,-1),bottom=edgeProfile(split,1);
        Bitmap map=profileMap(top,bottom);
        synchronized(CleanCarbon.class){if(owner.get()==skin)gapMaps.put(split,map);}
        return map;
    }
    private Bitmap profileMap(float[] top,float[] bottom){
        final int rows=9;
        int[] pixels=new int[COLUMNS*rows];
        for(int y=0;y<rows;y++){
            float t=y/(float)(rows-1);t=t*t*(3-2*t);
            for(int x=0;x<COLUMNS;x++)pixels[y*COLUMNS+x]=tone(top[x]+(bottom[x]-top[x])*t);
        }
        return Bitmap.createBitmap(pixels,COLUMNS,rows,Bitmap.Config.ARGB_8888);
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
    private void grade(Canvas canvas,float l,float t,float r,float b,Bitmap map){
        if(b<=t||r<=l)return;
        gradeBounds.set(l,t,r,b);
        canvas.drawBitmap(map,null,gradeBounds,tonePaint);
    }
    void drawGap(Canvas canvas,float l,float t,float r,float b,float scale,int split,float phaseX,float phaseY){
        draw(canvas,l,t,r,b,scale,phaseX,phaseY);
        // Same carbon sample and scale, only a bounded neutral tone field.
        // Match horizontal as well as vertical variation; do not blur the weave.
        grade(canvas,l,t,r,b,seamMap(split));
    }
    Drawable background(View host){
        return new Drawable(){
            private Bitmap topMap,bottomMap;
            @Override public void draw(Canvas canvas){
                Rect b=getBounds();
                int w=b.width()-host.getPaddingLeft()-host.getPaddingRight();
                int h=b.height()-host.getPaddingTop()-host.getPaddingBottom();
                float scale=Math.min(w/(float)UnifiedNightGeometry.WIDTH,h/(float)UnifiedNightGeometry.HEIGHT);
                CleanCarbon.this.draw(canvas,b.left,b.top,b.right,b.bottom,scale,0,0);
                // The camera/cutout stays safe. Match the top exposed carbon to
                // the header's original tone rather than leave a separate dark stripe.
                if(topMap==null){
                    float[] top=edgeProfile(0,1),bottom=edgeProfile(skin.getHeight()-1,-1);
                    topMap=profileMap(top,top);bottomMap=profileMap(bottom,bottom);
                }
                // Grade each exposed inset to its own adjacent skin, not across the whole screen.
                grade(canvas,b.left,b.top,b.right,b.top+host.getPaddingTop(),topMap);
                grade(canvas,b.left,b.bottom-host.getPaddingBottom(),b.right,b.bottom,bottomMap);
            }
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        };
    }
}
