import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
/** Compare decoded visible pixels. AAPT may re-encode PNG or strip nine-patch guides.
 * Original GT resources are checked byte-for-byte, never by this comparator.
 */
public final class RasterCompare {
    public static void main(String[] args)throws Exception{
        BufferedImage packaged=ImageIO.read(new File(args[0]));
        BufferedImage source=ImageIO.read(new File(args[1]));
        if(packaged==null||source==null)System.exit(1);
        int border=0;
        if(args[2].equals("true")&&source.getWidth()==packaged.getWidth()+2&&source.getHeight()==packaged.getHeight()+2)border=1;
        if(source.getWidth()!=packaged.getWidth()+2*border||source.getHeight()!=packaged.getHeight()+2*border)System.exit(1);
        for(int y=0;y<packaged.getHeight();y++)for(int x=0;x<packaged.getWidth();x++){
            int a=packaged.getRGB(x,y),b=source.getRGB(x+border,y+border);
            if(a!=b&&((a>>>24)!=0||(b>>>24)!=0))System.exit(1);
        }
    }
}
