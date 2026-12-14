package com.archimede.drivedab.radio.sources;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
/** Separate extension points. G1 has no real playback implementation for these engines. */
public final class UnavailableAdapters {
    private UnavailableAdapters(){}
    private abstract static class Stub implements SourceAdapter {
        private final Id id;
        Stub(Id id){this.id=id;}
        public final Id id(){return id;}
        public final CompletionStage<Report> activate(long epoch,Consumer<Report> events){return CompletableFuture.completedFuture(Report.unavailable("G1: motore non operativo"));}
        public final CompletionStage<Boolean> command(Command command){return CompletableFuture.completedFuture(false);}
        public final CompletionStage<Boolean> release(){return CompletableFuture.completedFuture(true);}
    }
    public static final class AmFm extends Stub {public AmFm(){super(Id.AM_FM_TUNER);}}
    public static final class Internet extends Stub {public Internet(){super(Id.INTERNET_RADIO);}}
    public static final class Internal extends Stub {public Internal(){super(Id.LOCAL_INTERNAL);}}
    public static final class UsbMusic extends Stub {public UsbMusic(){super(Id.LOCAL_USB);}}
}
