package com.archimede.drivedab.radio.sources;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
/** G1 contracts only. No exported service, real focus request or peer connection. */
public final class IntegrationContracts {
    private IntegrationContracts(){}
    public record ControllerIdentity(String packageName,int uid,String certificateSha256) {}
    public interface Trust {boolean authorized(ControllerIdentity identity);}
    public interface SessionBridge {
        void publish(Snapshot snapshot);
        CompletionStage<Ack> selectSource(ControllerIdentity controller,String requestId,Id source);
        CompletionStage<Ack> command(ControllerIdentity controller,Command command);
        Set<Capability> allowed(ControllerIdentity controller,Snapshot snapshot);
    }
    public enum FocusChange { GAIN, LOSS, TRANSIENT_LOSS, DUCK }
    public record FocusLease(Id source,long epoch,long userIntentRevision) {}
    public interface AudioFocus { CompletionStage<Boolean> acquire(FocusLease lease);void release(FocusLease lease);void onChange(FocusLease lease,FocusChange change); }
    public record ResumeGuard(FocusLease lease,boolean previouslyPlaying) {
        public boolean mayResume(FocusLease current,boolean explicitStopOrPause){return previouslyPlaying&&!explicitStopOrPause&&lease.equals(current);}
    }
}
