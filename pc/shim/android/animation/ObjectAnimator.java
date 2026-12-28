package android.animation;

import android.util.Property;

@SuppressWarnings({"unchecked","rawtypes"})
public final class ObjectAnimator extends ValueAnimator {
    private Object target;private PropertyValuesHolder[] all;
    public static ObjectAnimator ofPropertyValuesHolder(Object target,PropertyValuesHolder... p){ObjectAnimator a=new ObjectAnimator();a.target=target;a.all=p;return a;}
    @Override public ObjectAnimator setDuration(long ms){super.setDuration(ms);return this;}
    @Override protected void prepare(){for(PropertyValuesHolder p:all)p.from=p.values.length>1?p.values[0]:(Float)((Property)p.property).get(target);}
    @Override protected void update(float t){for(PropertyValuesHolder p:all)((Property)p.property).set(target,p.from+(p.values[p.values.length-1]-p.from)*t);}
}
