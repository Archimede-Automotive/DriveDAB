package com.archimede.drivedab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Reference positions use the 360x640 inspection grid mapped to exact 941x1672 source. */
final class UnifiedNightLayout extends ViewGroup {
    private final Bitmap skin;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF target=new RectF();
    private float scale,originX,originY;
    static final class Position extends ViewGroup.LayoutParams {
        final float l,t,r,b,font;
        Position(float l,float t,float r,float b,float font){
            super(0,0);this.l=l;this.t=t;this.r=r;this.b=b;this.font=font;
        }
    }
    UnifiedNightLayout(Context context,Bitmap skin){
        super(context);this.skin=skin;setWillNotDraw(false);setBackgroundColor(Color.BLACK);
        setClipChildren(true);setClipToPadding(true);
    }
    void place(View child,float l,float t,float r,float b,float font){
        addView(child,new Position(l,t,r,b,font));
    }
    private void fit(int w,int h){
        scale=Math.min(w/(float)skin.getWidth(),h/(float)skin.getHeight());
        originX=(w-skin.getWidth()*scale)/2f;originY=(h-skin.getHeight()*scale)/2f;
        target.set(originX,originY,originX+skin.getWidth()*scale,originY+skin.getHeight()*scale);
    }
    private int x(float n){return Math.round(originX+n*skin.getWidth()/360f*scale);}
    private int y(float n){return Math.round(originY+n*skin.getHeight()/640f*scale);}
    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);setMeasuredDimension(w,h);fit(w,h);
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);Position p=(Position)child.getLayoutParams();
            if(child instanceof TextView&&p.font>0){
                float px=p.font*skin.getWidth()/360f*scale;
                if(Math.abs(((TextView)child).getTextSize()-px)>.1f)((TextView)child).setTextSize(TypedValue.COMPLEX_UNIT_PX,px);
            }
            child.measure(MeasureSpec.makeMeasureSpec(Math.max(0,x(p.r)-x(p.l)),MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0,y(p.b)-y(p.t)),MeasureSpec.EXACTLY));
        }
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        fit(r-l,b-t);
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);Position p=(Position)child.getLayoutParams();
            child.layout(x(p.l),y(p.t),x(p.r),y(p.b));
        }
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawBitmap(skin,null,target,paint);
    }
    static Drawable controlBackground(){
        StateListDrawable faces=new StateListDrawable();
        faces.addState(new int[]{android.R.attr.state_selected},border(0x66ee1520,0x14ee1520));
        faces.addState(new int[]{-android.R.attr.state_enabled},border(Color.TRANSPARENT,0x26000000));
        faces.addState(new int[]{android.R.attr.state_focused},border(0x99ffffff,Color.TRANSPARENT));
        faces.addState(new int[]{},border(Color.TRANSPARENT,Color.TRANSPARENT));
        return new RippleDrawable(ColorStateList.valueOf(0x55ef1722),faces,border(Color.TRANSPARENT,Color.WHITE));
    }
    private static GradientDrawable border(int stroke,int fill){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(8);g.setStroke(2,stroke);return g;
    }
}
