package com.archimede.drivedab.radio.sources;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
public class SourceCoordinatorTest {
    static final class Fake implements SourceAdapter{
        final Id id;Consumer<Report> sink;int activated,released,commands;CompletableFuture<Boolean> release=CompletableFuture.completedFuture(true);
        Fake(Id id){this.id=id;}
        public Id id(){return id;}
        public CompletionStage<Report> activate(long epoch,Consumer<Report> events){activated++;sink=events;return CompletableFuture.completedFuture(ready(Playback.IDLE));}
        public CompletionStage<Boolean> command(Command c){commands++;return CompletableFuture.completedFuture(true);}
        public CompletionStage<Boolean> release(){released++;return release;}
        static Report ready(Playback p){return new Report(Availability.READY,p,EnumSet.of(Capability.PLAY,Capability.PAUSE,Capability.STOP),null,SourceModel.Error.NONE,"");}
    }
    static SourceCoordinator setup(Fake a,Fake b,long timeout){return new SourceCoordinator(Arrays.asList(a,b,new UnavailableAdapters.Internet(),new UnavailableAdapters.Internal(),new UnavailableAdapters.UsbMusic()),timeout);}
    static Command cmd(Action action){return new Command("cmd",action,null,null);}
    @Test public void serializedSwitchNoAutoplayAndStaleEventsIgnored()throws Exception{
        Fake a=new Fake(Id.DAB_USB),b=new Fake(Id.AM_FM_TUNER);
        try(SourceCoordinator c=setup(a,b,1000)){
            assertEquals(Result.ACCEPTED,c.select(a.id(),"a").get().result());assertEquals(0,a.commands);
            Consumer<Report> old=a.sink;a.release=new CompletableFuture<>();
            CompletableFuture<Ack> switched=c.select(b.id(),"b");
            assertEquals(0,b.activated);assertEquals(Result.BUSY,c.command(cmd(Action.PLAY)).get().result());
            assertEquals(Result.BUSY,c.select(Id.LOCAL_USB,"race").get().result());
            a.release.complete(true);assertEquals(Result.ACCEPTED,switched.get().result());assertEquals(1,b.activated);
            old.accept(Fake.ready(Playback.PLAYING));assertEquals(b.id(),c.snapshot().source());assertEquals(Playback.IDLE,c.snapshot().report().playback());assertEquals(0,b.commands);
        }
    }
    @Test public void timeoutAndFailedReleaseNeverActivateSecondSource()throws Exception{
        Fake a=new Fake(Id.DAB_USB),b=new Fake(Id.AM_FM_TUNER);
        try(SourceCoordinator c=setup(a,b,100)){
            c.select(a.id(),"a").get();a.release=new CompletableFuture<>();
            assertEquals(Result.TIMEOUT,c.select(b.id(),"b").get(2,TimeUnit.SECONDS).result());
            a.release.complete(true);assertEquals(0,b.activated);assertTrue(c.snapshot().releaseUnconfirmed());assertEquals(Result.REJECTED,c.select(b.id(),"again").get().result());
        }
        a=new Fake(Id.DAB_USB);b=new Fake(Id.AM_FM_TUNER);
        try(SourceCoordinator c=setup(a,b,1000)){c.select(a.id(),"a").get();a.release=CompletableFuture.completedFuture(false);assertEquals(Result.FAILED,c.select(b.id(),"b").get().result());assertEquals(0,b.activated);}
    }
    @Test public void unavailableAndDisconnectDenyPlayback()throws Exception{
        Fake a=new Fake(Id.DAB_USB),b=new Fake(Id.AM_FM_TUNER);
        try(SourceCoordinator c=setup(a,b,1000)){
            c.select(Id.INTERNET_RADIO,"i").get();assertEquals(Availability.UNAVAILABLE,c.snapshot().report().availability());assertEquals(Result.UNSUPPORTED,c.command(cmd(Action.PLAY)).get().result());
            c.select(a.id(),"a").get();assertEquals(Result.ACCEPTED,c.command(cmd(Action.PLAY)).get().result());
            a.sink.accept(Fake.ready(Playback.PLAYING));assertEquals(Playback.PLAYING,c.snapshot().report().playback());
            a.sink.accept(Report.unavailable("detached"));assertEquals(Result.UNSUPPORTED,c.command(cmd(Action.PLAY)).get().result());
            a.sink.accept(Fake.ready(Playback.PLAYING));assertTrue(c.snapshot().releaseUnconfirmed());
        }
    }
    @Test public void legacyBridgeNeverPromotesUnverifiedCapabilities(){
        LegacyDabAdapter dab=new LegacyDabAdapter();
        try(SourceCoordinator c=new SourceCoordinator(Arrays.asList(dab,new UnavailableAdapters.AmFm(),new UnavailableAdapters.Internet(),new UnavailableAdapters.Internal(),new UnavailableAdapters.UsbMusic()),1000)){
            c.select(Id.DAB_USB,"probe").join();
            dab.observe(new com.archimede.drivedab.radio.TunerBackend.Snapshot(com.archimede.drivedab.radio.TunerBackend.State.UNVERIFIED,"candidate",Collections.emptySet()));
            assertEquals(Availability.UNVERIFIED,c.snapshot().report().availability());assertTrue(c.snapshot().report().capabilities().isEmpty());assertNull(c.snapshot().report().metadata());
        }
    }
    @Test public void unavailableEnginesExposeNoPlaybackCapabilities(){
        LegacyDabAdapter dab=new LegacyDabAdapter();
        try(SourceCoordinator c=new SourceCoordinator(Arrays.asList(dab,new UnavailableAdapters.AmFm(),new UnavailableAdapters.Internet(),new UnavailableAdapters.Internal(),new UnavailableAdapters.UsbMusic()),1000)){
            for(Id id:Id.values()){
                assertEquals(Result.ACCEPTED,c.select(id,id.name()).join().result());
                assertEquals(Availability.UNAVAILABLE,c.snapshot().report().availability());
                assertTrue(c.snapshot().report().capabilities().isEmpty());
                assertEquals(Result.UNSUPPORTED,c.command(cmd(Action.PLAY)).join().result());
            }
        }
    }
    @Test public void focusResumeRequiresSameLeaseAndNoExplicitStop(){
        IntegrationContracts.FocusLease f=new IntegrationContracts.FocusLease(Id.DAB_USB,1,2);
        IntegrationContracts.ResumeGuard g=new IntegrationContracts.ResumeGuard(f,true);
        assertTrue(g.mayResume(f,false));assertFalse(g.mayResume(f,true));assertFalse(g.mayResume(new IntegrationContracts.FocusLease(Id.DAB_USB,2,2),false));
    }
}
