package com.tm.calemicrime.plots;

import java.io.ByteArrayOutputStream;
import java.util.zip.*;

public final class PlotPreviewCompression {
    public static final int MAX_RAW=32*1024*1024, MAX_COMPRESSED=MAX_RAW+65536, PART_BYTES=192*1024;
    private PlotPreviewCompression() {}
    public static byte[] compress(byte[] data) {
        if(data.length>MAX_RAW)throw new IllegalArgumentException("Preview exceeds transfer budget");
        var deflater=new Deflater(Deflater.BEST_SPEED);deflater.setInput(data);deflater.finish();
        try {
            var out=new ByteArrayOutputStream();byte[] buffer=new byte[16384];
            while(!deflater.finished())out.write(buffer,0,deflater.deflate(buffer));
            return out.toByteArray();
        }finally{deflater.end();}
    }
    public static byte[] inflate(byte[] data,int length) {
        if(length<0 || length>MAX_RAW || data.length>MAX_COMPRESSED)throw new IllegalArgumentException("Oversized preview transfer");
        var inflater=new Inflater();inflater.setInput(data);byte[] result=new byte[length];int offset=0;
        try {
            while(offset<length && !inflater.finished()) {
                int n=inflater.inflate(result,offset,length-offset);
                if(n==0)throw new IllegalArgumentException("Incomplete preview transfer");offset+=n;
            }
            if(offset!=length || !inflater.finished() || inflater.getRemaining()!=0)throw new IllegalArgumentException("Invalid preview transfer length");
            return result;
        }catch(DataFormatException e){throw new IllegalArgumentException("Invalid compressed preview",e);}
        finally{inflater.end();}
    }
}
