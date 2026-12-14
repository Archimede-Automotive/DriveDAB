package com.archimede.drivedab;
import android.content.Context;
import android.content.SharedPreferences;
import com.archimede.drivedab.radio.TunerBackend;
import com.archimede.drivedab.radio.sources.*;
import java.util.*;
import org.json.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;

/** G1 lifecycle bridge. No new service, receiver, UI, permissions or hardware driver. */
final class G1Runtime implements AutoCloseable {
    private final LegacyDabAdapter dab=new LegacyDabAdapter();
    final SourceCoordinator coordinator;
    final SourceCatalog catalog;
    G1Runtime(Context context){
        catalog=new SourceCatalog(new JsonStore(context));
        coordinator=new SourceCoordinator(Arrays.asList(new UnavailableAdapters.AmFm(),dab,new UnavailableAdapters.Internet(),new UnavailableAdapters.Internal(),new UnavailableAdapters.UsbMusic()),3000);
        coordinator.select(Id.DAB_USB,"initial-probe");
    }
    void observe(TunerBackend.Snapshot state){dab.observe(state);}
    @Override public void close(){coordinator.close();}
    private static final class JsonStore implements Store{
        private final SharedPreferences prefs;
        JsonStore(Context c){prefs=c.getSharedPreferences("drive_sources_g1",Context.MODE_PRIVATE);}
        public State load(){
            String raw=prefs.getString("catalog_v1",null);
            if(raw==null)return State.empty();
            try{
                JSONObject o=new JSONObject(raw);Map<MediaId,Entry> entries=new LinkedHashMap<>();JSONArray records=o.getJSONArray("entries");
                for(int i=0;i<records.length();i++){
                    JSONObject r=records.getJSONObject(i),j=r.getJSONObject("fields");MediaId id=MediaId.parse(r.getString("id"));Map<String,String> fields=new TreeMap<>();
                    for(Iterator<String> it=j.keys();it.hasNext();){String k=it.next();fields.put(k,j.isNull(k)?null:j.getString(k));}
                    if(entries.put(id,new Entry(id,fields))!=null)throw new IllegalArgumentException("duplicate ID");
                }
                Set<MediaId> fav=new LinkedHashSet<>();JSONArray f=o.getJSONArray("favorites");for(int i=0;i<f.length();i++)fav.add(MediaId.parse(f.getString(i)));
                Map<Id,MediaId> last=new EnumMap<>(Id.class);JSONObject l=o.getJSONObject("last");for(Iterator<String> it=l.keys();it.hasNext();){String k=it.next();last.put(Id.valueOf(k),MediaId.parse(l.getString(k)));}
                Map<String,String> imports=new LinkedHashMap<>();JSONObject im=o.getJSONObject("imported");for(Iterator<String> it=im.keys();it.hasNext();){String k=it.next();imports.put(k,im.getString(k));}
                return new State(o.getInt("schema"),entries,fav,last,imports);
            }catch(JSONException|IllegalArgumentException ex){throw new IllegalStateException("G1 catalog invalid; original retained",ex);}
        }
        public void save(State state){
            try{
                JSONObject o=new JSONObject();o.put("schema",state.schema());JSONArray records=new JSONArray();
                for(Entry e:state.entries().values()){
                    JSONObject r=new JSONObject(),fields=new JSONObject();
                    r.put("id",e.id().external());for(Map.Entry<String,String> f:e.fields().entrySet())fields.put(f.getKey(),f.getValue()==null?JSONObject.NULL:f.getValue());r.put("fields",fields);records.put(r);
                }
                o.put("entries",records);JSONArray fav=new JSONArray();for(MediaId id:state.favorites())fav.put(id.external());o.put("favorites",fav);
                JSONObject last=new JSONObject();for(Map.Entry<Id,MediaId> e:state.last().entrySet())last.put(e.getKey().name(),e.getValue().external());o.put("last",last);
                o.put("imported",new JSONObject(state.imported()));
                if(!prefs.edit().putString("catalog_v1",o.toString()).commit())throw new IllegalStateException("G1 storage commit failed");
            }catch(JSONException e){throw new IllegalStateException(e);}
        }
    }
}
