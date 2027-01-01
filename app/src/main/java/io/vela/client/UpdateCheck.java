package io.vela.client;

import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;

/** Stage the bytes parsed by Android and bind the later installation to those same bytes. */
final class UpdateCheck {
    static final int MAX=160*1024*1024;
    private UpdateCheck(){}
    static byte[] copy(InputStream input,OutputStream output,int limit)throws IOException{
        return copy(input,output,limit,false);
    }
    private static byte[] copy(InputStream input,OutputStream output,int limit,boolean exact)throws IOException{
        if(input==null||limit<=0||limit>MAX)throw new IOException();
        MessageDigest sha=sha256();
        byte[] chunk=new byte[65536];
        int total=0;
        try{
            for(;;){
                int n=input.read(chunk);
                if(n==-1)break;
                if(n<=0||n>chunk.length||n>limit-total)throw new IOException();
                total+=n;sha.update(chunk,0,n);output.write(chunk,0,n);
            }
            if(total==0||(exact&&total!=limit))throw new IOException();
            return sha.digest();
        }finally{Arrays.fill(chunk,(byte)0);}
    }
    static void copyVerified(InputStream in,OutputStream out,int length,byte[] expected)throws IOException{
        if(expected==null||expected.length!=32||!MessageDigest.isEqual(copy(in,out,length,true),expected))
            throw new IOException();
    }
    static MessageDigest sha256(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static String hex(byte[] data){
        String digits="0123456789abcdef";
        StringBuilder out=new StringBuilder(data.length*2);
        for(byte b:data)out.append(digits.charAt((b&255)>>>4)).append(digits.charAt(b&15));
        return out.toString();
    }
}
