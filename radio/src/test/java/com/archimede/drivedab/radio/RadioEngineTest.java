package com.archimede.drivedab.radio;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class RadioEngineTest {
    private static final class Memory implements Catalog.Store {
        List<Station> s=List.of();Set<String> f=Set.of();
        public List<Station> loadStations(){return s;}
        public Set<String> loadFavorites(){return f;}
        public void save(List<Station> stations,Set<String> favorites){s=stations;f=favorites;}
    }
    private static final class Fake implements TunerBackend {
        Listener l;int requests,scans;boolean closed;
        public void start(Listener listener){l=listener;state(State.DISCONNECTED,Set.of());}
        void state(State state,Set<Capability> caps){l.onState(new Snapshot(state,"",caps));}
        public void refresh(){}
        public void requestPermission(){requests++;}
        public boolean scan(){scans++;return true;}
        public boolean tune(Station station){return true;}
        public boolean stop(){return true;}
        public void close(){closed=true;}
    }
    private Station station(){return new Station("e1","1234","abcd","0","Test only","Test ensemble");}
    @Test public void disconnectedNeverInventsOrAcceptsData(){Fake f=new Fake();Catalog c=new Catalog(new Memory());RadioEngine e=new RadioEngine(f,c,null,null,()->{});e.start();assertEquals(TunerBackend.State.DISCONNECTED,e.state().state());assertTrue(c.stations().isEmpty());assertFalse(e.scan());assertFalse(e.tune(station()));f.l.onStation(station());assertTrue(c.stations().isEmpty());e.requestPermission();assertEquals(0,f.requests);}
    @Test public void permissionsAndCapabilitiesGateActions(){Fake f=new Fake();RadioEngine e=new RadioEngine(f,new Catalog(new Memory()),null,null,()->{});e.start();f.state(TunerBackend.State.PERMISSION_REQUIRED,Set.of());e.requestPermission();assertEquals(1,f.requests);f.state(TunerBackend.State.UNVERIFIED,Set.of());assertFalse(e.scan());f.state(TunerBackend.State.READY,Set.of(TunerBackend.Capability.SCAN));assertTrue(e.scan());assertEquals(1,f.scans);e.close();assertTrue(f.closed);assertFalse(e.scan());}
    @Test public void favoritesPersistAndIdentityIsStable(){Memory m=new Memory();Catalog c=new Catalog(m);assertFalse(c.toggleFavorite("absent"));Station s=station();c.observed(s);assertTrue(c.toggleFavorite(s.key()));Catalog loaded=new Catalog(m);assertEquals(1,loaded.favorites().size());loaded.observed(new Station("E1","1234","ABCD","0","Renamed","E"));assertEquals(1,loaded.stations().size());assertEquals("Renamed",loaded.favorites().get(0).name());}
    @Test public void metadataClearedOnDetach(){Fake f=new Fake();RadioEngine e=new RadioEngine(f,new Catalog(new Memory()),null,null,()->{});e.start();f.state(TunerBackend.State.PLAYING,Set.of(TunerBackend.Capability.AUDIO));f.l.onMetadata(new RadioMetadata(station().key(),"Test only",null,null,null,null,1));assertNotNull(e.metadata());f.state(TunerBackend.State.DISCONNECTED,Set.of());assertNull(e.metadata());}
}
