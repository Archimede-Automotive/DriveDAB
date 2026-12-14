package com.archimede.drivedab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

/** One raster, with extra height inserted exclusively in unoccupied source intervals. */
final class UnifiedNightLayout extends ViewGroup {
    private final Bitmap skin;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect sourceRect=new Rect();
    private final RectF targetRect=new RectF();
    private UnifiedNightGeometry geometry;
    static final class Position extends ViewGroup.LayoutParams {
        final float l,t,r,b,font;
        Position(float l,float t,float r,float b,float font){
            super(0,0);this.l=l;this.t=t;this.r=r;this.b=b;this.font=font;
        }
    }
    UnifiedNightLayout(Context context,Bitmap skin){
        super(context);this.skin=skin;setWillNotDraw(false);setBackgroundColor(0xff101113);
        setClipChildren(true);setClipToPadding(true);
    }
    void place(View child,float l,float t,float r,float b,float font){
        addView(child,new Position(l,t,r,b,font));
    }
    private void fit(int w,int h){
        if(geometry==null||geometry.viewportWidth!=w||geometry.viewportHeight!=h)
            geometry=new UnifiedNightGeometry(w,h);
    }
    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);setMeasuredDimension(w,h);fit(w,h);
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);Position p=(Position)child.getLayoutParams();
            if(child instanceof TextView&&p.font>0){
                float px=geometry.font(p.font);
                if(Math.abs(((TextView)child).getTextSize()-px)>.1f)((TextView)child).setTextSize(TypedValue.COMPLEX_UNIT_PX,px);
            }
            child.measure(MeasureSpec.makeMeasureSpec(Math.max(0,geometry.x(p.r)-geometry.x(p.l)),MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0,geometry.y(p.b)-geometry.y(p.t)),MeasureSpec.EXACTLY));
        }
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        fit(r-l,b-t);
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);Position p=(Position)child.getLayoutParams();
            child.layout(geometry.x(p.l),geometry.y(p.t),geometry.x(p.r),geometry.y(p.b));
        }
    }
    private void band(Canvas canvas,int a,int b,float top,float bottom,boolean reflect){
        if(b<=a||bottom<=top)return;
        sourceRect.set(0,a,skin.getWidth(),b);
        targetRect.set(geometry.left,top,geometry.right,bottom);
        if(reflect){
            int save=canvas.save();canvas.scale(1f,-1f,0f,(top+bottom)/2f);
            canvas.drawBitmap(skin,sourceRect,targetRect,paint);canvas.restoreToCount(save);
        }else canvas.drawBitmap(skin,sourceRect,targetRect,paint);
    }
    private void expandedGap(Canvas canvas,int a,int b,float top,float bottom){
        float natural=(b-a)*geometry.scale;
        if(natural<=0)return;
        if(bottom-top-natural<.01f){band(canvas,a,b,top,bottom,false);return;}
        // Original material at its original uniform scale, continued only in the
        // new negative space. Both boundary edges stay anchored to the source.
        // No independent drawable, resampling of controls, or global carbon tile.
        float middle=(top+bottom)/2f;
        int save=canvas.save();canvas.clipRect(geometry.left,top,geometry.right,middle);
        for(int n=0;top+n*natural<middle;n++)
            band(canvas,a,b,top+n*natural,top+(n+1)*natural,(n&1)!=0);
        canvas.restoreToCount(save);
        save=canvas.save();canvas.clipRect(geometry.left,middle,geometry.right,bottom);
        for(int n=0;bottom-n*natural>middle;n++)
            band(canvas,a,b,bottom-(n+1)*natural,bottom-n*natural,(n&1)!=0);
        canvas.restoreToCount(save);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(geometry==null||geometry.scale<=0)return;
        if(geometry.extraHeight<.01f){
            band(canvas,0,skin.getHeight(),0,skin.getHeight()*geometry.scale,false);return;
        }
        int last=0;
        for(int i=0;i<geometry.starts.length;i++){
            int a=geometry.starts[i],b=geometry.ends[i];
            band(canvas,last,a,geometry.sourceY(last),geometry.sourceY(a),false);
            expandedGap(canvas,a,b,geometry.sourceY(a),geometry.sourceY(b));
            last=b;
        }
        band(canvas,last,skin.getHeight(),geometry.sourceY(last),geometry.sourceY(skin.getHeight()),false);
    }
    static Drawable controlBackground(){return controlBackground(false);}
    static Drawable controlBackground(boolean circular){
        StateListDrawable faces=new StateListDrawable();
        faces.addState(new int[]{-android.R.attr.state_enabled},border(Color.TRANSPARENT,0x22000000,circular));
        faces.addState(new int[]{android.R.attr.state_pressed},border(0x99ef1722,0x25ef1722,circular));
        faces.addState(new int[]{android.R.attr.state_selected},border(0xbbee1520,0x12ee1520,circular));
        faces.addState(new int[]{android.R.attr.state_activated},border(0x77ef1722,0x09ef1722,circular));
        faces.addState(new int[]{android.R.attr.state_focused},border(0x99ffffff,Color.TRANSPARENT,circular));
        faces.addState(new int[]{},border(Color.TRANSPARENT,Color.TRANSPARENT,circular));
        return new RippleDrawable(ColorStateList.valueOf(0x55ef1722),faces,border(Color.TRANSPARENT,Color.WHITE,circular));
    }
    private static GradientDrawable border(int stroke,int fill,boolean circular){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);
        if(circular)g.setShape(GradientDrawable.OVAL);else g.setCornerRadius(8);
        if(stroke!=Color.TRANSPARENT)g.setStroke(2,stroke);return g;
    }
    /** The ring and chrome remain baked; only the real action glyph is native. */
    static final class PlaybackButton extends Button {
        private final boolean stop;
        private final Paint glyph=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path triangle=new Path();
        PlaybackButton(Context context,boolean stop){super(context);this.stop=stop;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float d=Math.min(getWidth(),getHeight())*.27f;
            glyph.setStyle(Paint.Style.FILL);
            glyph.setColor(isEnabled()?0xffeeeeee:0xff9a9da0);
            if(stop){
                float q=d*.42f;c.drawRoundRect(cx-q,cy-q,cx+q,cy+q,q*.12f,q*.12f,glyph);
            }else{
                // The centroid, rather than the bounding box of a triangle, is centered.
                triangle.reset();triangle.moveTo(cx-d/3f,cy-d/2f);
                triangle.lineTo(cx+2*d/3f,cy);triangle.lineTo(cx-d/3f,cy+d/2f);
                triangle.close();c.drawPath(triangle,glyph);
            }
        }
    }
}
