package android.media;

import java.io.*;

public class MediaMetadataRetriever {
    public static final int METADATA_KEY_DURATION=9,METADATA_KEY_HAS_VIDEO=17,METADATA_KEY_VIDEO_WIDTH=18,METADATA_KEY_VIDEO_HEIGHT=19,METADATA_KEY_VIDEO_ROTATION=24,METADATA_KEY_HAS_AUDIO=16,METADATA_KEY_MIMETYPE=12,OPTION_CLOSEST_SYNC=2;
    private Film film;
    public void setDataSource(FileDescriptor fd){try{film=new Film(Film.bytes(fd));}catch(IOException e){throw new IllegalArgumentException(e);}}
    public String extractMetadata(int key){
        switch(key){
            case METADATA_KEY_DURATION:return String.valueOf(Math.round(film.length*1000));case METADATA_KEY_HAS_VIDEO:return "yes";case METADATA_KEY_VIDEO_WIDTH:return String.valueOf(film.width);case METADATA_KEY_VIDEO_HEIGHT:return String.valueOf(film.height);
            case METADATA_KEY_MIMETYPE:return "video/mp4";case METADATA_KEY_VIDEO_ROTATION:return "0";default:return null;
        }
    }
    public android.graphics.Bitmap getScaledFrameAtTime(long us,int option,int w,int h){try{film.seek(us/1e6);Film.Shot s=film.next(Math.max(w,h));return s==null?null:s.picture;}catch(IOException e){return null;}}
    public android.graphics.Bitmap getFrameAtTime(long us){return getScaledFrameAtTime(us,2,1280,1280);}
    public void release(){film=null;}
}
