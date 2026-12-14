package com.archimede.drivedab.radio.sources;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
/** Operations must return promptly; completion confirms effects, not merely dispatch.
 * release completes true only after all audio and hardware ownership is quiescent.
 * activate only probes/prepares, never plays. Every event belongs to this activation lease.
 */
public interface SourceAdapter {
    Id id();
    CompletionStage<Report> activate(long epoch,Consumer<Report> events);
    CompletionStage<Boolean> command(Command command);
    CompletionStage<Boolean> release();
}
