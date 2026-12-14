import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import javax.imageio.ImageIO;

/** Deterministic, narrow pixel edits to the immutable 0.1.4 skin; no new drawable. */
public class RefineUnifiedSkin {
    private final BufferedImage original, out;
    private final BitSet changed=new BitSet();
    private int aligned, skipped;
    private static final int W=941,H=1672;
    RefineUnifiedSkin(BufferedImage source){
        original=source;out=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        out.setRGB(0,0,W,H,source.getRGB(0,0,W,H,null,0,W),0,W);
    }
    private static int x(double n){return (int)Math.round(n*W/360);}
    private static int y(double n){return (int)Math.round(n*H/640);}
    private static int clamp(int n,int a,int b){return Math.max(a,Math.min(b,n));}
    private static int r(int c){return c>>16&255;}
    private static int g(int c){return c>>8&255;}
    private static int b(int c){return c&255;}
    private static int lum(int c){return (54*r(c)+183*g(c)+19*b(c))/256;}
    private static int rgb(int r,int g,int b){return 0xff000000|(clamp(r,0,255)<<16)|(clamp(g,0,255)<<8)|clamp(b,0,255);}
    private static int mix(int a,int b,double t){
        return rgb((int)Math.round(r(a)*(1-t)+r(b)*t),(int)Math.round(g(a)*(1-t)+g(b)*t),(int)Math.round(b(a)*(1-t)+b(b)*t));
    }
    private void put(int x,int y,int c){
        if((out.getRGB(x,y)&0xffffff)!=(c&0xffffff)){out.setRGB(x,y,c);changed.set(y*W+x);}
    }
    private int neighborMedian(int xx,int yy){
        int[] v=new int[8];int i=0;
        for(int dy=-2;dy<=2;dy+=2)for(int dx=-2;dx<=2;dx+=2)
            if(dx!=0||dy!=0)v[i++]=lum(original.getRGB(clamp(xx+dx,0,W-1),clamp(yy+dy,0,H-1)));
        Arrays.sort(v);return (v[3]+v[4])/2;
    }
    private void clean(double l,double t,double r,double b,boolean isolated){
        for(int yy=y(t);yy<y(b);yy++)for(int xx=x(l);xx<x(r);xx++){
            int p=out.getRGB(xx,yy),v=lum(p);
            int hi=Math.max(r(p),Math.max(g(p),b(p))),lo=Math.min(r(p),Math.min(g(p),b(p)));
            // Only chromatic leftovers in previously blank content; neutral chrome is untouched.
            if(hi-lo>23)put(xx,yy,rgb(v,v,v));
            if(isolated&&v>76&&neighborMedian(xx,yy)<35){
                int z=neighborMedian(xx,yy);put(xx,yy,rgb(z,z,z+1));
            }
        }
    }
    private static boolean ink(int p){return lum(p)>115||(r(p)>115&&r(p)>g(p)+32&&r(p)>b(p)+32);}
    // Move a small existing glyph group at native pixel resolution inside its own
    // dark face. Reject unsafe/ambiguous bounds; no repaint of chrome or global surface.
    private void centerBand(String name,double l,double t,double rr,double bb,double al,double at,double ar,double ab,double cx,double cy,boolean vertical){
        int x0=x(l),x1=x(rr),y0=y(t),y1=y(bb);
        int minX=W,maxX=-1,minY=H,maxY=-1,n=0;
        for(int yy=y(at);yy<y(ab);yy++)for(int xx=x(al);xx<x(ar);xx++)if(ink(out.getRGB(xx,yy))){
            n++;minX=Math.min(minX,xx);maxX=Math.max(maxX,xx);minY=Math.min(minY,yy);maxY=Math.max(maxY,yy);
        }
        if(n<15){skipped++;System.out.println(name+": no unambiguous original glyph");return;}
        int dx=clamp(x(cx)-(minX+maxX)/2,-x(6),x(6)),dy=vertical?clamp(y(cy)-(minY+maxY)/2,-y(3),y(3)):0;
        if(minX+Math.min(0,dx)<x0+5||maxX+Math.max(0,dx)>=x1-5||minY+Math.min(0,dy)<y0+3||maxY+Math.max(0,dy)>=y1-3){
            skipped++;System.out.println(name+": preserve original (insufficient clean margin)");return;
        }
        if(dx==0&&dy==0){aligned++;System.out.println(name+": already centered");return;}
        int ww=x1-x0,hh=y1-y0;int[] pixels=out.getRGB(x0,y0,ww,hh,null,0,ww);
        // Select the actual original glyph and a small native-pixel antialias halo.
        // Leave the surrounding face byte-identical rather than translating a whole band.
        boolean[] glyphMask=new boolean[ww*hh];
        for(int yy=minY-3;yy<=maxY+3;yy++)for(int xx=minX-3;xx<=maxX+3;xx++){
            int i=xx-x0,j=yy-y0;
            if(i<3||j<3||i>=ww-3||j>=hh-3)continue;
            int color=pixels[j*ww+i];
            if(!(ink(color)||lum(color)>62||(r(color)>70&&r(color)>g(color)+25&&r(color)>b(color)+25)))continue;
            for(int sy=-2;sy<=2;sy++)for(int sx=-2;sx<=2;sx++)
                glyphMask[(j+sy)*ww+i+sx]=true;
        }
        int before=changed.cardinality();
        for(int j=0;j<hh;j++)for(int i=0;i<ww;i++){
            int source=clamp(j-dy,0,hh-1)*ww+clamp(i-dx,0,ww-1),dest=j*ww+i;
            if(!glyphMask[dest]&&!glyphMask[source])continue;
            int sample=pixels[source],old=pixels[dest];
            double feather=Math.min(1.0,Math.min(Math.min(i,ww-1-i),Math.min(j,hh-1-j))/3.0);
            put(x0+i,y0+j,mix(old,sample,feather));
        }
        aligned++;System.out.println(name+": original glyph shift "+dx+","+dy+" px; changed "+(changed.cardinality()-before)+" pixels");
    }
    private int rimP90(double l,double t,double rr,double bb){
        ArrayList<Integer> values=new ArrayList<>();
        int x0=x(l),x1=x(rr),y0=y(t),y1=y(bb),border=x(2.2);
        for(int yy=y0;yy<y1;yy++)for(int xx=x0;xx<x1;xx++)
            if(Math.min(Math.min(xx-x0,x1-1-xx),Math.min(yy-y0,y1-1-yy))<border)
                values.add(lum(out.getRGB(xx,yy)));
        values.sort(Integer::compare);return values.get((int)(.9*(values.size()-1)));
    }
    private void harmonizeFirstFavorite(){
        int v=rimP90(9,495,76,559);
        int[] others={rimP90(80,495,145,559),rimP90(150,495,214,559),rimP90(219,495,283,559),rimP90(289,495,355,559)};
        Arrays.sort(others);double target=(others[1]+others[2])/2.0;
        double gain=v<20?1:Math.max(.88,Math.min(1.10,target/v));
        int x0=x(9),x1=x(76),y0=y(495),y1=y(559),border=x(3);
        for(int yy=y0;yy<y1;yy++)for(int xx=x0;xx<x1;xx++){
            int dist=Math.min(Math.min(xx-x0,x1-1-xx),Math.min(yy-y0,y1-1-yy));
            if(dist>=border)continue;
            int p=out.getRGB(xx,yy);
            if(lum(p)<35)continue;
            double f=1+(gain-1)*Math.min(1.0,(border-dist)/3.0);
            put(xx,yy,rgb((int)Math.round(r(p)*f),(int)Math.round(g(p)*f),(int)Math.round(b(p)*f)));
        }
        System.out.println("Favorite baseline rim gain "+gain+"; original contours retained");
    }
    private void refine(){
        // Previously blank artwork and metadata surfaces only, excluding the red divider.
        clean(14.5,98,155.5,242,false);
        clean(16,101,154,239,true);
        clean(163,88,350,167,true);
        clean(163,173,350,248,true);
        clean(12,268,349,330,true);
        for(double[] a:new double[][]{{12,72},{83,141},{153,210},{222,279},{292,351}})
            clean(a[0]+2,502,a[1]-2,553,true);
        harmonizeFirstFavorite();
        // Keep original artwork and typography of the controls; move only glyph regions.
        centerBand("previous",63,365,122,403,76,372,113,397,91.5,384,true);
        centerBand("next",239,365,300,403,248,372,283,397,269.5,384,true);
        double[][] cells={{5,96},{97,180},{181,263},{264,355}};
        for(int i=0;i<cells.length;i++){
            double l=cells[i][0],r=cells[i][1],cx=(l+r)/2;
            centerBand("dock-icon-"+(i+1),l+4,582,r-4,609,l+11,585,r-11,605,cx,596,false);
            centerBand("dock-label-"+(i+1),l+3,607,r-3,628,l+5,609,r-5,625,cx,617,false);
        }
    }
    // Only the observed red residue on the right cover rim is authorized here.
    private void cleanCoverRightEdge(){
        int count=0;
        for(int yy=y(97);yy<y(243);yy++)for(int xx=x(151.5);xx<x(159);xx++){
            int p=out.getRGB(xx,yy);
            if(r(p)>Math.max(g(p),b(p))+8){
                int v=lum(p);put(xx,yy,rgb(v,v,v));count++;
            }
        }
        if(count>2000)throw new IllegalStateException("Cover correction is not local: "+count);
        for(int yy=y(97);yy<y(243);yy++)for(int xx=x(151.5);xx<x(159);xx++){
            int p=out.getRGB(xx,yy);
            if(r(p)>Math.max(g(p),b(p))+8)throw new IllegalStateException("Residual red edge pixel");
        }
        System.out.println("Cover red residue: "+count+" pixels neutralized; luminance/geometry preserved");
    }
    // Two small visible highlights on the otherwise continuous right cover rim
    // observed on the Samsung 0.1.6 screenshot. Compare only along the same rim.
    private void cleanCoverLightSpecks(){
        int count=0;
        for(double[] band:new double[][]{{179,191},{212,225}}){
            int y0=y(band[0]),y1=y(band[1]),x0=x(154),x1=x(158);
            int[] column=out.getRGB(x0,y0-20,x1-x0,y1-y0+40,null,0,x1-x0);
            int width=x1-x0;
            for(int yy=y0;yy<y1;yy++)for(int xx=x0;xx<x1;xx++){
                int i=(yy-y0+20)*width+xx-x0,p=column[i],v=lum(p);
                int[] near=new int[8];int j=0;
                for(int d:new int[]{-16,-12,-8,-4,4,8,12,16})near[j++]=lum(column[i+d*width]);
                Arrays.sort(near);int med=(near[3]+near[4])/2;
                if(v>65&&v>med+19&&near[6]-near[1]<23){
                    // Preserve the vertical chrome profile and remove isolated excess only.
                    int z=Math.min(v,med+3);put(xx,yy,rgb(z,z,z));count++;
                }
            }
        }
        if(count>750)throw new IllegalStateException("Cover highlight correction exceeded local bound");
        System.out.println("Cover rim isolated highlights: "+count+" pixels corrected");
    }
    private void softenFirstFavoriteHalo(){
        // Only the diffuse OUTER margin; do not alter any slot's chrome contour.
        int count=0;
        for(int yy=y(492);yy<y(562);yy++)for(int xx=x(6);xx<x(79);xx++){
            boolean outer=xx<x(9)||xx>=x(76)||yy<y(495)||yy>=y(559);
            if(!outer)continue;
            int c=out.getRGB(xx,yy),v=lum(c);
            if(v<16||v>72||Math.max(r(c),Math.max(g(c),b(c)))-Math.min(r(c),Math.min(g(c),b(c)))>18)continue;
            int offset=xx-x(9);
            int other1=lum(out.getRGB(x(79)+offset,yy));
            int other2=lum(out.getRGB(x(149)+offset,yy));
            int other3=lum(out.getRGB(x(219)+offset,yy));
            int[] peers={other1,other2,other3};Arrays.sort(peers);
            if(v<=peers[1]+10)continue;
            int delta=Math.min(9,Math.max(1,(v-peers[1])/3));
            put(xx,yy,rgb(r(c)-delta,g(c)-delta,b(c)-delta));count++;
        }
        if(count>3000)throw new IllegalStateException("Favorite halo correction exceeded local bound");
        System.out.println("First favorite diffuse halo: "+count+" pixels softly balanced; chrome unchanged");
    }
    private static int distance(int a,int b){
        return Math.abs(r(a)-r(b))+Math.abs(g(a)-g(b))+Math.abs(b(a)-b(b));
    }
    // Search only the clean diagonal carbon flank to the left/right of playback,
    // away from all chrome, ring, icons, labels, borders and illumination.
    // Reject chromatic, bright, flat or conspicuously mismatched candidates.
    private void selectCarbon(File xml)throws Exception{
        int[] best=null;double bestScore=Double.POSITIVE_INFINITY,bestSeam=0,bestSd=0;
        int[][] regions={{x(12),y(352),x(45),y(419)},{x(315),y(352),x(348),y(419)}};
        for(int[] region:regions)for(int size:new int[]{48,56,64,72,80}){
            for(int yy=region[1];yy+size<=region[3];yy+=4)for(int xx=region[0];xx+size<=region[2];xx+=4){
                int[] p=out.getRGB(xx,yy,size,size,null,0,size);
                int max=0,min=255;double sum=0,sq=0;boolean safe=true;
                for(int c:p){
                    int v=lum(c);int chroma=Math.max(r(c),Math.max(g(c),b(c)))-Math.min(r(c),Math.min(g(c),b(c)));
                    if(v>100||chroma>25||r(c)>Math.max(g(c),b(c))+9){safe=false;break;}
                    max=Math.max(max,v);min=Math.min(min,v);sum+=v;sq+=v*v;
                }
                if(!safe)continue;
                double mean=sum/p.length,sd=Math.sqrt(Math.max(0,sq/p.length-mean*mean));
                if(mean<5||mean>65||sd<1.6||sd>24||max-min<7)continue;
                double seam=0,local=0;
                for(int i=0;i<size;i++){
                    seam+=distance(p[i*size],p[i*size+size-1])+distance(p[i],p[(size-1)*size+i]);
                    local+=distance(p[i*size],p[i*size+1])+distance(p[i*size+size-2],p[i*size+size-1]);
                    local+=distance(p[i],p[size+i])+distance(p[(size-2)*size+i],p[(size-1)*size+i]);
                }
                seam/=6.0*size;local/=12.0*size;
                if(seam>12||seam>Math.max(3,local*2.5))continue;
                double score=seam+Math.max(0,seam-local)*.5+48.0/size-sd*.05;
                if(score<bestScore){bestScore=score;best=new int[]{xx,yy,size,size};bestSeam=seam;bestSd=sd;}
            }
        }
        if(best==null)throw new IllegalStateException("No verified clean carbon sample; refusing decorated or flat fallback");
        xml.getParentFile().mkdirs();
        String data="<resources><integer-array name=\"dab_carbon_sample\">";
        for(int v:best)data+="<item>"+v+"</item>";
        data+="</integer-array></resources>";
        java.nio.file.Files.writeString(xml.toPath(),data);
        System.out.println("Clean carbon donor "+Arrays.toString(best)+"; seam mean="+bestSeam+"; contrast sd="+bestSd+"; no bright/chromatic/decorative pixels accepted");
    }
    public static void main(String[] args)throws Exception{
        BufferedImage src=ImageIO.read(new File(args[0]));
        if(src==null||src.getWidth()!=W||src.getHeight()!=H)throw new IllegalStateException("Pinned skin dimensions");
        RefineUnifiedSkin s=new RefineUnifiedSkin(src);s.refine();
        s.cleanCoverRightEdge();
        s.cleanCoverLightSpecks();
        s.softenFirstFavoriteHalo();
        s.selectCarbon(new File(args[2]));
        if(s.changed.cardinality()>W*H*.035)throw new IllegalStateException("Excessive modification of frozen baseline: "+s.changed.cardinality());
        for(int yy=0;yy<H;yy++)for(int xx=0;xx<W;xx++)
            if(!s.changed.get(yy*W+xx)&&(src.getRGB(xx,yy)&0xffffff)!=(s.out.getRGB(xx,yy)&0xffffff))
                throw new IllegalStateException("Untracked pixel change");
        if(!ImageIO.write(s.out,"png",new File(args[1])))throw new IllegalStateException("PNG writer absent");
        BufferedImage verified=ImageIO.read(new File(args[1]));
        if(verified.getWidth()!=W||verified.getHeight()!=H)throw new IllegalStateException("Output geometry");
        System.out.println("Refinement: "+s.changed.cardinality()+" modified source pixels; "+s.aligned+" centered/already centered; "+s.skipped+" original groups retained for visual review. One PNG only.");
    }
}
