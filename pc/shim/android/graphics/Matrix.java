package android.graphics;

import io.github.humbleui.skija.Matrix33;

/** Only what the application uses. Rows go first, as in Skia. */
public class Matrix {
    float[] m={1,0,0,0,1,0,0,0,1};
    private static float[] times(float[] a,float[] b){
        float[] r=new float[9];
        for(int i=0;i<3;i++)for(int j=0;j<3;j++)r[i*3+j]=a[i*3]*b[j]+a[i*3+1]*b[3+j]+a[i*3+2]*b[6+j];
        return r;
    }
    private boolean post(float... by){m=times(by,m);return true;}
    public void setScale(float x,float y){m=new float[]{x,0,0,0,y,0,0,0,1};}
    public void setScale(float x,float y,float px,float py){m=new float[]{x,0,px-x*px,0,y,py-y*py,0,0,1};}
    public void setRotate(float angle,float px,float py){
        double z=Math.toRadians(angle);float s=(float)Math.sin(z),c=(float)Math.cos(z);
        m=new float[]{c,-s,px-c*px+s*py,s,c,py-s*px-c*py,0,0,1};
    }
    public boolean postTranslate(float x,float y){return post(1,0,x,0,1,y,0,0,1);}
    public boolean postScale(float x,float y){return post(x,0,0,0,y,0,0,0,1);}
    public boolean postScale(float x,float y,float px,float py){return post(x,0,px-x*px,0,y,py-y*py,0,0,1);}
    public Matrix33 skia(){return new Matrix33(m);}
}
