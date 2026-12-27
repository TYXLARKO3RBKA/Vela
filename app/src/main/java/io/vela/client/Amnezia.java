package io.vela.client;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import static io.vela.client.Profile.*;

/**
 * Keys of AmneziaVPN (vpn://). A key can also hold the root password of the whole server.
 * Only the finished client configs are taken out of it, everything else is dropped here.
 */
final class Amnezia {
    private Amnezia(){}
    static String expand(String text)throws Exception{
        if(!text.regionMatches(true,0,"vpn://",0,6)&&!text.matches("(?is).*\\nvpn://.*"))return text;
        StringBuilder out=new StringBuilder();
        for(String line:text.split("[\\r\\n]+")){
            line=line.trim();
            if(line.regionMatches(true,0,"vpn://",0,6))out.append(open(line.substring(6)));else out.append(line);
            out.append('\n');
            need(out.length()<=LIMIT,"Слишком большой список");
        }
        return out.toString().trim();
    }
    private static String open(String key)throws Exception{
        String json;
        try{
            byte[] raw=Base64.getDecoder().decode(before(key,"#").replaceAll("[\\s=]+","").replace('-','+').replace('_','/'));
            // Qt writes the size in four bytes and then a zlib stream. Some keys are plain JSON.
            int start=0;while(start<raw.length&&raw[start]<=32&&raw[start]>=9)start++;
            json=start<raw.length&&raw[start]=='{'?new String(raw,StandardCharsets.UTF_8):inflate(raw,4);
        }catch(IllegalArgumentException|DataFormatException|ArrayIndexOutOfBoundsException bad){throw new Problem("Не удалось прочитать ключ Amnezia");}
        JSONObject root=read(json);
        JSONArray boxes=root.optJSONArray("containers");
        String title=clean(root.optString("description")),main=root.optString("defaultContainer");
        List<String> links=new ArrayList<>();
        if(boxes!=null)for(int i=0;i<boxes.length()&&i<16;i++){
            JSONObject box=boxes.optJSONObject(i);if(box==null)continue;
            List<String> found=new ArrayList<>();
            for(Iterator<String> it=box.keys();it.hasNext();){
                JSONObject part=box.optJSONObject(it.next());
                if(part!=null&&!part.optString("last_config").isEmpty())found.addAll(convert(part.optString("last_config"),title));
            }
            // The server that Amnezia itself would use goes first.
            links.addAll(box.optString("container").equals(main)?0:links.size(),found);
        }
        if(links.isEmpty()){
            boolean account=root.has("api_config")||root.has("api_endpoint")||root.has("api_key")||root.has("auth_data");
            throw new Problem(account?"Это ключ подписки Amnezia. В нём нет адреса сервера, он открывается только в приложении Amnezia"
                :"В ключе Amnezia нет готового подключения. Создай в Amnezia доступ для пользователя");
        }
        return String.join("\n",links);
    }
    private static String inflate(byte[] raw,int from)throws DataFormatException,Problem{
        Inflater zip=new Inflater();
        try{
            zip.setInput(raw,from,raw.length-from);
            byte[] out=new byte[Math.min(LIMIT,Math.max(1024,raw.length*4))];int n=0;
            while(!zip.finished()){
                if(n==out.length){need(n<LIMIT,"Слишком большой ключ Amnezia");out=Arrays.copyOf(out,Math.min(LIMIT,n*2));}
                int got=zip.inflate(out,n,out.length-n);
                if(got==0&&(zip.needsInput()||zip.needsDictionary()))throw new DataFormatException();
                n+=got;
            }
            return new String(out,0,n,StandardCharsets.UTF_8);
        }finally{zip.end();}
    }
    private static JSONObject read(String json)throws Exception{
        Object v;
        try{v=Formats.document(json);}catch(Exception bad){throw new Problem("Не удалось прочитать ключ Amnezia");}
        need(v instanceof JSONObject,"Не удалось прочитать ключ Amnezia");
        return (JSONObject)v;
    }
    /** WireGuard and AmneziaWG files, OpenVPN files and Xray JSON. Other containers have no use here. */
    private static List<String> convert(String last,String title){
        List<String> out=new ArrayList<>();
        try{
            String text=last.trim();
            if(text.startsWith("{")){
                JSONObject v=read(text);
                if(!v.optString("config").isEmpty())text=v.optString("config").trim();
            }
            String name=title.isEmpty()?"":"#"+Side.enc(title);
            int at=text.indexOf("[Interface]");
            if(at>=0)out.add(wireguardFile(text.substring(at))+name);
            else for(String link:Formats.normalize(text).split("\n")){
                if(link.contains("://"))out.add(link.contains("#")&&!link.endsWith("#")||link.startsWith("ovpn://")?link:before(link,"#")+name);
            }
        }catch(Exception unsupported){}
        return out;
    }
}
