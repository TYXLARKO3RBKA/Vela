package io.vela.client;

import java.math.BigInteger;
import java.util.Arrays;

/**
 * Primitives of the WireGuard handshake that Android 9 does not provide. Only {@link Relay} uses them,
 * for the outer packet layer. The tunnel itself is encrypted by the WireGuard code inside Xray.
 */
final class Crypt {
    private Crypt(){}
    private static final int[] IV={0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19};
    private static final byte[][] SIGMA={
        {0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15},{14,10,4,8,9,15,13,6,1,12,0,2,11,7,5,3},
        {11,8,12,0,5,2,15,13,10,14,3,6,7,1,9,4},{7,9,3,1,13,12,11,14,2,6,5,10,4,0,15,8},
        {9,0,5,7,2,4,10,15,14,1,11,12,6,8,3,13},{2,12,6,10,0,11,8,3,4,13,7,5,15,14,1,9},
        {12,5,1,15,14,13,4,10,0,7,6,3,9,2,8,11},{13,11,7,14,12,1,3,9,5,0,15,4,8,6,2,10},
        {6,15,14,9,11,3,0,8,12,2,13,7,1,4,10,5},{10,2,8,4,7,6,1,5,15,11,9,14,3,12,13,0}};
    static int le32(byte[] b,int i){return b[i]&255|(b[i+1]&255)<<8|(b[i+2]&255)<<16|b[i+3]<<24;}
    static void le32(byte[] b,int i,int v){b[i]=(byte)v;b[i+1]=(byte)(v>>>8);b[i+2]=(byte)(v>>>16);b[i+3]=(byte)(v>>>24);}
    private static void mix(int[] v,int a,int b,int c,int d,int x,int y){
        v[a]+=v[b]+x;v[d]=Integer.rotateRight(v[d]^v[a],16);
        v[c]+=v[d];v[b]=Integer.rotateRight(v[b]^v[c],12);
        v[a]+=v[b]+y;v[d]=Integer.rotateRight(v[d]^v[a],8);
        v[c]+=v[d];v[b]=Integer.rotateRight(v[b]^v[c],7);
    }
    /** BLAKE2s (RFC 7693). An empty key gives the plain hash. */
    static byte[] blake2s(byte[] key,byte[] data,int off,int len,int size){
        int[] h=IV.clone();h[0]^=0x01010000^key.length<<8^size;
        byte[] block=new byte[64];
        int total=len+(key.length>0?64:0),done=0;
        boolean keyed=key.length>0;
        do{
            Arrays.fill(block,(byte)0);
            int used;
            if(keyed){System.arraycopy(key,0,block,0,key.length);keyed=false;used=64;}
            else{used=Math.min(64,total-done);System.arraycopy(data,off+done-(key.length>0?64:0),block,0,used);}
            done+=used;
            int[] v=new int[16],m=new int[16];
            for(int i=0;i<16;i++)m[i]=le32(block,i*4);
            System.arraycopy(h,0,v,0,8);System.arraycopy(IV,0,v,8,8);
            v[12]^=done;if(done==total)v[14]=~v[14];
            for(byte[] s:SIGMA){
                mix(v,0,4,8,12,m[s[0]],m[s[1]]);mix(v,1,5,9,13,m[s[2]],m[s[3]]);
                mix(v,2,6,10,14,m[s[4]],m[s[5]]);mix(v,3,7,11,15,m[s[6]],m[s[7]]);
                mix(v,0,5,10,15,m[s[8]],m[s[9]]);mix(v,1,6,11,12,m[s[10]],m[s[11]]);
                mix(v,2,7,8,13,m[s[12]],m[s[13]]);mix(v,3,4,9,14,m[s[14]],m[s[15]]);
            }
            for(int i=0;i<8;i++)h[i]^=v[i]^v[i+8];
        }while(done<total);
        byte[] out=new byte[32];
        for(int i=0;i<8;i++)le32(out,i*4,h[i]);
        return Arrays.copyOf(out,size);
    }
    private static void quarter(int[] x,int a,int b,int c,int d){
        x[a]+=x[b];x[d]=Integer.rotateLeft(x[d]^x[a],16);x[c]+=x[d];x[b]=Integer.rotateLeft(x[b]^x[c],12);
        x[a]+=x[b];x[d]=Integer.rotateLeft(x[d]^x[a],8);x[c]+=x[d];x[b]=Integer.rotateLeft(x[b]^x[c],7);
    }
    private static int[] rounds(int[] state){
        int[] x=state.clone();
        for(int i=0;i<10;i++){
            quarter(x,0,4,8,12);quarter(x,1,5,9,13);quarter(x,2,6,10,14);quarter(x,3,7,11,15);
            quarter(x,0,5,10,15);quarter(x,1,6,11,12);quarter(x,2,7,8,13);quarter(x,3,4,9,14);
        }
        return x;
    }
    private static int[] state(byte[] key,int counter,byte[] nonce,int off){
        int[] s=new int[16];
        s[0]=0x61707865;s[1]=0x3320646e;s[2]=0x79622d32;s[3]=0x6b206574;
        for(int i=0;i<8;i++)s[4+i]=le32(key,i*4);
        s[12]=counter;for(int i=0;i<3;i++)s[13+i]=le32(nonce,off+i*4);
        return s;
    }
    /** ChaCha20 (RFC 8439) with a 12-byte nonce, applied in place. */
    static void chacha(byte[] key,int counter,byte[] nonce,int from,byte[] data,int off,int len){
        for(int done=0;done<len;counter++){
            int[] s=state(key,counter,nonce,from),x=rounds(s);
            for(int i=0;i<16&&done<len;i++){
                int word=x[i]+s[i];
                for(int k=0;k<4&&done<len;k++,done++)data[off+done]^=(byte)(word>>>k*8);
            }
        }
    }
    private static BigInteger number(byte[] little,int off,int len,boolean pad){
        byte[] big=new byte[len+2];
        if(pad)big[1]=1;
        for(int i=0;i<len;i++)big[len+1-i]=little[off+i];
        return new BigInteger(big);
    }
    private static final BigInteger P1305=BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5));
    private static byte[] poly(byte[] key,byte[] data){
        byte[] r=Arrays.copyOf(key,16);
        r[3]&=15;r[7]&=15;r[11]&=15;r[15]&=15;r[4]&=(byte)252;r[8]&=(byte)252;r[12]&=(byte)252;
        BigInteger mul=number(r,0,16,false),sum=BigInteger.ZERO;
        for(int i=0;i<data.length;i+=16)
            sum=sum.add(number(data,i,Math.min(16,data.length-i),true)).multiply(mul).mod(P1305);
        byte[] raw=sum.add(number(key,16,16,false)).toByteArray(),tag=new byte[16];
        for(int i=0;i<16&&i<raw.length;i++)tag[i]=raw[raw.length-1-i];
        return tag;
    }
    /** XChaCha20-Poly1305 open for the 16-byte cookie. Null when the tag is wrong. */
    static byte[] openCookie(byte[] key,byte[] nonce,byte[] sealed,byte[] mac){
        int[] s=state(key,le32(nonce,0),nonce,4),x=rounds(s);
        byte[] sub=new byte[32],n=new byte[12],one=new byte[32];
        for(int i=0;i<4;i++){le32(sub,i*4,x[i]);le32(sub,16+i*4,x[12+i]);}
        System.arraycopy(nonce,16,n,4,8);
        chacha(sub,0,n,0,one,0,32);
        // mac and cookie are both one full block, so there is no padding between the parts.
        byte[] text=new byte[48];
        System.arraycopy(mac,0,text,0,16);System.arraycopy(sealed,0,text,16,16);text[32]=16;text[40]=16;
        if(!java.security.MessageDigest.isEqual(poly(one,text),Arrays.copyOfRange(sealed,16,32)))return null;
        byte[] cookie=Arrays.copyOf(sealed,16);
        chacha(sub,1,n,0,cookie,0,16);
        return cookie;
    }
    private static final BigInteger P=BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19)),A24=BigInteger.valueOf(121665);
    /** X25519 (RFC 7748) with the base point: the public key of this device. */
    static byte[] publicKey(byte[] secret){
        byte[] k=secret.clone();
        k[0]&=(byte)248;k[31]&=127;k[31]|=64;
        BigInteger x1=BigInteger.valueOf(9),x2=BigInteger.ONE,z2=BigInteger.ZERO,x3=x1,z3=BigInteger.ONE;
        for(int t=254;t>=0;t--){
            boolean bit=(k[t>>>3]>>>(t&7)&1)==1;
            if(bit){BigInteger h=x2;x2=x3;x3=h;h=z2;z2=z3;z3=h;}
            BigInteger a=x2.add(z2).mod(P),b=x2.subtract(z2).mod(P),aa=a.multiply(a).mod(P),bb=b.multiply(b).mod(P),e=aa.subtract(bb).mod(P);
            BigInteger da=x3.subtract(z3).multiply(a).mod(P),cb=x3.add(z3).multiply(b).mod(P);
            BigInteger sum=da.add(cb),diff=da.subtract(cb);
            x3=sum.multiply(sum).mod(P);z3=diff.multiply(diff).mod(P).multiply(x1).mod(P);
            x2=aa.multiply(bb).mod(P);z2=e.multiply(aa.add(A24.multiply(e))).mod(P);
            if(bit){BigInteger h=x2;x2=x3;x3=h;h=z2;z2=z3;z3=h;}
        }
        Arrays.fill(k,(byte)0);
        byte[] big=x2.multiply(z2.modInverse(P)).mod(P).toByteArray(),out=new byte[32];
        for(int i=0;i<32&&i<big.length;i++)out[i]=big[big.length-1-i];
        return out;
    }
}
