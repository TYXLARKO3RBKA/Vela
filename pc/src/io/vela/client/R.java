package io.vela.client;

import android.content.res.Resources;

final class R {
    static final class drawable {static final int sail=1,disconnect=2;}
    static final class mipmap {static final int launcher=11,alpine=12,orbit=13,dawn=14,mono=15;}
    static{String[] n={"sail","disconnect"},m={"launcher","alpine","orbit","dawn","mono"};for(int i=0;i<2;i++)Resources.NAMES.put(1+i,n[i]);for(int i=0;i<5;i++)Resources.NAMES.put(11+i,m[i]);}
    static void load(){}
}
