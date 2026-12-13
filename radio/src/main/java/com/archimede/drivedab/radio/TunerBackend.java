package com.archimede.drivedab.radio;

import java.util.Set;
/** Hardware-independent contract. Backend reports only observed values. */
public interface TunerBackend extends AutoCloseable {
    enum State { HOST_UNAVAILABLE, DISCONNECTED, PERMISSION_REQUIRED, PERMISSION_DENIED, UNSUPPORTED, UNVERIFIED, READY, SCANNING, PLAYING, SIGNAL_LOST, ERROR }
    enum Capability { SCAN, TUNE, AUDIO, DLS, SLS, CER, SNR, STOP }
    record Snapshot(State state, String detail, Set<Capability> capabilities) {
        public Snapshot { java.util.Objects.requireNonNull(state); detail = detail == null ? "" : detail; capabilities = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(capabilities)); }
        public boolean supports(Capability capability) { return capabilities.contains(capability); }
    }
    interface Listener {
        void onState(Snapshot snapshot);
        void onStation(Station station);
        void onMetadata(RadioMetadata metadata);
        void onAudio(byte[] pcm, int sampleRate, int channels);
    }
    void start(Listener listener);
    void refresh();
    void requestPermission();
    boolean scan();
    boolean tune(Station station);
    boolean stop();
    @Override void close();
}
