package com.archimede.drivedab.radio;
/** Adapter seam for MediaSession, never exposes unsupported actions. */
public interface SessionPort { void update(TunerBackend.Snapshot state, RadioMetadata metadata); void close(); }
