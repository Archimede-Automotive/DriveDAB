package com.archimede.drivedab.radio.sources;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
public class WaveMigrationTest {
    static final class Memory implements Store{State value=State.empty();boolean fail;public State load(){return value;}public void save(State s){if(fail)throw new IllegalStateException("test write failure");value=s;}}
    static Entry station(Id id,String key){return new Entry(new MediaId(id,key),Collections.singletonMap("name","test fixture"));}
    static WaveMigration.Envelope envelope(Entry e,String hash){
        return new WaveMigration.Envelope(1,"fixture-id","com.archimede.drivewave","0.3.12",Collections.singletonList(e),Collections.singleton(e.id()),Collections.singletonList(e.id()),Collections.singletonList(e.id()),e.id(),Collections.singletonMap("explicit_stop","true"),hash);
    }
    @Test public void dryRunIdempotenceIntegrityAndRollback(){
        Memory store=new Memory();SourceCatalog cat=new SourceCatalog(store);Entry dab=station(Id.DAB_USB,"A:B:C:D");cat.put(dab);cat.favorite(dab.id(),true);cat.select(dab.id());
        State original=cat.snapshot();Entry wave=station(Id.INTERNET_RADIO,"custom:fixture");WaveMigration.Envelope unsigned=envelope(wave,"");WaveMigration.Envelope e=envelope(wave,WaveMigration.checksum(unsigned));
        WaveMigration.Plan plan=WaveMigration.dryRun(original,e);assertEquals(original,cat.snapshot());assertEquals(2,plan.after().entries().size());assertEquals(e,plan.preserved());
        assertTrue(cat.replace(plan.before(),plan.after()));assertEquals(plan.after(),new SourceCatalog(store).snapshot());assertTrue(WaveMigration.dryRun(cat.snapshot(),e).alreadyApplied());
        assertTrue(cat.replace(plan.after(),plan.before()));assertEquals(original,cat.snapshot());
        assertThrows(IllegalArgumentException.class,()->WaveMigration.dryRun(original,envelope(wave,"bad")));
        store.fail=true;assertThrows(IllegalStateException.class,()->cat.replace(original,plan.after()));assertEquals(original,cat.snapshot());assertEquals(original,store.value);
    }
    @Test public void idsAreNamespacedAndCollisionCannotLoseRecords(){
        Memory store=new Memory();SourceCatalog cat=new SourceCatalog(store);
        Entry a=station(Id.DAB_USB,"same"),b=station(Id.INTERNET_RADIO,"same");cat.put(a);cat.put(b);cat.select(a.id());cat.select(b.id());
        assertEquals(2,cat.snapshot().entries().size());assertEquals(2,cat.snapshot().last().size());assertEquals(b.id(),MediaId.parse(b.id().external()));
        Entry collision=new Entry(b.id(),Collections.singletonMap("name","different"));WaveMigration.Envelope e=envelope(collision,WaveMigration.checksum(envelope(collision,"")));
        assertThrows(IllegalArgumentException.class,()->WaveMigration.dryRun(cat.snapshot(),e));assertEquals(b,cat.snapshot().entries().get(b.id()));
    }
}
