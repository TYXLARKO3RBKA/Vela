package io.vela.client;
public final class SpeedTest {
    public static void main(String[] args)throws Exception{
        Benchmark bench=new Benchmark(26341,"local-test-password");
        try{
            new Benchmark(26341,"wrong-test-password").measure();
            throw new AssertionError("Invalid SOCKS credentials accepted");
        }catch(java.io.IOException expected){}
        String result=bench.measure();
        if(!result.contains("Mbps"))throw new AssertionError();
        System.out.println("PASS authenticated SOCKS, TLS, download and upload");
    }
}
