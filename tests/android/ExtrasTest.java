package io.vela.client;

import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=App.class,manifest=Config.NONE)
public class ExtrasTest {
    static final String ID="ecabc912-0d1d-457e-b15f-6cec016a6944",FEED="https://feed.example.org/a";
    static String server(String host,String name){return "vless://"+ID+"@"+host+":443?security=tls#"+name+"\n";}
    static Vault.Data load(Vault.Data old,String source,String text)throws Exception{
        Vault.Data next=new Vault.Data(old);
        Profile.Batch b=Profile.batch(text);b.source=source;next.merge(b);next.settle();return next;
    }
    @Test public void subscriptionChanges()throws Exception{
        String base=server("a.example.org","A")+server("b.example.org","B")+server("c.example.org","C");
        Vault.Data old=load(new Vault.Data(),FEED,base);
        assertTrue(FeedDiff.of(new Vault.Data(),old,FEED).empty());
        assertTrue(FeedDiff.of(old,load(old,FEED,base),FEED).empty());
        FeedDiff more=FeedDiff.of(old,load(old,FEED,base+server("d.example.org","D")),FEED);
        assertEquals(Arrays.asList("D"),more.added);assertFalse(more.risky());
        FeedDiff d=FeedDiff.of(old,load(old,FEED,server("a.example.org","A")+server("new.example.net","B")+server("d.example.org","D")),FEED);
        assertTrue(d.risky());assertEquals(Arrays.asList("C"),d.removed);assertEquals(Arrays.asList("D"),d.added);
        assertEquals(1,d.changed.size());assertTrue(d.changed.get(0).address);
        assertEquals("b.example.org:443",d.changed.get(0).from);assertEquals("new.example.net:443",d.changed.get(0).to);
        String other=base.replaceFirst(ID,"11111111-0d1d-457e-b15f-6cec016a6944");
        d=FeedDiff.of(old,load(old,FEED,other),FEED);
        assertEquals(1,d.changed.size());assertFalse(d.changed.get(0).address);
        // Reordered or renamed servers are not a change. Other groups are not mentioned.
        assertTrue(FeedDiff.of(old,load(old,FEED,server("c.example.org","C")+server("a.example.org","A")+server("b.example.org","New name")),FEED).empty());
        Vault.Data two=load(old,"https://other.example.org/b",server("z.example.org","Z"));
        assertTrue(FeedDiff.of(old,two,FEED).empty());assertTrue(FeedDiff.of(old,two,"").empty());
    }
    @Test public void themeCode()throws Exception{
        Map<String,Object> p=new HashMap<>();
        p.put("palette",5);p.put("mode",2);p.put("motion",50);p.put("powerTempo",200);p.put("home.greeting",2);
        p.put("home.phrase","private");p.put("nickname","secret");p.put("launchEntry","server");p.put("excluded",new HashSet<>(Arrays.asList("app")));
        for(int i=0;i<6;i++)p.put("ink"+i,0xff102030+i);
        p.put("home.timeA",0xffabcdef);
        String code=ThemeCode.encode(p);
        assertTrue(ThemeCode.matches(" "+code.replace("vela","VELA")));assertTrue(code.length()<120);
        Map<String,Integer> back=ThemeCode.decode(code);
        assertEquals(5,(int)back.get("palette"));assertEquals(50,(int)back.get("motion"));assertEquals(200,(int)back.get("powerTempo"));
        assertEquals(0,(int)back.get("home.greeting"));assertEquals(0xff102033,(int)back.get("ink3"));assertEquals(0xffabcdef,(int)back.get("home.timeA"));
        assertTrue(back.containsKey("home.timeB"));assertNull(back.get("home.timeB"));
        for(String key:back.keySet())assertTrue(key,key.matches("palette|mode|motion|powerMotion|powerTempo|ink[0-5]|home\\.(greeting|dateStyle|clock|badge|shade|hello|name|date|dateBg|timeA|timeB|onBg|onText|offBg|offText)"));
        p.put("palette",8);assertFalse(ThemeCode.decode(ThemeCode.encode(p)).containsKey("ink0"));
        p.put("palette",99);p.put("motion","text");
        back=ThemeCode.decode(ThemeCode.encode(p));assertEquals(4,(int)back.get("palette"));assertEquals(10,(int)back.get("motion"));
        for(int i=ThemeCode.PREFIX.length();i<code.length()-1;i++){
            String broken=code.substring(0,i)+(code.charAt(i)=='A'?'B':'A')+code.substring(i+1);
            try{ThemeCode.decode(broken);fail(broken);}catch(Profile.Problem expected){}
        }
        for(String bad:new String[]{"","vela-theme:","vela-theme:%%%",code+"AAAA",code.substring(0,30),"https://example.org"})
            try{ThemeCode.decode(bad);fail(bad);}catch(Profile.Problem expected){}
    }
    @Test public void localApps()throws Exception{
        LocalApps.Country ru=LocalApps.choose("ru");
        for(String id:new String[]{"ru.rostel","ru.gosuslugi.goskey","ru.mos.app","ru.sberbankmobile","ru.nspk.mirpay","com.idamob.tinkoff.android","ru.ozon.fintech.finance"})
            assertTrue(id,ru.suggested(id));
        for(String id:new String[]{"ru.ozon.app.android","ru.mts.mymts","ru.mosenergo","ru.rostel.fake"}){assertTrue(id,ru.group(id)>1);assertFalse(ru.suggested(id));}
        for(String id:new String[]{null,"","ru","com.android.chrome","com.yandex.browser","ru.some.browser","org.telegram.messenger","kz.kaspi.mobile"})
            assertEquals(id,-1,ru.group(id));
        String[] known={"kz.mobile.mgov","kz.kaspi.mobile","com.mobicon.mbank2.belarusbank","uz.egov.oneId","uz.uzinfocom.mygov","tr.gov.turkiye.edevlet.kapisi","tr.gov.saglik.app",
            "com.garanti.cepsubesi","com.samanpr.blu","ir.tejaratbank.tata.mobile.android.tejarat","in.org.npci.upiapp","ae.uaepass.mainapp","cn.gov.pbc.dcep","com.eg.android.AlipayGphone"};
        String[] from={"kz","kz","by","uz","uz","tr","tr","tr","ir","ir","in","ae","cn","cn"};
        for(int i=0;i<known.length;i++)assertTrue(known[i],LocalApps.choose(from[i]).suggested(known[i]));
        assertEquals("kz",LocalApps.choose(null,"KZ","ru").code);assertEquals("tr",LocalApps.choose("tr","ru","ru").code);
        assertEquals("ir",LocalApps.choose("","us","IR").code);assertNull(LocalApps.choose(null,"us",""));
        Set<String> old=new HashSet<>(Arrays.asList("my.app","ru.ozon.app.android"));
        List<String> found=Arrays.asList("ru.rostel","ru.ozon.app.android","ru.sberbankmobile");
        Set<String> ticked=ru.initial(found,old,new HashSet<>());
        assertEquals(new HashSet<>(found),ticked);
        ticked.remove("ru.sberbankmobile");
        Set<String> next=LocalApps.merge(old,found,ticked);
        assertEquals(new HashSet<>(Arrays.asList("my.app","ru.rostel","ru.ozon.app.android")),next);
        assertEquals(2,ru.count(next));
        // A reviewed app is not ticked again after the user has declined it.
        assertFalse(ru.initial(found,next,new HashSet<>(found)).contains("ru.sberbankmobile"));
        String own="block udp:443\n# note\ndirect example.org";
        for(LocalApps.Country c:LocalApps.COUNTRIES){
            String with=Routes.append(own,c.sites);
            assertFalse(Routes.has(own,c.sites));assertTrue(Routes.has(with,c.sites));
            assertEquals(with,Routes.append(with,c.sites));assertEquals(own,Routes.remove(with,c.sites));
            assertEquals("",Routes.remove(Routes.append("",c.sites),c.sites));
        }
    }
    static final String KEY="AbCdEfGhIjKlMnOpQrStUvWxYz0123456789-_AbCdE";
    static Profile profile(String link)throws Exception{return Profile.batch(link).items.values().iterator().next();}
    @Test public void chain()throws Exception{
        String in="vless://"+ID+"@in.example.org:443?security=reality&pbk="+KEY+"&sid=01&sni=example.org&flow=xtls-rprx-vision#In",
            out="vless://"+ID+"@out.example.net:443?security=tls&type=ws&path=%2Fa#Out",udp="hy2://pass@quic.example.org:443?sni=example.org#Quic",
            h3="vless://"+ID+"@h3.example.org:443?security=tls&type=xhttp&alpn=h3#H3";
        Vault.Data d=load(load(new Vault.Data(),FEED,in),"https://other.example.org/b",out+"\n"+udp+"\n"+h3);
        Map<String,Vault.Entry> e=new HashMap<>();for(Vault.Entry x:d.entries.values())e.put(x.p.label,x);
        Profile a=e.get("In").p,b=e.get("Out").p;
        assertTrue(Chain.fits(a)&&Chain.fits(b));assertFalse(Chain.fits(e.get("Quic").p));assertFalse(Chain.fits(e.get("H3").p));
        assertNull(Chain.problem(d,b));
        d.hop=e.get("In").id;
        assertNull(Chain.problem(d,b));assertNotNull(Chain.problem(d,a));assertNotNull(Chain.problem(d,e.get("Quic").p));
        org.json.JSONObject root=new org.json.JSONObject(Chain.build(b.config,a));
        org.json.JSONArray outs=root.getJSONArray("outbounds");
        assertEquals(2,outs.length());assertEquals("proxy",outs.getJSONObject(0).getString("tag"));assertEquals("entry",outs.getJSONObject(1).getString("tag"));
        assertEquals("entry",outs.getJSONObject(0).getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"));
        assertFalse(outs.getJSONObject(1).getJSONObject("streamSettings").has("sockopt"));
        assertEquals("out.example.net",outs.getJSONObject(0).getJSONObject("settings").getString("address"));
        assertEquals("in.example.org",outs.getJSONObject(1).getJSONObject("settings").getString("address"));
        assertFalse(b.config.contains("dialerProxy"));assertTrue(a.config.contains("\"proxy\""));
        // Routes and DNS keep the exit first, so nothing defaults to the entry or to a direct connection.
        String full=new Routes("direct example.org").apply(root.toString(),false,Options.DOH,true,true);
        outs=new org.json.JSONObject(full).getJSONArray("outbounds");
        assertEquals("proxy",outs.getJSONObject(0).getString("tag"));
        for(int i=0;i<outs.length();i++)assertNotEquals("freedom",outs.getJSONObject(i).getString("protocol"));
        try{Chain.build(b.config,e.get("Quic").p);fail();}catch(Profile.Problem expected){}
        // The chain survives saving. A missing entry is an error, never "no chain".
        Vault.Data back=Vault.decode(Vault.encode(d));
        assertEquals(d.hop,back.hop);assertNull(Chain.problem(back,b));
        back.entries.remove(back.hop);back.settle();
        assertFalse(back.hop.isEmpty());assertNotNull(Chain.problem(back,b));
        Vault.Data copy=Transfer.portable(d,false);
        assertEquals("In",copy.entries.get(copy.hop).p.label);
    }
    @Test public void encryptionLevels()throws Exception{
        assertEquals(Shield.GOOD,Shield.level(profile("vless://"+ID+"@a.example.org:443?security=reality&pbk="+KEY+"&sid=01&sni=example.org#A")));
        assertEquals(Shield.GOOD,Shield.level(profile("vless://"+ID+"@a.example.org:443?security=tls&flow=xtls-rprx-vision#A")));
        assertEquals(Shield.GOOD,Shield.level(profile("hy2://pass@a.example.org:443?sni=example.org#A")));
        assertEquals(Shield.TLS,Shield.level(profile("trojan://pass@a.example.org:443?security=tls#A")));
        assertEquals(Shield.TLS,Shield.level(profile("anytls://pass@a.example.org:443#A")));
        assertEquals(Shield.WEAK,Shield.level(profile("ss://"+Base64.getUrlEncoder().withoutPadding().encodeToString("aes-256-gcm:pass".getBytes())+"@a.example.org:8388#A")));
        assertEquals(Shield.NONE,Shield.level(null));
        Bridge bridge=new Bridge();Profile any=profile("anytls://pass@a.example.org:443#A");
        assertEquals("1.3",bridge.tuic(any,"192.0.2.1",true).getJSONArray("outbounds").getJSONObject(0).getJSONObject("tls").getString("min_version"));
    }
    @Test public void crashReportHasNoSecrets(){
        Throwable secret=new IllegalStateException("vless://"+ID+"@secret.example.org:443",new java.io.IOException("secret.example.org"));
        String text=Crash.report("4.7.0","HUAWEI",new RuntimeException("password",secret));
        assertTrue(text.contains("IllegalStateException")&&text.contains("IOException")&&text.contains("ExtrasTest"));
        for(String no:new String[]{"secret","vless",ID,"password"})assertFalse(no,text.contains(no));
        assertTrue(Crash.report("4.7.0","HUAWEI",new NoSuchMethodError("setImportantForContentCapture")).contains("setImportantForContentCapture"));
    }
    @Test public void customColorsStayReadable(){
        java.util.Random r=new java.util.Random(451);
        int[] edge={0xff000000,0xffffffff,0xff777777,0xff767676,0xffff0000,0xff0000ff,0xffffff00};
        for(int i=0;i<20000;i++){
            int bg=i%5==0?edge[i%edge.length]:r.nextInt()|0xff000000,card=i%7==0?edge[(i/7)%edge.length]:r.nextInt()|0xff000000,accent=r.nextInt()|0xff000000;
            int[] c=Tint.theme(bg,card,accent);
            assertEquals(6,c.length);assertEquals(bg,c[0]);
            for(int on=0;on<2;on++){
                assertTrue(Tint.contrast(c[3],c[on])>=4.5);assertTrue(Tint.contrast(c[2],c[on])>=3);
                assertTrue(Tint.contrast(c[4],c[on])>=3.5);assertTrue(Tint.contrast(c[5],c[on])>=3.5);
            }
            // Text without a card is readable on the drops as well.
            assertTrue(Tint.contrast(c[3],Tint.drop(bg,accent,new int[]{c[3]},new double[]{4.5}))>=4.5);
        }
        assertEquals(0xffa9acb0,Tint.theme(0xffa9acb0,0xffd3d7dc,0xff80c8ff)[0]);
        assertEquals(0xff80c8ff,Tint.drop(0xffa9acb0,0xff80c8ff,new int[]{0xff121c24},new double[]{4.5}));
        float[] v=new float[3];
        for(int i=0;i<5000;i++){
            int c=r.nextInt()|0xff000000;Tint.hsv(c,v);int d=Tint.hsv(v[0],v[1],v[2]);
            for(int s=0;s<24;s+=8)assertTrue(Math.abs((c>>s&255)-(d>>s&255))<=1);
        }
    }
    @Test public void drops(){
        int columns=138,rows=298;
        int[] px=new int[columns*rows],next=new int[columns*rows];float[] field=new float[columns*rows],d=new float[Backdrop.DROPS*3];
        for(double t:new double[]{0,8,333,86400,1e7}){
            Backdrop.place(t,412,892,d);Backdrop.paint(px,field,columns,rows,3,d,1,2,false);
            int n=0;for(int p:px){assertTrue(p==1||p==2);if(p==2)n++;}
            assertTrue("coverage "+n,n>px.length*.05&&n<px.length*.65);
            // One frame later only the edges change.
            Backdrop.place(t+.042,412,892,d);Backdrop.paint(next,field,columns,rows,3,d,1,2,false);
            int moved=0;for(int i=0;i<px.length;i++)if(px[i]!=next[i])moved++;
            assertTrue("moved "+moved,moved<px.length*.02);
        }
        Backdrop.paint(px,field,columns,rows,3,d,0xff000000,0xffffffff,true);
        int soft=0;for(int p:px){assertEquals(0xff,p>>>24);if(p!=0xff000000&&p!=0xffffffff)soft++;}
        assertTrue(soft>50&&soft<px.length*.08);
        int[] light=new int[960],dark=new int[960];Arrays.fill(light,0xffffffff);Arrays.fill(dark,0xff000000);
        assertEquals(20,Tint.shade(light,0xffffe2ec,0xff391625));
        int cover=Tint.shade(dark,0xffffe2ec,0xff391625);
        assertTrue(cover>40&&cover<=85&&Tint.contrast(Tint.mix(0xff000000,0xffffe2ec,cover/100d),0xff391625)>=4.5);
    }
    @Test public void snow(){
        assertEquals(2,Snowfall.level(Snowfall.WINTER,11));assertEquals(2,Snowfall.level(Snowfall.WINTER,1));
        assertEquals(Snowfall.OFF,Snowfall.level(Snowfall.WINTER,2));assertEquals(4,Snowfall.level(4,6));assertEquals(2,Snowfall.level(77,0));
        float[] p=new float[5],q=new float[5];
        for(int level=2;level<=4;level++)for(int i=0;i<200;i++)for(double t:new double[]{0,3.7,900,86400}){
            Snowfall.place(i,level,t,1080,2300,3,p);Snowfall.place(i,level,t+.033,1080,2300,3,q);
            assertTrue(p[0]>=-42&&p[0]<=1122&&p[1]>=-42&&p[1]<=2342&&p[2]>2&&p[2]<21&&p[3]>0&&p[3]<=1);
            assertTrue(q[1]>p[1]&&q[1]-p[1]<12||p[1]>2300);
        }
    }
    @Test public void vibration(){
        assertNotNull(Pulse.pattern(App.VERIFY,App.ON,false));assertNull(Pulse.pattern(App.VERIFY,App.ON,true));
        assertNotNull(Pulse.pattern(App.ON,App.HOLD,true));assertNotNull(Pulse.pattern(App.STOPPING,App.OFF,true));
        assertNull(Pulse.pattern(-1,App.OFF,false));assertNull(Pulse.pattern(App.ON,App.STARTING,true));
    }
}
