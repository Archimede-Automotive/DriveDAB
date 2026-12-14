package com.archimede.drivedab.radio.sources;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;
public class InternetPolicyTest {
    static Entry station(String id,String url,String name,String source){
        Map<String,String> f=new HashMap<>();f.put("stream",url);f.put("name",name);f.put("countryCode","IT");f.put("source",source);
        return new Entry(new MediaId(Id.INTERNET_RADIO,id),f);
    }
    @Test public void httpsAndIdentity(){
        assertFalse(InternetPolicy.valid("http://example.test/a"));assertFalse(InternetPolicy.valid("https://user@example.test/a"));
        assertTrue(InternetPolicy.valid("https://example.test:8443/a"));
        assertEquals(InternetPolicy.endpoint("HTTPS://EXAMPLE.test:443/a"),InternetPolicy.endpoint("https://example.test/a"));
    }
    @Test public void aliasesNeverDestroySavedData(){
        Entry a=station("a","https://example.test/a","Alfa","curated"),b=station("b","https://example.test/a","Alfa","browser"),c=station("c","https://example.test/a","Custom","custom");
        Map<MediaId,Entry> entries=new LinkedHashMap<>();for(Entry e:Arrays.asList(a,b,c))entries.put(e.id(),e);
        State s=new State(1,entries,Collections.singleton(b.id()),Collections.emptyMap(),Collections.emptyMap());
        List<Entry> rows=InternetPolicy.visible(s,"IT","",false,false);
        assertEquals(2,rows.size());assertTrue(rows.contains(b));assertTrue(rows.contains(c));assertEquals(3,s.entries().size());
        assertEquals(Collections.singletonList(b),InternetPolicy.visible(s,"MA","alfa",true,false));
        assertNull(InternetPolicy.adjacent(s,a.id(),-1,Arrays.asList(a.id(),b.id())));
        assertEquals(b,InternetPolicy.adjacent(s,a.id(),1,Arrays.asList(a.id(),b.id())));
    }
}
