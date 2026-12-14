package com.archimede.drivedab;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.lang.ref.WeakReference;

/** In-memory material sample from the single pinned skin, not a component drawable.
 * Coordinates are generated and validated by the build from the clean carbon-only donor.
 */
final class CleanCarbon {
    private static WeakReference<Bitmap> owner=new WeakReference<>(null);
    private static Bitmap cachedSample;
    private static synchronized Bitmap sample(Context context,Bitmap skin){
        if(owner.get()!=skin||cachedSample==null){
            int[] p=context.getResources().getIntArray(R.array.dab_carbon_sample);
            if(p.length!=4||p[0]<0||p[1]<0||p[2]<=0||p[3]<=0||
                p[0]+p[2]>skin.getWidth()||p[1]+p[3]>skin.getHeight())
                throw new IllegalStateException("Invalid verified carbon sample");
            cachedSample=Bitmap.createBitmap(skin,p[0],p[1],p[2],p[3]);
            owner=new WeakReference<>(skin);
        }
        return cachedSample;
    }
    private final BitmapShader shader;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix=new Matrix();
    CleanCarbon(Context context,Bitmap skin){
        shader=new BitmapShader(sample(context,skin),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        paint.setShader(shader);
    }
    void draw(Canvas canvas,float l,float t,float r,float b,float scale){
        if(scale<=0||r<=l||b<=t)return;
        matrix.setScale(scale,scale);
        shader.setLocalMatrix(matrix);
        canvas.drawRect(l,t,r,b,paint);
    }
    Drawable background(){
        return new Drawable(){
            @Override public void draw(Canvas canvas){
                Rect b=getBounds();
                float scale=Math.min(b.width()/(float)UnifiedNightGeometry.WIDTH,
                    b.height()/(float)UnifiedNightGeometry.HEIGHT);
                CleanCarbon.this.draw(canvas,b.left,b.top,b.right,b.bottom,scale);
            }
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        };
    }
}
