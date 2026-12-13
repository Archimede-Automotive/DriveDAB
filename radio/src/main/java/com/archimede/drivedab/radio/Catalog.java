package com.archimede.drivedab.radio;
import java.util.*;
public final class Catalog {
    public interface Store { List<Station> loadStations(); Set<String> loadFavorites(); void save(List<Station> stations, Set<String> favorites); }
    private final Store store;
    private final Map<String,Station> stations=new LinkedHashMap<>();
    private final Set<String> favorites=new LinkedHashSet<>();
    public Catalog(Store store) { this.store=Objects.requireNonNull(store); for(Station s:store.loadStations()) stations.put(s.key(),s); favorites.addAll(store.loadFavorites()); favorites.retainAll(stations.keySet()); }
    public synchronized List<Station> stations(){return Collections.unmodifiableList(new ArrayList<>(stations.values()));}
    public synchronized boolean isFavorite(String key){return favorites.contains(key);}
    public synchronized List<Station> favorites(){return stations.values().stream().filter(s->favorites.contains(s.key())).collect(java.util.stream.Collectors.toList());}
    public synchronized void observed(Station s){stations.put(s.key(),s);persist();}
    public synchronized boolean toggleFavorite(String key){if(!stations.containsKey(key))return false;if(!favorites.remove(key))favorites.add(key);persist();return true;}
    private void persist(){store.save(Collections.unmodifiableList(new ArrayList<>(stations.values())),Collections.unmodifiableSet(new LinkedHashSet<>(favorites)));}
}
