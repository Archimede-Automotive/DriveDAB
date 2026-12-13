package com.archimede.drivedab;
import android.content.Context;
import android.content.SharedPreferences;
import com.archimede.drivedab.radio.*;
import org.json.*;
import java.util.*;
/** One atomic preference record; catalog is cache, never a live claim. */
final class LocalStore implements Catalog.Store {
    private final SharedPreferences prefs;
    LocalStore(Context c){prefs=c.getSharedPreferences("radio_local",Context.MODE_PRIVATE);}
    private JSONObject read(){try{return new JSONObject(prefs.getString("catalog","{}"));}catch(JSONException e){return new JSONObject();}}
    @Override public List<Station> loadStations(){List<Station> out=new ArrayList<>();JSONArray a=read().optJSONArray("stations");if(a!=null)for(int i=0;i<a.length();i++)try{JSONObject o=a.getJSONObject(i);out.add(new Station(o.getString("ecc"),o.getString("eid"),o.getString("sid"),o.getString("cid"),o.getString("name"),o.getString("ensemble")));}catch(JSONException|IllegalArgumentException ignored){}return out;}
    @Override public Set<String> loadFavorites(){Set<String> out=new LinkedHashSet<>();JSONArray a=read().optJSONArray("favorites");if(a!=null)for(int i=0;i<a.length();i++)if(a.optString(i,null)!=null)out.add(a.optString(i));return out;}
    @Override public void save(List<Station> stations,Set<String> favorites){
        try{JSONArray a=new JSONArray();for(Station s:stations){JSONObject o=new JSONObject();o.put("ecc",s.ecc());o.put("eid",s.ensembleId());o.put("sid",s.serviceId());o.put("cid",s.componentId());o.put("name",s.name());o.put("ensemble",s.ensemble());a.put(o);}
            JSONObject root=new JSONObject();root.put("stations",a);root.put("favorites",new JSONArray(favorites));prefs.edit().putString("catalog",root.toString()).apply();
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    boolean isNight(){return prefs.getBoolean("night",true);}
    void setNight(boolean night){prefs.edit().putBoolean("night",night).apply();}
}
