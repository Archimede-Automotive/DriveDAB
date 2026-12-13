package com.archimede.drivedab.radio;
/** Future decoder/audio focus output; no output installed in development baseline. */
public interface AudioPort { void pcm(byte[] data,int sampleRate,int channels); void stop(); }
