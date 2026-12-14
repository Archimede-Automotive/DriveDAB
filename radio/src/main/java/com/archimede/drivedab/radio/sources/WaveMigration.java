package com.archimede.drivedab.radio.sources;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
/** G1 dry-run schema only. No access to DriveWave files, export or import entry point.
 * Original raw fields (including opaque future fields) are kept; ambiguous records reject the plan.
 */
public final class WaveMigration {
    private WaveMigration(){}
    public record Envelope(int schema,String exportId,String originPackage,String originVersion,List<Entry> records,Set<MediaId> favorites,List<MediaId> history,List<MediaId> queue,MediaId last,Map<String,String> settings,String sha256){
        public Envelope{
            records=Collections.unmodifiableList(new ArrayList<>(records));favorites=Collections.unmodifiableSet(new LinkedHashSet<>(favorites));
            history=Collections.unmodifiableList(new ArrayList<>(history));queue=Collections.unmodifiableList(new ArrayList<>(queue));
            settings=Collections.unmodifiableMap(new TreeMap<>(settings));
        }
    }
    public record Plan(State before,State after,Envelope preserved,boolean alreadyApplied,int records){}
    private static void string(DataOutputStream out,String s)throws IOException{
        if(s==null){out.writeInt(-1);return;}byte[] b=s.getBytes(StandardCharsets.UTF_8);out.writeInt(b.length);out.write(b);
    }
    private static void ids(DataOutputStream out,Collection<MediaId> ids)throws IOException{out.writeInt(ids.size());for(MediaId id:ids)string(out,id.external());}
    private static void fields(DataOutputStream out,Map<String,String> fields)throws IOException{out.writeInt(fields.size());for(Map.Entry<String,String> e:new TreeMap<>(fields).entrySet()){string(out,e.getKey());string(out,e.getValue());}}
    public static String checksum(Envelope e){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
            out.writeInt(e.schema());string(out,e.exportId());string(out,e.originPackage());string(out,e.originVersion());
            out.writeInt(e.records().size());for(Entry r:e.records()){string(out,r.id().external());fields(out,r.fields());}
            List<MediaId> sorted=new ArrayList<>(e.favorites());sorted.sort(Comparator.comparing(MediaId::external));ids(out,sorted);ids(out,e.history());ids(out,e.queue());
            string(out,e.last()==null?null:e.last().external());fields(out,e.settings());out.flush();
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());StringBuilder hex=new StringBuilder();for(byte b:hash)hex.append(String.format(Locale.ROOT,"%02x",b&255));return hex.toString();
        }catch(IOException|NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    public static Plan dryRun(State current,Envelope e){
        if(e.schema()!=1||!("com.archimede.drivewave".equals(e.originPackage())||"com.archimede.drivedab".equals(e.originPackage()))||e.exportId()==null||e.exportId().trim().isEmpty()||e.originVersion()==null||e.records().size()>100000||!checksum(e).equals(e.sha256()))throw new IllegalArgumentException("invalid envelope");
        Map<MediaId,Entry> records=new LinkedHashMap<>();
        for(Entry item:e.records()){
            if(item.id().source()!=Id.INTERNET_RADIO||records.put(item.id(),item)!=null)throw new IllegalArgumentException("duplicate or foreign ID");
        }
        Set<MediaId> refs=new HashSet<>(e.favorites());refs.addAll(e.history());refs.addAll(e.queue());if(e.last()!=null)refs.add(e.last());
        if(!records.keySet().containsAll(refs))throw new IllegalArgumentException("dangling Wave references");
        String prior=current.imported().get(e.exportId());
        if(prior!=null){if(!prior.equals(e.sha256()))throw new IllegalArgumentException("export ID collision");return new Plan(current,current,e,true,records.size());}
        Map<MediaId,Entry> merged=new LinkedHashMap<>(current.entries());
        for(Entry item:records.values()){Entry old=merged.get(item.id());if(old!=null&&!old.equals(item))throw new IllegalArgumentException("ambiguous ID collision");merged.put(item.id(),item);}
        Set<MediaId> fav=new LinkedHashSet<>(current.favorites());fav.addAll(e.favorites());
        Map<Id,MediaId> last=new EnumMap<>(Id.class);last.putAll(current.last());if(e.last()!=null)last.putIfAbsent(Id.INTERNET_RADIO,e.last());
        Map<String,String> imports=new LinkedHashMap<>(current.imported());imports.put(e.exportId(),e.sha256());
        // History, queue, settings and original envelope remain in Plan, never silently applied/discarded.
        return new Plan(current,new State(1,merged,fav,last,imports,current.extras()),e,false,records.size());
    }
}
