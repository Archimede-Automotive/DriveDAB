package com.archimede.drivedab;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.json.*;
import com.archimede.drivedab.radio.sources.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
/** Local catalog plus explicit HTTPS refresh. All updates are single SourceCatalog transactions. */
final class InternetLibrary {
    static final int MAX_FILE=4*1024*1024;
    private static final String HISTORY="internet.history",QUEUE="internet.queue",ROLLBACK="internet.rollback",AFTER="internet.rollback.hash";
    final SourceCatalog catalog;
    InternetLibrary(SourceCatalog c){catalog=c;}
    State state(){return catalog.snapshot();}
    static String field(Entry e,String k){return InternetPolicy.field(e,k);}
    static Entry station(String id,String name,String url,String country,String source,Map<String,String> extra){
        Map<String,String> f=new TreeMap<>(extra);f.put("name",name);f.put("stream",url);f.put("countryCode",country);f.put("source",source);
        return new Entry(new MediaId(Id.INTERNET_RADIO,id),f);
    }
    synchronized void seed(Context context)throws Exception{
        State s=state();if("1".equals(s.extras().get("internet.curated.v1")))return;
        JSONArray list=new JSONArray(read(context.getAssets().open("internet-curated.json"),MAX_FILE));
        Map<MediaId,Entry> entries=new LinkedHashMap<>(s.entries());
        for(int i=0;i<list.length();i++){JSONObject j=list.getJSONObject(i);Entry e=station(j.getString("id"),j.getString("name"),j.getString("stream"),j.getString("countryCode"),"curated",Collections.emptyMap());entries.putIfAbsent(e.id(),e);}
        Map<String,String> x=new LinkedHashMap<>(s.extras());x.put("internet.curated.v1","1");commit(s,entries,s.favorites(),s.last(),s.imported(),x);
    }
    static String read(InputStream input,int limit)throws IOException{
        if(input==null)throw new IOException("File non disponibile");
        try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("Limite dimensione superato");out.write(buf,0,n);}return out.toString("UTF-8");
        }
    }
    static byte[] download(String url,int limit)throws IOException{
        if(!InternetPolicy.valid(url))throw new IOException("Solo HTTPS");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent","DriveRadio/0.2.1");
        try{
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("Risposta troppo grande");out.write(buf,0,n);}return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    static List<Entry> fetch(String country)throws Exception{
        if(!Arrays.asList("IT","MA","GB").contains(country))throw new IllegalArgumentException("Paese");
        Exception failure=null;
        for(String host:Arrays.asList("https://de1.api.radio-browser.info","https://nl1.api.radio-browser.info"))try{
            JSONArray list=new JSONArray(new String(download(host+"/json/stations/bycountrycodeexact/"+country+"?hidebroken=true&order=votes&reverse=true&limit=1000",8*1024*1024),StandardCharsets.UTF_8));
            List<Entry> rows=new ArrayList<>();
            for(int i=0;i<Math.min(1000,list.length());i++){
                JSONObject o=list.getJSONObject(i);String id=o.optString("stationuuid"),name=o.optString("name").trim(),a=o.optString("url_resolved"),b=o.optString("url"),url=InternetPolicy.valid(a)?a:b;
                if(id.isEmpty()||id.length()>256||name.isEmpty()||!InternetPolicy.valid(url))continue;
                Map<String,String> f=new TreeMap<>();for(String key:Arrays.asList("tags","favicon","country","language","codec","bitrate"))f.put(key,o.optString(key));
                if(InternetPolicy.valid(b)&&!b.equals(url))f.put("fallbackStreams",b);
                rows.add(station(id,name,url,country,"browser",f));
            }
            return rows;
        }catch(Exception e){failure=e;}
        throw new IOException("Directory non raggiungibile",failure);
    }
    synchronized void merge(List<Entry> rows){
        State s=state();Map<MediaId,Entry> e=new LinkedHashMap<>(s.entries());
        for(Entry r:rows){
            Entry previous=e.get(r.id());
            if(previous==null||"browser".equals(field(previous,"source")))e.put(r.id(),r);
        }
        commit(s,e,s.favorites(),s.last(),s.imported(),s.extras());
    }
    synchronized void custom(String name,String url,String fallback,String country){
        if(name.trim().isEmpty()||name.length()>256||!InternetPolicy.valid(url)||(!fallback.isEmpty()&&!InternetPolicy.valid(fallback)))throw new IllegalArgumentException("Nome e URL HTTPS validi richiesti");
        Map<String,String> extra=new TreeMap<>();extra.put("fallbackStreams",fallback);
        merge(Collections.singletonList(station("custom:"+UUID.randomUUID(),name.trim(),url,country,"custom",extra)));
    }
    synchronized void deleteCustom(MediaId id){
        State s=state();Entry e=s.entries().get(id);
        if(e==null||!"custom".equals(field(e,"source")))throw new IllegalArgumentException("Non è una radio personale");
        Map<MediaId,Entry> entries=new LinkedHashMap<>(s.entries());entries.remove(id);
        Set<MediaId> favorites=new LinkedHashSet<>(s.favorites());favorites.remove(id);
        Map<Id,MediaId> last=new EnumMap<>(Id.class);last.putAll(s.last());if(id.equals(last.get(Id.INTERNET_RADIO)))last.remove(Id.INTERNET_RADIO);
        Map<String,String> x=new LinkedHashMap<>(s.extras());
        for(String k:Arrays.asList(HISTORY,QUEUE)){List<MediaId> ids=list(s,k);ids.remove(id);x.put(k,SourceJson.ids(ids).toString());}
        commit(s,entries,favorites,last,s.imported(),x);
    }
    static List<MediaId> list(State s,String key){
        try{return SourceJson.ids(new JSONArray(s.extras().getOrDefault(key,"[]")));}
        catch(Exception e){throw new IllegalStateException("Lista non valida",e);}
    }
    List<MediaId> queue(){return list(state(),QUEUE);}
    List<MediaId> history(){return list(state(),HISTORY);}
    Entry selected(){State s=state();return s.entries().get(s.last().get(Id.INTERNET_RADIO));}
    synchronized void select(MediaId id,List<MediaId> queue){
        State s=state();Entry e=s.entries().get(id);if(e==null||id.source()!=Id.INTERNET_RADIO||InternetPolicy.streams(e).isEmpty())throw new IllegalArgumentException("Stazione indisponibile");
        Map<Id,MediaId> last=new EnumMap<>(Id.class);last.putAll(s.last());last.put(Id.INTERNET_RADIO,id);
        Map<String,String> x=new LinkedHashMap<>(s.extras());
        List<MediaId> q=new ArrayList<>();for(MediaId item:queue)if(item.source()==Id.INTERNET_RADIO&&s.entries().containsKey(item)&&!q.contains(item))q.add(item);
        if(!q.contains(id))q.add(id);x.put(QUEUE,SourceJson.ids(q).toString());
        commit(s,s.entries(),s.favorites(),last,s.imported(),x);
    }
    synchronized void remember(MediaId id){
        State s=state();if(!s.entries().containsKey(id))return;List<MediaId> list=list(s,HISTORY);list.remove(id);list.add(0,id);
        Map<String,String> x=new LinkedHashMap<>(s.extras());x.put(HISTORY,SourceJson.ids(list).toString());commit(s,s.entries(),s.favorites(),s.last(),s.imported(),x);
    }
    String setting(String name,String fallback){return state().extras().getOrDefault("internet.setting."+name,fallback);}
    synchronized void setSetting(String name,String value){State s=state();Map<String,String> x=new LinkedHashMap<>(s.extras());x.put("internet.setting."+name,value);commit(s,s.entries(),s.favorites(),s.last(),s.imported(),x);}
    private void commit(State old,Map<MediaId,Entry> entries,Set<MediaId> fav,Map<Id,MediaId> last,Map<String,String> imports,Map<String,String> extras){
        if(!catalog.replace(old,new State(1,entries,fav,last,imports,extras)))throw new IllegalStateException("Archivio cambiato; riprovare");
    }
    private static WaveMigration.Envelope parse(String raw)throws Exception{
        JSONObject j=new JSONObject(raw);
        return new WaveMigration.Envelope(j.getInt("schema"),j.getString("exportId"),j.getString("originPackage"),j.getString("originVersion"),SourceJson.records(j.getJSONArray("records")),new LinkedHashSet<>(SourceJson.ids(j.getJSONArray("favorites"))),SourceJson.ids(j.getJSONArray("history")),SourceJson.ids(j.getJSONArray("queue")),j.isNull("last")?null:MediaId.parse(j.getString("last")),SourceJson.fields(j.getJSONObject("settings")),j.getString("sha256"));
    }
    private static JSONObject encode(WaveMigration.Envelope e)throws JSONException{
        return new JSONObject().put("schema",e.schema()).put("exportId",e.exportId()).put("originPackage",e.originPackage()).put("originVersion",e.originVersion()).put("records",SourceJson.records(e.records())).put("favorites",SourceJson.ids(e.favorites())).put("history",SourceJson.ids(e.history())).put("queue",SourceJson.ids(e.queue())).put("last",e.last()==null?JSONObject.NULL:e.last().external()).put("settings",SourceJson.fields(e.settings())).put("sha256",WaveMigration.checksum(e));
    }
    String exportSnapshot(String version)throws Exception{
        State s=state();List<Entry> entries=new ArrayList<>();Set<MediaId> fav=new LinkedHashSet<>();
        for(Entry e:s.entries().values())if(e.id().source()==Id.INTERNET_RADIO)entries.add(e);
        for(MediaId id:s.favorites())if(id.source()==Id.INTERNET_RADIO)fav.add(id);
        Map<String,String> settings=new TreeMap<>();for(Map.Entry<String,String> e:s.extras().entrySet())if(e.getKey().startsWith("internet.setting."))settings.put(e.getKey().substring(17),e.getValue());
        // Preserve imported envelopes/settings as explicit archived fields, not effective playback preferences.
        for(Map.Entry<String,String> e:s.extras().entrySet())if(e.getKey().startsWith("internet.archive."))settings.put(e.getKey(),e.getValue());
        WaveMigration.Envelope e=new WaveMigration.Envelope(1,UUID.randomUUID().toString(),"com.archimede.drivedab",version,entries,fav,list(s,HISTORY),list(s,QUEUE),s.last().get(Id.INTERNET_RADIO),settings,"");
        String raw=encode(e).toString();if(raw.getBytes(StandardCharsets.UTF_8).length>MAX_FILE)throw new IOException("Backup troppo grande");return raw;
    }
    static final class ImportPlan{
        final WaveMigration.Plan plan;final String raw;final int unavailable;
        ImportPlan(WaveMigration.Plan plan,String raw,int unavailable){this.plan=plan;this.raw=raw;this.unavailable=unavailable;}
    }
    ImportPlan preview(String raw)throws Exception{
        if(raw.getBytes(StandardCharsets.UTF_8).length>MAX_FILE)throw new IOException("File troppo grande");
        WaveMigration.Envelope envelope=parse(raw);
        WaveMigration.Plan p=WaveMigration.dryRun(state(),envelope);
        int invalid=0;for(Entry e:envelope.records())if(InternetPolicy.streams(e).isEmpty())invalid++;
        return new ImportPlan(p,raw,invalid);
    }
    synchronized void apply(ImportPlan preview)throws Exception{
        WaveMigration.Plan p=preview.plan;if(!state().equals(p.before()))throw new IllegalStateException("Archivio cambiato; ripetere anteprima");
        if(p.alreadyApplied())return;
        State old=p.before(),next=p.after();Map<String,String> x=new LinkedHashMap<>(next.extras());
        x.remove(ROLLBACK);x.remove(AFTER);
        x.put("internet.archive."+p.preserved().exportId(),preview.raw);
        // Keep current choices; import history/queue without discarding existing entries.
        for(String k:Arrays.asList(HISTORY,QUEUE)){
            LinkedHashSet<MediaId> ids=new LinkedHashSet<>(list(old,k));ids.addAll(k.equals(HISTORY)?p.preserved().history():p.preserved().queue());
            x.put(k,SourceJson.ids(ids).toString());
        }
        // Raw settings retained in archive, not activated (including auto_resume/remote_logos).
        Map<String,String> backup=new LinkedHashMap<>(old.extras());backup.remove(ROLLBACK);backup.remove(AFTER);
        State previous=new State(1,old.entries(),old.favorites(),old.last(),old.imported(),backup);
        State staged=new State(1,next.entries(),next.favorites(),next.last(),next.imported(),x);
        x.put(ROLLBACK,SourceJson.encode(previous));x.put(AFTER,digest(SourceJson.encode(staged)));
        commit(old,next.entries(),next.favorites(),next.last(),next.imported(),x);
    }
    synchronized void rollback()throws Exception{
        State now=state();String before=now.extras().get(ROLLBACK),expected=now.extras().get(AFTER);
        if(before==null||expected==null)throw new IllegalStateException("Nessuna migrazione da annullare");
        Map<String,String> clean=new LinkedHashMap<>(now.extras());clean.remove(ROLLBACK);clean.remove(AFTER);
        State check=new State(1,now.entries(),now.favorites(),now.last(),now.imported(),clean);
        if(!expected.equals(digest(SourceJson.encode(check))))throw new IllegalStateException("Archivio modificato dopo importazione: rollback automatico bloccato");
        if(!catalog.replace(now,SourceJson.decode(before)))throw new IllegalStateException("Archivio cambiato");
    }
    private static String digest(String value)throws Exception{
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();
    }
}
