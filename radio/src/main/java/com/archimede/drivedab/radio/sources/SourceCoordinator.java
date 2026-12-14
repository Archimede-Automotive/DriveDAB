package com.archimede.drivedab.radio.sources;
import java.util.*;
import java.util.concurrent.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;

/** Serialized transitions. A failed/late release is fail-closed until disposal.
 * No adapter is activated while another owns the lease. Callbacks are epoch-gated.
 * Adapter calls are nonblocking by contract; never wait on their completion under the lock.
 */
public final class SourceCoordinator implements AutoCloseable {
    private final EnumMap<Id,SourceAdapter> adapters=new EnumMap<>(Id.class);
    private final ScheduledExecutorService timer;
    private final long timeoutMs;
    private SourceAdapter owner;
    private long epoch,revision,operation;
    private boolean busy,unsafe,closed,wantsPlay;
    private Report report=Report.unavailable("Nessuna sorgente selezionata");
    private CompletableFuture<Ack> pending;
    private String pendingRequestId;
    private ScheduledFuture<?> deadline;
    public SourceCoordinator(Collection<SourceAdapter> sources,long timeoutMs){
        if(timeoutMs<=0)throw new IllegalArgumentException("timeout");
        this.timeoutMs=timeoutMs;
        for(SourceAdapter a:sources)if(adapters.put(a.id(),a)!=null)throw new IllegalArgumentException("duplicate adapter");
        if(adapters.size()!=Id.values().length)throw new IllegalArgumentException("five adapters required");
        timer=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"radio-source-timeout");t.setDaemon(true);return t;});
    }
    public synchronized Snapshot snapshot(){return new Snapshot(1,revision,epoch,owner==null?null:owner.id(),report,busy,unsafe);}
    private CompletableFuture<Ack> result(String id,Result r){return CompletableFuture.completedFuture(new Ack(id,r,revision));}
    private void update(Report r){report=r;revision++;}
    private void fail(SourceModel.Error e,String why){unsafe=true;wantsPlay=false;update(Report.error(e,why));}
    private void attemptQuiesce(){if(owner!=null)try{owner.release();}catch(RuntimeException ignored){}}
    private void complete(long op,String id,Result r){
        if(op!=operation||pending==null)return;
        CompletableFuture<Ack> p=pending;pending=null;pendingRequestId=null;busy=false;revision++;
        if(deadline!=null){deadline.cancel(false);deadline=null;}
        p.complete(new Ack(id,r,revision));
    }
    private long begin(CompletableFuture<Ack> future,String id){
        busy=true;pending=future;pendingRequestId=id;revision++;long op=++operation;
        deadline=timer.schedule(()->{synchronized(this){
            if(closed||!busy||operation!=op)return;
            fail(SourceModel.Error.TIMEOUT,"Operazione non confermata; nuova sorgente bloccata");
            epoch++;attemptQuiesce();complete(op,id,Result.TIMEOUT);
        }},timeoutMs,TimeUnit.MILLISECONDS);
        return op;
    }
    public synchronized CompletableFuture<Ack> select(Id id,String requestId){
        Objects.requireNonNull(id);Objects.requireNonNull(requestId);
        if(closed||unsafe)return result(requestId,Result.REJECTED);
        if(busy)return result(requestId,Result.BUSY);
        if(owner!=null&&owner.id()==id)return result(requestId,Result.ACCEPTED);
        CompletableFuture<Ack> future=new CompletableFuture<>();
        long op=begin(future,requestId);epoch++;wantsPlay=false;
        if(owner==null){activate(id,requestId,op);return future;}
        SourceAdapter old=owner;
        update(new Report(Availability.INITIALIZING,Playback.IDLE,Collections.emptySet(),null,SourceModel.Error.NONE,"Rilascio sorgente"));
        try{
            old.release().whenComplete((ok,error)->{synchronized(this){
                if(closed||!busy||operation!=op)return;
                if(error!=null||!Boolean.TRUE.equals(ok)){
                    fail(SourceModel.Error.RELEASE_UNCONFIRMED,"Rilascio non confermato");complete(op,requestId,Result.FAILED);return;
                }
                owner=null;activate(id,requestId,op);
            }});
        }catch(RuntimeException e){fail(SourceModel.Error.RELEASE_UNCONFIRMED,"Rilascio fallito");complete(op,requestId,Result.FAILED);}
        return future;
    }
    private void activate(Id id,String requestId,long op){
        owner=adapters.get(id);long lease=++epoch;
        update(new Report(Availability.INITIALIZING,Playback.IDLE,Collections.emptySet(),null,SourceModel.Error.NONE,"Inizializzazione"));
        try{
            owner.activate(lease,r->event(lease,r)).whenComplete((r,error)->{synchronized(this){
                if(closed||!busy||operation!=op||epoch!=lease)return;
                if(error!=null||r==null){fail(SourceModel.Error.ADAPTER_FAILURE,"Attivazione non confermata");complete(op,requestId,Result.FAILED);return;}
                if(r.playback()==Playback.PLAYING||r.playback()==Playback.BUFFERING){fail(SourceModel.Error.UNSOLICITED_PLAYBACK,"Riproduzione non richiesta");complete(op,requestId,Result.FAILED);return;}
                update(r);complete(op,requestId,Result.ACCEPTED);
            }});
        }catch(RuntimeException e){fail(SourceModel.Error.ADAPTER_FAILURE,"Attivazione fallita");complete(op,requestId,Result.FAILED);}
    }
    private synchronized void event(long lease,Report r){
        if(closed||unsafe||owner==null||epoch!=lease||r==null)return;
        if((r.playback()==Playback.PLAYING||r.playback()==Playback.BUFFERING)&&!wantsPlay){
            fail(SourceModel.Error.UNSOLICITED_PLAYBACK,"Riproduzione non richiesta");
            epoch++;
            attemptQuiesce();
            if(pending!=null)complete(operation,pendingRequestId,Result.FAILED);
            return;
        }
        if(r.availability()!=Availability.READY)wantsPlay=false;
        update(r);
    }
    public synchronized CompletableFuture<Ack> command(Command c){
        Objects.requireNonNull(c);
        if(closed||unsafe)return result(c.requestId(),Result.REJECTED);
        if(busy)return result(c.requestId(),Result.BUSY);
        if(owner==null||report.availability()!=Availability.READY||!report.capabilities().contains(c.required()))return result(c.requestId(),Result.UNSUPPORTED);
        if(c.mediaId()!=null&&c.mediaId().source()!=owner.id())return result(c.requestId(),Result.REJECTED);
        if(c.action()==Action.PLAY)wantsPlay=true;
        if(c.action()==Action.PAUSE||c.action()==Action.STOP||c.action()==Action.TUNE)wantsPlay=false;
        CompletableFuture<Ack> future=new CompletableFuture<>();long op=begin(future,c.requestId());
        try{
            owner.command(c).whenComplete((ok,error)->{synchronized(this){
                if(closed||!busy||operation!=op)return;
                if(error!=null){fail(SourceModel.Error.ADAPTER_FAILURE,"Comando non confermato");complete(op,c.requestId(),Result.FAILED);return;}
                if(!Boolean.TRUE.equals(ok)&&c.action()==Action.PLAY)wantsPlay=false;
                complete(op,c.requestId(),Boolean.TRUE.equals(ok)?Result.ACCEPTED:Result.REJECTED);
            }});
        }catch(RuntimeException e){fail(SourceModel.Error.ADAPTER_FAILURE,"Comando fallito");complete(op,c.requestId(),Result.FAILED);}
        return future;
    }
    @Override public synchronized void close(){
        if(closed)return;closed=true;epoch++;wantsPlay=false;
        if(pending!=null)complete(operation,pendingRequestId,Result.REJECTED);
        if(owner!=null)try{owner.release();}catch(RuntimeException ignored){}
        owner=null;timer.shutdownNow();
    }
}
