package com.archimede.drivedab;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import com.archimede.drivedab.radio.sources.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
public class InternetLibraryTest{
    static final class Memory implements Store{State value=State.empty();boolean fail;public State load(){return value;}public void save(State s){if(fail)throw new IllegalStateException("test failure");value=s;}}
    @Test public void exportImportIdempotenceAndDurableRollback()throws Exception{
        Memory original=new Memory();SourceCatalog a=new SourceCatalog(original);InternetLibrary src=new InternetLibrary(a);
        src.custom("Test only","https://example.test/stream","https://example.test/fallback","IT");
        MediaId id=a.snapshot().entries().keySet().iterator().next();a.favorite(id,true);src.select(id,Collections.singletonList(id));src.remember(id);
        src.setSetting("remote_logos","true");String raw=src.exportSnapshot("0.2.1-dev");
        Memory target=new Memory();SourceCatalog b=new SourceCatalog(target);InternetLibrary dst=new InternetLibrary(b);
        State empty=b.snapshot();InternetLibrary.ImportPlan plan=dst.preview(raw);assertEquals(1,plan.plan.records());
        dst.apply(plan);assertTrue(b.snapshot().favorites().contains(id));assertEquals(id,dst.selected().id());assertEquals(Collections.singletonList(id),dst.history());assertEquals(Collections.singletonList(id),dst.queue());
        assertEquals("false",dst.setting("remote_logos","false"));assertTrue(dst.preview(raw).plan.alreadyApplied());
        target.value=SourceJson.decode(SourceJson.encode(target.value));InternetLibrary restored=new InternetLibrary(new SourceCatalog(target));restored.rollback();assertEquals(empty,target.value);
        target.fail=true;assertThrows(IllegalStateException.class,()->restored.apply(restored.preview(raw)));assertEquals(empty,target.value);
    }
    @Test public void changedAfterImportCannotBeSilentlyOverwritten()throws Exception{
        Memory s=new Memory();SourceCatalog c=new SourceCatalog(s);InternetLibrary l=new InternetLibrary(c);l.custom("Test only","https://example.test/live","","IT");
        Memory dest=new Memory();SourceCatalog dc=new SourceCatalog(dest);InternetLibrary d=new InternetLibrary(dc);d.apply(d.preview(l.exportSnapshot("test")));
        d.setSetting("country_code","GB");assertThrows(IllegalStateException.class,d::rollback);assertEquals("GB",d.setting("country_code","IT"));
    }
    @Test public void schemaG1WithoutExtrasRemainsReadable()throws Exception{
        assertEquals(State.empty(),SourceJson.decode("{\"schema\":1,\"entries\":[],\"favorites\":[],\"last\":{},\"imported\":{}}"));
    }
}
