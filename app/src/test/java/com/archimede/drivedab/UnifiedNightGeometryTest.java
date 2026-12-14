package com.archimede.drivedab;

import org.junit.Test;
import static org.junit.Assert.*;

public class UnifiedNightGeometryTest {
    @Test public void fitsPortraitWithoutVerticalLetterboxOrCropping(){
        for(int[] size:new int[][]{{720,1280},{720,1600},{1080,2400},{600,1024},{800,1280}}){
            UnifiedNightGeometry g=new UnifiedNightGeometry(size[0],size[1]);
            assertEquals(0,g.y(0));
            assertEquals(size[1],g.y(640));
            assertTrue(g.x(0)>=0);assertTrue(g.x(360)<=size[0]);
            assertEquals(0,g.sourceY(0),.01);
            assertEquals(size[1],g.sourceY(UnifiedNightGeometry.HEIGHT),.05);
            assertTrue(g.extraHeight>=0);
            for(int i=0;i<g.starts.length;i++){
                assertTrue(g.ends[i]>g.starts[i]);
                if(i>0)assertTrue(g.starts[i]>g.ends[i-1]);
                assertTrue(g.sourceY(g.ends[i])>=g.sourceY(g.starts[i]));
            }
        }
    }
    @Test public void additionalSpaceNeverStretchesOrRepeatsSourceRows(){
        for(int[] size:new int[][]{{720,1280},{720,1600},{1080,2400},{600,1024},{800,1280}}){
            UnifiedNightGeometry g=new UnifiedNightGeometry(size[0],size[1]);
            assertEquals(0,g.extras[0],.001);
            assertTrue(g.extras[g.extras.length-1]<=g.extraHeight*.111f+.001f);
            for(float extra:g.extras)assertTrue(extra<=g.extraHeight*.341f+.001f);
            assertTrue(g.extras[1]<=g.extraHeight*.151f+.001f);
            assertTrue(g.extras[4]<=g.extraHeight*.061f+.001f);
            float sum=0;
            for(float extra:g.extras)sum+=extra;
            assertEquals(g.extraHeight,sum,.05);
            for(int y=1;y<=UnifiedNightGeometry.HEIGHT;y++){
                float inserted=0;
                for(int i=0;i<g.starts.length;i++)if(y==g.insertion(i))inserted+=g.extras[i];
                assertEquals(g.scale+inserted,g.sourceY(y)-g.sourceY(y-1),.01);
            }
        }
    }
    @Test public void topInsetOnlyShrinksWithKnownSafePhysicalBounds(){
        assertEquals(38,UnifiedNightGeometry.safeTop(54,38,0,true));
        assertEquals(44,UnifiedNightGeometry.safeTop(54,38,44,true));
        assertEquals(54,UnifiedNightGeometry.safeTop(54,0,0,false));
        assertEquals(54,UnifiedNightGeometry.safeTop(54,54,0,true));
    }
    @Test public void protectedComponentsKeepUniformScaleAndSymmetry(){
        for(int[] size:new int[][]{{720,1280},{720,1600},{1080,2400}}){
            UnifiedNightGeometry g=new UnifiedNightGeometry(size[0],size[1]);
            for(float[] section:new float[][]{{0,78},{82,254},{261,337},{345,428},{428,476},{477,489},{495,559},{574,639}})
                assertFalse(g.crossesExpansion(section[0],section[1]));
            assertEquals(g.x(222)-g.x(139),g.y(428)-g.y(345),2);
            assertEquals(g.x(130)-g.x(53),g.x(308)-g.x(231),1);
            assertEquals(g.x(53)+g.x(308),g.x(139)+g.x(222),2);
            int width=g.x(75)-g.x(9);
            for(int i=0;i<5;i++){
                int left=9+i*70;
                assertEquals(width,g.x(left+66)-g.x(left),1);
                if(i>0)assertTrue(g.x(left)>g.x(left-70+66));
            }
        }
    }
}
