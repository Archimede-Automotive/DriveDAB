package com.archimede.drivedab;

/** Source-space mapping shared by raster and Android children. Never stretch a control. */
final class UnifiedNightGeometry {
    static final int WIDTH=941, HEIGHT=1672;
    // Safe intervals after USB, hero, telemetry, actions, favorites heading and presets.
    // Share extra height among five intervals; never extend USB or touch controls.
    // These are the only places where additional vertical material is allowed.
    static final float[] GAP_START={79f,255f,338f,476f,490f,560f};
    static final float[] GAP_END={81f,260f,344f,477f,494f,573f};
    static final float[] WEIGHT={0f,.15f,.34f,.34f,.06f,.11f};
    final int[] starts=new int[GAP_START.length], ends=new int[GAP_START.length];
    final float[] extras=new float[GAP_START.length];
    final float scale, left, right, extraHeight;
    final int viewportWidth,viewportHeight;
    UnifiedNightGeometry(int w,int h){
        viewportWidth=Math.max(0,w);viewportHeight=Math.max(0,h);
        scale=Math.min(viewportWidth/(float)WIDTH,viewportHeight/(float)HEIGHT);
        left=(viewportWidth-WIDTH*scale)/2f;right=left+WIDTH*scale;
        extraHeight=Math.max(0,viewportHeight-HEIGHT*scale);
        float allocated=0;
        for(int i=0;i<starts.length;i++){
            starts[i]=Math.round(GAP_START[i]*HEIGHT/640f);
            ends[i]=Math.round(GAP_END[i]*HEIGHT/640f);
            extras[i]=i==starts.length-1?Math.max(0,extraHeight-allocated):extraHeight*WEIGHT[i];
            allocated+=extras[i];
        }
    }
    // Never use a reported top safety margin larger than the actual cutout
    // when its bounds and waterfall inset are known. Unknown geometry stays safe.
    static int safeTop(int reported,int physicalBottom,int waterfall,boolean known){
        if(!known)return Math.max(0,reported);
        return Math.max(Math.max(0,physicalBottom),Math.max(0,waterfall));
    }
    int insertion(int i){return (starts[i]+ends[i])/2;}
    float sourceY(float y){
        float out=y*scale;
        for(int i=0;i<starts.length;i++)if(y>=insertion(i))out+=extras[i];
        return out;
    }
    int x(float reference){return Math.round(left+reference*WIDTH/360f*scale);}
    int y(float reference){return Math.round(sourceY(reference*HEIGHT/640f));}
    float font(float reference){return reference*WIDTH/360f*scale;}
    boolean crossesExpansion(float a,float b){
        float start=a*HEIGHT/640f,end=b*HEIGHT/640f;
        for(int i=0;i<starts.length;i++)if(start<ends[i]&&end>starts[i])return true;
        return false;
    }
}
