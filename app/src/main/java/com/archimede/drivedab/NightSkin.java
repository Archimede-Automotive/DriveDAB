package com.archimede.drivedab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import java.util.HashMap;
import java.util.Map;

/** Player-only V2 assets, pinned to DriveHub 56816088. No radio state or hitboxes. */
final class NightSkin {
    private final Context context;
    private final Map<String,Bitmap> bitmaps=new HashMap<>();
    private static final Rect GLOW_BOX=new Rect(27,18,913,1652);
    NightSkin(Context context){this.context=context;}
    private Bitmap bitmap(String name){
        Bitmap b=bitmaps.get(name);
        if(b==null){
            int id=context.getResources().getIdentifier("dab_v2_"+name.replace('-','_'),"drawable",context.getPackageName());
            if(id==0)throw new IllegalStateException("Missing pinned drawable: "+name);
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;
            b=BitmapFactory.decodeResource(context.getResources(),id,opts);
            if(b==null)throw new IllegalStateException("Invalid pinned drawable: "+name);
            bitmaps.put(name,b);
        }
        return b;
    }
    Drawable texture(){
        BitmapDrawable d=new BitmapDrawable(context.getResources(),bitmap("carbon-repeat"));
        d.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);d.setFilterBitmap(true);return d;
    }
    Drawable transparentControl(){
        return new RippleDrawable(ColorStateList.valueOf(0x44ef1722),new ColorDrawable(Color.TRANSPARENT),new ColorDrawable(Color.WHITE));
    }
    Drawable playbackGlyph(String kind,boolean enabled){
        String name;
        switch(kind){
            case "previous":name="playback-previous-glyph";break;
            case "play":name="playback-play-glyph";break;
            case "next":name="playback-next-glyph";break;
            default:return null;
        }
        BitmapDrawable d=new BitmapDrawable(context.getResources(),bitmap(name));
        d.setFilterBitmap(true);d.setAlpha(enabled?255:125);return d;
    }
    Drawable panel(String name){return new Panel(bitmap(name),bitmap("red-glow"),sourceBox(name));}
    private static Rect sourceBox(String name){
        switch(name){
            case "header-shell":return new Rect(26,18,913,200);
            case "hero-shell":return new Rect(35,215,922,661);
            case "cover-shell":return new Rect(53,255,404,633);
            case "telemetry-shell":return new Rect(25,687,909,875);
            case "playback-left-shell":return new Rect(47,927,282,1097);
            case "playback-right-shell":return new Rect(660,926,898,1096);
            case "playback-center-ring":return new Rect(357,899,583,1125);
            case "actions-shell":return new Rect(27,1138,913,1218);
            case "favorite-1-shell":return new Rect(34,1253,194,1449);
            case "favorite-2-shell":return new Rect(212,1253,374,1448);
            case "favorite-3-shell":return new Rect(392,1249,551,1450);
            case "favorite-4-shell":return new Rect(559,1249,726,1448);
            case "favorite-5-shell":return new Rect(738,1250,901,1448);
            case "dock-shell":return new Rect(25,1507,915,1654);
            default:throw new IllegalArgumentException(name);
        }
    }
    private static final class Panel extends Drawable {
        private final Bitmap face,glow;
        private final Rect box,intersection,glowSrc=new Rect();
        private final RectF glowDst=new RectF();
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Paint feedback=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean hasGlow;
        private boolean pressed;
        Panel(Bitmap face,Bitmap glow,Rect box){
            this.face=face;this.glow=glow;this.box=box;
            intersection=new Rect(box);hasGlow=intersection.intersect(GLOW_BOX);
            if(hasGlow){glowSrc.set(intersection);glowSrc.offset(-GLOW_BOX.left,-GLOW_BOX.top);}
        }
        @Override protected void onBoundsChange(Rect b){
            if(hasGlow){float sx=b.width()/(float)box.width(),sy=b.height()/(float)box.height();
                glowDst.set(b.left+(intersection.left-box.left)*sx,b.top+(intersection.top-box.top)*sy,b.left+(intersection.right-box.left)*sx,b.top+(intersection.bottom-box.top)*sy);}
        }
        @Override public void draw(Canvas c){
            c.drawBitmap(face,null,getBounds(),p);
            if(hasGlow)c.drawBitmap(glow,glowSrc,glowDst,p);
            if(pressed){feedback.setColor(0x33ef1722);c.drawRect(getBounds(),feedback);}
        }
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] state){
            boolean now=false;for(int s:state)if(s==android.R.attr.state_pressed)now=true;
            if(now==pressed)return false;pressed=now;invalidateSelf();return true;
        }
        @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
