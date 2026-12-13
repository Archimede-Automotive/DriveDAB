package com.archimede.drivedab.radio;
/** Nullable measurements are unavailable, never estimated. */
public record RadioMetadata(String serviceKey, String dls, Integer bitrateKbps, Integer cer, Double snrDb, byte[] slideshow, long observedAtMs) {
    public RadioMetadata { java.util.Objects.requireNonNull(serviceKey); slideshow=slideshow==null?null:slideshow.clone(); }
    @Override public byte[] slideshow(){return slideshow==null?null:slideshow.clone();}
}
