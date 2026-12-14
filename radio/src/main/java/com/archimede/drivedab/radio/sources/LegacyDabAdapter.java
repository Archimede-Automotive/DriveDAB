package com.archimede.drivedab.radio.sources;
import com.archimede.drivedab.radio.TunerBackend;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
/** Observe the existing activity-owned USB backend; never open a second connection.
 * The legacy backend is probe-only in G1. No operational capability is promoted.
 */
public final class LegacyDabAdapter implements SourceAdapter {
    private Report latest=Report.unavailable("Ricevitore non collegato");
    private Consumer<Report> events;
    public Id id(){return Id.DAB_USB;}
    public synchronized CompletionStage<Report> activate(long epoch,Consumer<Report> sink){events=sink;return CompletableFuture.completedFuture(latest);}
    public CompletionStage<Boolean> command(Command c){return CompletableFuture.completedFuture(false);}
    public synchronized CompletionStage<Boolean> release(){events=null;return CompletableFuture.completedFuture(true);}
    public void observe(TunerBackend.Snapshot state){
        Availability a; SourceModel.Error error=SourceModel.Error.NONE;
        switch(state.state()){
            case PERMISSION_REQUIRED:case PERMISSION_DENIED:a=Availability.PERMISSION_REQUIRED;error=SourceModel.Error.PERMISSION;break;
            case UNVERIFIED:case READY:case SCANNING:case PLAYING:a=Availability.UNVERIFIED;break;
            case ERROR:a=Availability.ERROR;error=SourceModel.Error.ADAPTER_FAILURE;break;
            case DISCONNECTED:case SIGNAL_LOST:a=Availability.UNAVAILABLE;error=SourceModel.Error.DISCONNECTED;break;
            default:a=Availability.UNAVAILABLE;error=SourceModel.Error.UNAVAILABLE;
        }
        Report next=new Report(a,Playback.IDLE,Collections.emptySet(),null,error,state.detail());
        Consumer<Report> sink;
        synchronized(this){latest=next;sink=events;}
        if(sink!=null)sink.accept(next);
    }
}
