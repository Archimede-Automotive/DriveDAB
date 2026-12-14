package com.archimede.drivedab.radio.sources;
import java.util.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
/** Separate, versioned storage. Legacy DAB catalog is never overwritten by this store. */
public final class SourceCatalog {
    public record Entry(MediaId id,Map<String,String> fields){
        public Entry {Objects.requireNonNull(id);fields=Collections.unmodifiableMap(new TreeMap<>(fields));}
    }
    public record State(int schema,Map<MediaId,Entry> entries,Set<MediaId> favorites,Map<Id,MediaId> last,Map<String,String> imported,Map<String,String> extras){
        public State(int schema,Map<MediaId,Entry> entries,Set<MediaId> favorites,Map<Id,MediaId> last,Map<String,String> imported){this(schema,entries,favorites,last,imported,Collections.emptyMap());}
        public State{
            if(schema!=1)throw new IllegalArgumentException("schema");
            entries=Collections.unmodifiableMap(new LinkedHashMap<>(entries));favorites=Collections.unmodifiableSet(new LinkedHashSet<>(favorites));
            EnumMap<Id,MediaId> l=new EnumMap<>(Id.class);l.putAll(last);last=Collections.unmodifiableMap(l);
            imported=Collections.unmodifiableMap(new LinkedHashMap<>(imported));
            extras=Collections.unmodifiableMap(new LinkedHashMap<>(extras));
            for(Map.Entry<MediaId,Entry> e:entries.entrySet())if(!e.getKey().equals(e.getValue().id()))throw new IllegalArgumentException("ID mismatch");
            if(!entries.keySet().containsAll(favorites)||!entries.keySet().containsAll(last.values()))throw new IllegalArgumentException("dangling reference");
            for(Map.Entry<Id,MediaId> e:last.entrySet())if(e.getKey()!=e.getValue().source())throw new IllegalArgumentException("source mismatch");
        }
        public static State empty(){return new State(1,Collections.emptyMap(),Collections.emptySet(),Collections.emptyMap(),Collections.emptyMap());}
    }
    /** save must be atomic, either committed or exception with prior state intact. */
    public interface Store { State load(); void save(State state); }
    private final Store store;private State state;
    public SourceCatalog(Store store){this.store=Objects.requireNonNull(store);state=Objects.requireNonNull(store.load());}
    public synchronized State snapshot(){return state;}
    public synchronized void put(Entry entry){
        Map<MediaId,Entry> entries=new LinkedHashMap<>(state.entries());entries.put(entry.id(),entry);
        commit(new State(1,entries,state.favorites(),state.last(),state.imported(),state.extras()));
    }
    public synchronized void favorite(MediaId id,boolean yes){
        require(id);Set<MediaId> f=new LinkedHashSet<>(state.favorites());if(yes)f.add(id);else f.remove(id);
        commit(new State(1,state.entries(),f,state.last(),state.imported(),state.extras()));
    }
    public synchronized void select(MediaId id){
        require(id);Map<Id,MediaId> l=new EnumMap<>(Id.class);l.putAll(state.last());l.put(id.source(),id);
        commit(new State(1,state.entries(),state.favorites(),l,state.imported(),state.extras()));
    }
    private void require(MediaId id){if(!state.entries().containsKey(id))throw new IllegalArgumentException("unknown ID");}
    private void commit(State next){store.save(next);state=next;}
    /** Transactional compare-and-swap used by fixture validation; no import UI or production caller. */
    public synchronized boolean replace(State expected,State next){if(!state.equals(expected))return false;commit(next);return true;}
}
