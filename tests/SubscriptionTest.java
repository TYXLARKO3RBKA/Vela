package io.vela.client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class SubscriptionTest {
    static final String LINK="https://feed.example.org/private";
    static final String ID="1234aabbccdd5678";
    static final String ITEM="vless://ecabc912-0d1d-457e-b15f-6cec016a6944@example.org:443?security=tls#Sample";
    static class Feed extends HttpURLConnection {
        final Map<String,String> headers=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        boolean closed,read;
        String body=ITEM;
        final int code;
        Feed(int code,String... keys)throws Exception{super(new URL(LINK));this.code=code;for(String k:keys)headers.put(k,"true");}
        public void connect(){}
        public void disconnect(){closed=true;}
        public boolean usingProxy(){return false;}
        public String getHeaderField(String k){return headers.get(k);}
        public int getResponseCode(){return code;}
        public InputStream getInputStream(){
            read=true;
            return new ByteArrayInputStream(Base64.getEncoder().encode(body.getBytes(StandardCharsets.UTF_8)));
        }
    }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void failure(Feed f,String id,String message)throws Exception{
        try{Profile.download(LINK,f,id);throw new AssertionError("subscription error ignored");}
        catch(Profile.Problem ex){ok(ex.getMessage().contains(message)&&!ex.getMessage().contains(LINK));}
        ok(f.closed&&!f.read);
    }
    static void providers()throws Exception{
        String raw=LINK+"?token=example+plus%2B%2F&profile=abc";
        String encoded=URLEncoder.encode(raw,"UTF-8");
        for(String prefix:new String[]{"happ://add/","hiddify://import/","v2raytun://import/"}){
            ok(Profile.importTarget(prefix+raw+"#label").equals(raw));
            ok(Profile.importTarget(prefix+encoded).equals(raw));
        }
        for(String prefix:new String[]{"v2rayNG://install-config?","clash://install-config?","sing-box://import-remote-profile?"})
            ok(Profile.importTarget(prefix+"name=Demo&url="+encoded).equals(raw));
        ok(Profile.importTarget("HTTPS://feed.example.org/private").equals(LINK));
        ok(Profile.importTarget(ITEM).equals(ITEM));
        for(String invalid:new String[]{"happ://crypt5/sample","http://feed.example.org/x","happ://add/http://feed.example.org",
                "hiddify://import/https://a@b.example.org/p","clash://install-config?url="+encoded+"&url="+encoded,
                "v2raytun://import/https%3A%2F%2Fexample.org%2F%0A", "sing-box://import-remote-profile?url=file:///invalid"}){
            try{Profile.importTarget(invalid);throw new AssertionError();}
            catch(Profile.Problem expected){ok(!expected.getMessage().contains("example.org"));}
        }
        String title="base64:"+Base64.getEncoder().encodeToString("Горы".getBytes(StandardCharsets.UTF_8));
        String metadata="#profile-title: "+title+"\r\n#subscription-userinfo: UPLOAD=1,download=2,total=9,expire=1800000000000\r\n";
        String bundle=Base64.getUrlEncoder().withoutPadding().encodeToString(ITEM.getBytes(StandardCharsets.UTF_8));
        for(String text:new String[]{metadata+bundle,metadata+ITEM,Base64.getEncoder().encodeToString((metadata+ITEM).getBytes(StandardCharsets.UTF_8))}){
            Profile.Batch b=Profile.review(text);ok(b.items.size()==1&&"Горы".equals(b.feedTitle));
            ok(b.usage.equals("upload=1; download=2; total=9; expire=1800000000"));
        }
        ok(Profile.providerTitle("base64:!@#").isEmpty());
        ok(Profile.providerTitle(LINK).isEmpty());ok(Profile.providerTitle("name\u202eabc").isEmpty());
        ok(Profile.quota("token=x;total=10").equals("total=10"));
        ok(Profile.quota("total=10;total=11").isEmpty());
        Feed fromHeaders=new Feed(200);
        fromHeaders.body=metadata+ITEM;
        fromHeaders.headers.put("profile-title","Desk");
        fromHeaders.headers.put("Subscription-Userinfo","total=444; upload=12; download=34");
        fromHeaders.headers.put("profile-update-interval","1");
        fromHeaders.headers.put("routing","ignored");
        Profile.Batch parsed=Profile.download(LINK,fromHeaders,null,true);
        ok(parsed.feedTitle.equals("Desk")&&parsed.usage.startsWith("total=444;")&&parsed.items.size()==1);
        for(int size:new int[]{0,Profile.LIMIT+1}){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(java.util.zip.GZIPOutputStream gzip=new java.util.zip.GZIPOutputStream(data)){
                gzip.write(size==0?ITEM.getBytes(StandardCharsets.UTF_8):new byte[size]);
            }
            Feed zip=new Feed(200){
                @Override public InputStream getInputStream(){return new ByteArrayInputStream(data.toByteArray());}
            };
            zip.headers.put("Content-Encoding","GZIP");
            try{ok(Profile.download(LINK,zip,null,true).items.size()==1);ok(size==0);}
            catch(Profile.Problem ex){ok(size!=0&&ex.getMessage().contains("большой"));}
            ok(zip.closed);
        }
        System.out.println("PASS provider wrappers, title, quota, metadata, bounded gzip and invalid input");
    }
    public static void main(String[] args)throws Exception{
        providers();
        Feed open=new Feed(200);
        String clear=ITEM.replace("security=tls","security=none&encryption=none");
        open.body=clear+"\n"+ITEM;
        Profile.Batch candidate=Profile.download(LINK,open,null,true);
        ok(candidate.plainCount()==1&&candidate.items.size()==2&&open.closed);
        open.body=clear;
        Profile.Batch secure=candidate.protectedOnly();
        ok(secure.plainCount()==0&&secure.items.size()==1&&LINK.equals(secure.source));
        ok(Profile.review(clear).plainCount()==1);
        for(String invalid:new String[]{clear.replace("encryption=none","encryption=other"),clear.replace("none#","none&flow=xtls-rprx-vision#"),clear.replace("none#","none&insecure=1#"),"trojan://demo@example.org:443?security=none"}){
            try{Profile.review(invalid);throw new AssertionError("invalid opt-in");}catch(Profile.Problem expected){}
        }
        String code=Profile.deviceCode(new URL(LINK),ID);
        ok(code.matches("[0-9a-f]{64}")&&!code.contains(ID));
        ok(code.equals(Profile.deviceCode(new URL("https://FEED.example.org:443/other"),ID)));
        ok(!code.equals(Profile.deviceCode(new URL("https://another.example.org/private"),ID)));
        ok(!code.equals(Profile.deviceCode(new URL("https://feed.example.org:8443/private"),ID)));
        ok(!code.equals(Profile.deviceCode(new URL(LINK),"9876abcd12345432")));
        for(String invalid:new String[]{"http://feed.example.org","https://name:secret@feed.example.org","https://feed.example.org:65536","https://feed.example.org\\@another.example.org/","https:///path","https://host.x/\n"}) {
            try{Profile.subscription(invalid);throw new AssertionError("Invalid origin accepted");}catch(Profile.Problem expected){}
        }
        for(int status:new int[]{200,404}){
            Feed first=new Feed(status,"X-HWID-Active","X-HWID-NOT-SUPPORTED","X-HWID-LIMIT");
            try{Profile.download(LINK,first,null);throw new AssertionError("expected consent");}
            catch(Profile.DeviceRequired expected){}
            ok(first.closed&&!first.read&&first.getRequestProperty("X-HWID")==null);
        }
        for(String scheme:new String[]{"vless","trojan"}){
            String lan=scheme+"://demo@192.168.10.5:443?security=none#LAN";
            Feed unsafe=new Feed(200);unsafe.body=lan;
            try{Profile.download(LINK,unsafe,null);throw new AssertionError("plain LAN accepted");}
            catch(Profile.Problem expected){ok(unsafe.closed);}
            Feed mixed=new Feed(200);mixed.body=lan+"\n"+ITEM;
            Profile.Batch safe=Profile.download(LINK,mixed,null);
            ok(safe.items.size()==1&&safe.blocked==1&&safe.items.values().iterator().next().link.equals(ITEM));
            ok(safe.source.equals(LINK)&&mixed.closed);
        }
        Feed plain=new Feed(200);
        ok(Profile.download(LINK,plain,null).items.size()==1&&plain.getRequestProperty("X-HWID")==null);
        ok(!plain.getUseCaches()&&"no-store, no-cache".equals(plain.getRequestProperty("Cache-Control")));
        Feed second=new Feed(200,"x-hwid-active");
        Profile.Batch b=Profile.download(LINK,second,ID);
        ok(b.items.size()==1&&b.source.equals(LINK)&&second.closed&&second.read);
        ok(code.equals(second.getRequestProperty("X-HWID"))&&!second.getInstanceFollowRedirects());
        ok(!second.getRequestProperties().toString().contains(ID));
        failure(new Feed(200,"x-hwid-limit"),ID,"лимит");
        failure(new Feed(200,"x-hwid-not-supported","x-hwid-limit"),ID,"не принял");
        failure(new Feed(200,"x-hwid-max-devices-reached"),ID,"лимит");
        failure(new Feed(404),null,"404");
        failure(new Feed(403),null,"403");
        failure(new Feed(302),ID,"перенаправляет");
        failure(new Feed(200),"","идентификатор");
        System.out.println("OK — no ID by default, missing HWID, single-origin binding, successful TLS import, consent failure, limits, HTTP errors, redirects.");
    }
}
