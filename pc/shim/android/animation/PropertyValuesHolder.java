package android.animation;

import android.util.Property;

public class PropertyValuesHolder {
    final Property<?,Float> property;final float[] values;float from;
    private PropertyValuesHolder(Property<?,Float> p,float[] v){property=p;values=v;}
    public static PropertyValuesHolder ofFloat(Property<?,Float> p,float... v){return new PropertyValuesHolder(p,v);}
}
