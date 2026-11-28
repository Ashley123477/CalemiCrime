package com.tm.calemicrime.plots;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlotPreviewTerrainTest {
    private static final PlotPreview.Box BOX=new PlotPreview.Box(0,0,0,7,7,7);
    private static final boolean[] AIR={true,false,false}, TERRAIN={false,true,false}, BUILT={false,false,true};
    private static int at(int x,int y,int z){return (y*7+z)*7+x;}
    private static short[] ground(){
        short[] cells=new short[343];
        java.util.Arrays.fill(cells,0,5*49,(short)1);
        return cells;
    }
    private static short[] fill(short[] cells,List<PlotPreview.Box> plots){return PlotPreviewTerrain.solidify(BOX,plots,cells,AIR,TERRAIN,BUILT);}

    @Test void fillsUndergroundCavityAndCutEdgesWithoutChangingSnapshotOrSurfaceAir(){
        var cells=ground();cells[at(3,2,3)]=0;cells[at(0,1,0)]=0;
        var result=fill(cells,List.of());
        assertEquals(1,result[at(3,2,3)]);assertEquals(1,result[at(0,1,0)]);
        assertEquals(0,result[at(3,6,3)]);assertEquals(0,cells[at(3,2,3)]);
    }
    @Test void preservesWholeConnectedBasementNextToArchitecture(){
        var cells=ground();
        for(int x=1;x<=4;x++)for(int y=1;y<=3;y++)for(int z=2;z<=4;z++)cells[at(x,y,z)]=2;
        cells[at(2,2,3)]=0;cells[at(3,2,3)]=0;
        assertSame(cells,fill(cells,List.of()));
    }
    @Test void aFixtureOnOneSideDoesNotKeepAnEntireNaturalCaveOpen(){
        var cells=ground();cells[at(3,2,3)]=0;cells[at(4,2,3)]=2;
        assertEquals(1,fill(cells,List.of())[at(3,2,3)]);
    }
    @Test void preservesRentalSpaceEvenWhenItsWallsAreNaturalStone(){
        var cells=ground();cells[at(3,2,3)]=0;
        assertSame(cells,fill(cells,List.of(new PlotPreview.Box(3,2,3,4,3,4))));
    }
    @Test void keepsAllOriginalBlocksAndUsesLocalGroundMaterial(){
        var cells=ground();cells[at(3,2,3)]=0;cells[at(5,2,5)]=2;
        var result=fill(cells,List.of());
        for(int i=0;i<cells.length;i++)if(cells[i]!=0)assertEquals(cells[i],result[i]);
        assertEquals(1,result[at(3,2,3)]);
    }
    @Test void clearSkyWithoutNaturalGroundIsUnchanged(){
        var cells=new short[343];cells[at(3,4,3)]=2;
        assertSame(cells,fill(cells,List.of()));
    }
}
