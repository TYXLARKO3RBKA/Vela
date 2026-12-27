package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.graphics.Bitmap;
import java.io.ByteArrayOutputStream;
import java.lang.management.ManagementFactory;
import java.util.*;
import static org.junit.Assert.*;

/** Compare the same PNG across builds. Counts JVM thread allocations, not native
 * bitmap storage, peak live memory, device PSS or energy consumption. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QrBenchmark {
    @Test public void gallery()throws Exception{
        String raw="https://feed.example.org/demo-token";
        int side=275;
        var bits=new com.google.zxing.qrcode.QRCodeWriter().encode(raw,com.google.zxing.BarcodeFormat.QR_CODE,side,side);
        int[] pixels=new int[side*side];
        for(int i=0;i<pixels.length;i++)pixels[i]=bits.get(i%side,i/side)?0xff000000:0xffffffff;
        Bitmap tiny=Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888);
        Bitmap large=Bitmap.createScaledBitmap(tiny,2200,2200,false);tiny.recycle();
        ByteArrayOutputStream png=new ByteArrayOutputStream();
        assertTrue(large.compress(Bitmap.CompressFormat.PNG,100,png));large.recycle();
        byte[] image=png.toByteArray();
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        Assume.assumeTrue(bean.isThreadAllocatedMemorySupported());
        if(!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
        long tid=Thread.currentThread().getId();
        long[] bytes=new long[5],time=new long[5];
        for(int i=-2;i<bytes.length;i++){
            long start=bean.getThreadCpuTime(tid),heap=bean.getThreadAllocatedBytes(tid);
            String decoded=Panels.scan(image);
            long allocated=bean.getThreadAllocatedBytes(tid)-heap,elapsed=bean.getThreadCpuTime(tid)-start;
            assertEquals(raw,decoded);assertTrue(allocated>0);
            if(i>=0){bytes[i]=allocated;time[i]=elapsed;}
        }
        Arrays.sort(bytes);Arrays.sort(time);
        System.out.printf(Locale.ROOT,"QR 2200x2200 pngBytes=%d medianAllocatedBytes=%d medianAllocatedMiB=%.2f medianCpuMs=%.1f%n",
                image.length,bytes[2],bytes[2]/1048576d,time[2]/1e6);
    }
}
