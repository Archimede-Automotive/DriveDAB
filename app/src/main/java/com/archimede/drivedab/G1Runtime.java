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
    final InternetLibrary library;
    final InternetAdapter internet;
    G1Runtime(Context context){
        catalog=new SourceCatalog(new JsonStore(context));
        library=new InternetLibrary(catalog);
        internet=new InternetAdapter(context,library);
        coordinator=new SourceCoordinator(Arrays.asList(new UnavailableAdapters.AmFm(),dab,internet,new UnavailableAdapters.Internal(),new UnavailableAdapters.UsbMusic()),3000);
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
            try{return SourceJson.decode(raw);}
            catch(JSONException|IllegalArgumentException ex){throw new IllegalStateException("G1 catalog invalid; original retained",ex);}
        }
        public void save(State state){
            try{
                String data=SourceJson.encode(state);
                if(data.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>24*1024*1024)throw new IllegalStateException("Limite archivio; dati originali conservati");
                if(!prefs.edit().putString("catalog_v1",data).commit())throw new IllegalStateException("G1 storage commit failed");
            }catch(JSONException e){throw new IllegalStateException(e);}
        }
    }
}
