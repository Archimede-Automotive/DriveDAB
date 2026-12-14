package com.archimede.drivedab.radio.sources;
import java.util.*;

public final class SourceModel {
    private SourceModel(){}
    public enum Id { AM_FM_TUNER, DAB_USB, INTERNET_RADIO, LOCAL_INTERNAL, LOCAL_USB }
    public enum Availability { UNAVAILABLE, PERMISSION_REQUIRED, UNVERIFIED, INITIALIZING, READY, ERROR }
    public enum Playback { IDLE, BUFFERING, PLAYING, PAUSED, STOPPED, ERROR }
    public enum Capability { PLAY, PAUSE, STOP, PREVIOUS, NEXT, SCAN, TUNE, SEEK, METADATA }
    public enum Action { PLAY, PAUSE, STOP, PREVIOUS, NEXT, SCAN, TUNE, SEEK }
    public enum Result { ACCEPTED, REJECTED, UNSUPPORTED, BUSY, TIMEOUT, FAILED }
    public enum Error { NONE, UNAVAILABLE, PERMISSION, DISCONNECTED, TIMEOUT, RELEASE_UNCONFIRMED, ADAPTER_FAILURE, UNSOLICITED_PLAYBACK }
    public record MediaId(Id source,String key) {
        public MediaId { Objects.requireNonNull(source); Objects.requireNonNull(key); if(key.trim().isEmpty()||key.length()>4096)throw new IllegalArgumentException("Invalid media ID"); }
        public String external(){return source.name()+":"+key;}
        public static MediaId parse(String value){int i=value.indexOf(':');if(i<=0)throw new IllegalArgumentException("Missing source");return new MediaId(Id.valueOf(value.substring(0,i)),value.substring(i+1));}
    }
    public record Metadata(MediaId mediaId,String title,String subtitle,String artworkUri,Long frequencyHz,String channel,Integer bitrateKbps,Double snrDb) {}
    public record Report(Availability availability,Playback playback,Set<Capability> capabilities,Metadata metadata,Error error,String detail) {
        public Report {
            Objects.requireNonNull(availability);Objects.requireNonNull(playback);Objects.requireNonNull(error);
            capabilities=Collections.unmodifiableSet(new HashSet<>(Objects.requireNonNull(capabilities)));
            if(availability!=Availability.READY && !capabilities.isEmpty())throw new IllegalArgumentException("Unavailable source cannot advertise commands");
            if(availability!=Availability.READY && (playback==Playback.PLAYING||playback==Playback.BUFFERING))throw new IllegalArgumentException("Unavailable source cannot play");
        }
        public static Report unavailable(String detail){return new Report(Availability.UNAVAILABLE,Playback.IDLE,Collections.emptySet(),null,Error.UNAVAILABLE,detail);}
        public static Report error(Error e,String detail){return new Report(Availability.ERROR,Playback.ERROR,Collections.emptySet(),null,e,detail);}
    }
    public record Snapshot(int schemaVersion,long revision,long epoch,Id source,Report report,boolean transitioning,boolean releaseUnconfirmed) {}
    public record Command(String requestId,Action action,MediaId mediaId,Long positionMs) {
        public Command { Objects.requireNonNull(requestId);Objects.requireNonNull(action);if(requestId.isEmpty())throw new IllegalArgumentException("requestId");if(positionMs!=null&&positionMs<0)throw new IllegalArgumentException("position"); }
        public Capability required(){return Capability.valueOf(action.name());}
    }
    public record Ack(String requestId,Result result,long revision) {}
}
