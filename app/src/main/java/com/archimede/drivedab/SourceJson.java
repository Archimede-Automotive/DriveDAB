package com.archimede.drivedab;
import java.util.*;
import org.json.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
/** Backward-compatible G1 storage codec; one atomic snapshot, no destructive defaults. */
final class SourceJson {
    private SourceJson(){}
    static JSONObject fields(Map<String,String> values)throws JSONException{
        JSONObject out=new JSONObject();for(Map.Entry<String,String> e:new TreeMap<>(values).entrySet())out.put(e.getKey(),e.getValue()==null?JSONObject.NULL:e.getValue());return out;
    }
    static Map<String,String> fields(JSONObject object)throws JSONException{
        Map<String,String> out=new TreeMap<>();
        for(Iterator<String> it=object.keys();it.hasNext();){String k=it.next();Object v=object.get(k);if(v!=JSONObject.NULL&&!(v instanceof String))throw new JSONException("Expected string field: "+k);out.put(k,object.isNull(k)?null:object.getString(k));}
        return out;
    }
    static JSONArray records(Collection<Entry> values)throws JSONException{
        JSONArray a=new JSONArray();for(Entry e:values)a.put(new JSONObject().put("id",e.id().external()).put("fields",fields(e.fields())));return a;
    }
    static List<Entry> records(JSONArray a)throws JSONException{
        if(a.length()>10000)throw new JSONException("Too many records");
        List<Entry> out=new ArrayList<>();for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);out.add(new Entry(MediaId.parse(j.getString("id")),fields(j.getJSONObject("fields"))));}return out;
    }
    static JSONArray ids(Collection<MediaId> values){JSONArray a=new JSONArray();for(MediaId id:values)a.put(id.external());return a;}
    static List<MediaId> ids(JSONArray a)throws JSONException{
        if(a.length()>20000)throw new JSONException("Too many IDs");
        List<MediaId> out=new ArrayList<>();for(int i=0;i<a.length();i++)out.add(MediaId.parse(a.getString(i)));return out;
    }
    static String encode(State state)throws JSONException{
        JSONObject last=new JSONObject();for(Map.Entry<Id,MediaId> e:state.last().entrySet())last.put(e.getKey().name(),e.getValue().external());
        return new JSONObject().put("schema",state.schema()).put("entries",records(state.entries().values())).put("favorites",ids(state.favorites())).put("last",last).put("imported",fields(state.imported())).put("extras",fields(state.extras())).toString();
    }
    static State decode(String raw)throws JSONException{
        JSONObject o=new JSONObject(raw);Map<MediaId,Entry> entries=new LinkedHashMap<>();
        for(Entry e:records(o.getJSONArray("entries")))if(entries.put(e.id(),e)!=null)throw new JSONException("Duplicate ID");
        Map<Id,MediaId> last=new EnumMap<>(Id.class);JSONObject l=o.getJSONObject("last");
        for(Iterator<String> it=l.keys();it.hasNext();){String k=it.next();last.put(Id.valueOf(k),MediaId.parse(l.getString(k)));}
        JSONObject ex=o.optJSONObject("extras");
        return new State(o.getInt("schema"),entries,new LinkedHashSet<>(ids(o.getJSONArray("favorites"))),last,fields(o.getJSONObject("imported")),ex==null?Collections.emptyMap():fields(ex));
    }
}
