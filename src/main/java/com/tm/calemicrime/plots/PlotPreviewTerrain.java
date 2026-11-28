package com.tm.calemicrime.plots;

import java.util.BitSet;
import java.util.List;

/** Render-only infill of natural underground voids. The received world snapshot stays intact. */
public final class PlotPreviewTerrain {
    private PlotPreviewTerrain() {}

    public static short[] solidify(PlotPreview.Box box, List<PlotPreview.Box> rentals, short[] source,
                                   boolean[] air, boolean[] terrain, boolean[] architecture) {
        int sx=box.sizeX(), sz=box.sizeZ(), plane=sx*sz;
        var candidates=new BitSet(source.length);
        // Only air underneath natural ground can be infilled. Above-ground rooms stay untouched.
        for(int z=0;z<sz;z++)for(int x=0;x<sx;x++) {
            boolean underground=false;
            for(int y=box.sizeY()-1;y>=0;y--) {
                int i=y*plane+z*sx+x, state=source[i];
                if(terrain[state])underground=true;
                else if(underground && air[state])candidates.set(i);
            }
        }
        if(candidates.isEmpty())return source;
        var protectedRooms=new BitSet(source.length);
        for(var rental:rentals)
            for(int y=Math.max(box.y(),rental.y());y<Math.min(box.endY(),rental.endY());y++)
                for(int z=Math.max(box.z(),rental.z());z<Math.min(box.endZ(),rental.endZ());z++) {
                    int first=((y-box.y())*sz+z-box.z())*sx+Math.max(box.x(),rental.x())-box.x();
                    int end=first+Math.min(box.endX(),rental.endX())-Math.max(box.x(),rental.x());
                    if(end>first)protectedRooms.set(first,end);
                }
        int[] queue=new int[candidates.cardinality()];
        var fill=new BitSet(source.length);
        for(int seed=candidates.nextSetBit(0);seed>=0;seed=candidates.nextSetBit(seed+1)) {
            int head=0,tail=1,builtFaces=0,naturalFaces=0;queue[0]=seed;candidates.clear(seed);boolean room=false;
            while(head<tail) {
                int i=queue[head++], x=i%sx, z=i/sx%sz, y=i/plane;
                room|=protectedRooms.get(i);
                for(int direction=0;direction<6;direction++) {
                    int next=switch(direction) {
                        case 0 -> x>0?i-1:-1; case 1 -> x<sx-1?i+1:-1;
                        case 2 -> z>0?i-sx:-1; case 3 -> z<sz-1?i+sx:-1;
                        case 4 -> y>0?i-plane:-1; default -> y<box.sizeY()-1?i+plane:-1;
                    };
                    if(next<0)continue;
                    if(architecture[source[next]])builtFaces++;
                    else if(terrain[source[next]])naturalFaces++;
                    if(candidates.get(next)) {candidates.clear(next);queue[tail++]=next;}
                }
            }
            // A pipe or a road above a cave is not a room. Retain cavities with predominantly
            // built boundaries (basement walls/floors), and always retain actual rental interiors.
            room|=builtFaces>naturalFaces;
            if(!room)for(int i=0;i<tail;i++)fill.set(queue[i]);
        }
        if(fill.isEmpty())return source;
        short[] result=source.clone();
        for(int z=0;z<sz;z++)for(int x=0;x<sx;x++) {
            short ground=0;
            for(int y=box.sizeY()-1;y>=0;y--) {
                int i=y*plane+z*sx+x;
                if(terrain[source[i]])ground=source[i];
                else if(fill.get(i))result[i]=ground;
            }
        }
        return result;
    }
}
