package android.graphics;

import io.github.humbleui.skija.*;

public class Picture {
    private PictureRecorder recorder;
    io.github.humbleui.skija.Picture skia;
    public Canvas beginRecording(int w,int h){recorder=new PictureRecorder();return new Canvas(recorder.beginRecording(io.github.humbleui.types.Rect.makeWH(w,h)));}
    public void endRecording(){if(recorder!=null){skia=recorder.finishRecordingAsPicture();recorder=null;}}
}
