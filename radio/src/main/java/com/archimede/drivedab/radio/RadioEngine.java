package com.archimede.drivedab.radio;
import java.util.Objects;
import java.util.Set;
/** Called on one owner thread; USB/UI adapter dispatches events on main thread. */
public final class RadioEngine implements TunerBackend.Listener, AutoCloseable {
    private final TunerBackend backend;
    private final Catalog catalog;
    private final AudioPort audio;
    private final SessionPort session;
    private final Runnable changed;
    private TunerBackend.Snapshot state=new TunerBackend.Snapshot(TunerBackend.State.DISCONNECTED,"",java.util.Collections.emptySet());
    private RadioMetadata metadata;
    private boolean closed;
    public RadioEngine(TunerBackend backend,Catalog catalog,AudioPort audio,SessionPort session,Runnable changed) {
        this.backend=Objects.requireNonNull(backend);this.catalog=Objects.requireNonNull(catalog);this.audio=audio;this.session=session;this.changed=Objects.requireNonNull(changed);
    }
    public void start(){if(!closed)backend.start(this);}
    public void refresh(){if(!closed)backend.refresh();}
    public void requestPermission(){if(!closed && (state.state()==TunerBackend.State.PERMISSION_REQUIRED||state.state()==TunerBackend.State.PERMISSION_DENIED))backend.requestPermission();}
    public boolean scan(){return !closed&&state.supports(TunerBackend.Capability.SCAN)&&backend.scan();}
    public boolean tune(Station s){return !closed&&state.supports(TunerBackend.Capability.TUNE)&&backend.tune(s);}
    public boolean stop(){return !closed&&state.supports(TunerBackend.Capability.STOP)&&backend.stop();}
    public Catalog catalog(){return catalog;}
    public TunerBackend.Snapshot state(){return state;}
    public RadioMetadata metadata(){return metadata;}
    @Override public void onState(TunerBackend.Snapshot s){if(closed)return;state=s;if(s.state()!=TunerBackend.State.PLAYING){metadata=null;if(audio!=null)audio.stop();}publish();}
    @Override public void onStation(Station s){if(!closed&&(state.state()==TunerBackend.State.SCANNING||state.state()==TunerBackend.State.READY||state.state()==TunerBackend.State.PLAYING)&&state.supports(TunerBackend.Capability.SCAN)){catalog.observed(s);changed.run();}}
    @Override public void onMetadata(RadioMetadata m){if(!closed&&state.state()==TunerBackend.State.PLAYING){metadata=m;publish();}}
    @Override public void onAudio(byte[] p,int rate,int channels){if(!closed&&audio!=null&&state.state()==TunerBackend.State.PLAYING&&state.supports(TunerBackend.Capability.AUDIO))audio.pcm(p,rate,channels);}
    private void publish(){if(session!=null)session.update(state,metadata);changed.run();}
    @Override public void close(){if(closed)return;closed=true;backend.close();if(audio!=null)audio.stop();if(session!=null)session.close();metadata=null;state=new TunerBackend.Snapshot(TunerBackend.State.DISCONNECTED,"",java.util.Collections.emptySet());}
}
