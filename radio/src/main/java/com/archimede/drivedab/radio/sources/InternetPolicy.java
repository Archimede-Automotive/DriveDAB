package com.archimede.drivedab.radio.sources;
import java.net.URI;
import java.text.Normalizer;
import java.util.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
/** HTTPS-only Internet policy, identity-preserving display deduplication and queue semantics. */
public final class InternetPolicy {
    private InternetPolicy(){}
    public static boolean valid(String value){
        if(value==null||value.length()>4096)return false;
        try{
            URI u=new URI(value);
            return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&!u.getHost().isEmpty()&&u.getUserInfo()==null&&u.getFragment()==null&&(u.getPort()==-1||u.getPort()>0&&u.getPort()<=65535);
        }catch(Exception e){return false;}
    }
    public static String norm(String text){
        return Normalizer.normalize(text==null?"":text,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).trim();
    }
    public static String field(Entry e,String key){String v=e.fields().get(key);return v==null?"":v;}
    public static List<String> streams(Entry e){
        LinkedHashSet<String> out=new LinkedHashSet<>();String primary=field(e,"stream");if(valid(primary))out.add(primary);
        for(String url:field(e,"fallbackStreams").split("\\n"))if(valid(url))out.add(url);
        return new ArrayList<>(out);
    }
    public static String endpoint(String value){
        if(!valid(value))return "";
        URI u=URI.create(value);String host=u.getHost().toLowerCase(Locale.ROOT);
        if(host.indexOf(':')>=0&&!host.startsWith("["))host="["+host+"]";
        int port=u.getPort();
        return "https://"+host+(port==-1||port==443?"":":"+port)+(u.getRawPath()==null||u.getRawPath().isEmpty()?"/":u.getRawPath())+(u.getRawQuery()==null?"":"?"+u.getRawQuery());
    }
    public static List<Entry> visible(State state,String country,String query,boolean favorite,boolean descending){
        List<Entry> candidates=new ArrayList<>();String q=norm(query);
        for(Entry e:state.entries().values()){
            if(e.id().source()!=Id.INTERNET_RADIO||streams(e).isEmpty())continue;
            if(favorite?!state.favorites().contains(e.id()):!country.equals(field(e,"countryCode")))continue;
            if(!norm(field(e,"name")+" "+field(e,"tags")+" "+field(e,"language")+" "+field(e,"country")).contains(q))continue;
            candidates.add(e);
        }
        // Saved/custom IDs have precedence over directory aliases; originals stay in storage.
        candidates.sort(Comparator.comparingInt(e->state.favorites().contains(e.id())?0:"custom".equals(field(e,"source"))?1:"curated".equals(field(e,"source"))?2:3));
        Set<String> seen=new HashSet<>();List<Entry> out=new ArrayList<>();
        for(Entry e:candidates){
            List<String> endpoints=new ArrayList<>();for(String stream:streams(e))endpoints.add(endpoint(stream));
            boolean duplicate=false;for(String x:endpoints)if(seen.contains(x)){duplicate=true;break;}
            // Never hide explicitly saved or custom records, even if they share an endpoint.
            if(!duplicate||favorite||state.favorites().contains(e.id())||"custom".equals(field(e,"source")))out.add(e);
            seen.addAll(endpoints);
        }
        Comparator<Entry> order=Comparator.comparing(e->norm(field(e,"name")));if(descending)order=order.reversed();out.sort(order.thenComparing(e->e.id().external()));return out;
    }
    public static Entry adjacent(State state,MediaId current,int offset,List<MediaId> queue){
        int index=queue.indexOf(current)+offset;
        if(!queue.contains(current)||index<0||index>=queue.size())return null;
        return state.entries().get(queue.get(index));
    }
}
