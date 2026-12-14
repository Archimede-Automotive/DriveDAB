package com.archimede.drivedab;
import android.content.Context;
import android.net.*;
import android.os.*;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import com.archimede.drivedab.radio.sources.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;

/** Activity-scoped native Internet engine. All ExoPlayer operations run on its main looper.
 * An activation lease owns at most one player; release invalidates every retry/callback.
 */
@androidx.annotation.OptIn(markerClass=UnstableApi.class)
final class InternetAdapter implements SourceAdapter {
    private static final Set<Capability> CAPS=Collections.unmodifiableSet(EnumSet.of(Capability.PLAY,Capability.PAUSE,Capability.STOP,Capability.TUNE,Capability.PREVIOUS,Capability.NEXT,Capability.METADATA));
    private final Context context;private final InternetLibrary library;private final Handler main=new Handler(Looper.getMainLooper());
    private Consumer<Report> sink;private ExoPlayer player;private Entry current;
    private List<String> urls=Collections.emptyList();
    private long generation;private int urlIndex,retries;private boolean active,intent,closedRetry;
    private Playback state=Playback.IDLE;private String detail="Pronta — riproduzione manuale";
    private SourceModel.Error error=SourceModel.Error.NONE;
    private Runnable retry;
    private ConnectivityManager manager;private ConnectivityManager.NetworkCallback network;
    InternetAdapter(Context c,InternetLibrary l){context=c.getApplicationContext();library=l;}
    public Id id(){return Id.INTERNET_RADIO;}
    private <T> CompletionStage<T> onMain(Callable<T> action){
        CompletableFuture<T> result=new CompletableFuture<>();
        Runnable task=()->{try{result.complete(action.call());}catch(Exception e){result.completeExceptionally(e);}};
        if(Looper.myLooper()==main.getLooper())task.run();else main.post(task);return result;
    }
    public CompletionStage<Report> activate(long epoch,Consumer<Report> events){return onMain(()->{
        if(active)throw new IllegalStateException("Internet already active");
        active=true;sink=events;generation++;intent=false;closedRetry=false;current=library.selected();state=Playback.IDLE;detail="Pronta — riproduzione manuale";error=SourceModel.Error.NONE;
        registerNetwork();return report();
    });}
    public CompletionStage<Boolean> release(){return onMain(()->{
        active=false;sink=null;intent=false;generation++;cancelRetry();unregisterNetwork();dispose();
        current=null;state=Playback.IDLE;return true;
    });}
    private Set<Capability> caps(){
        EnumSet<Capability> set=EnumSet.copyOf(CAPS);
        if(current==null||InternetPolicy.streams(current).isEmpty())set.remove(Capability.PLAY);
        if(!intent&&player==null){set.remove(Capability.PAUSE);set.remove(Capability.STOP);}
        if(current==null||InternetPolicy.adjacent(library.state(),current.id(),-1,library.queue())==null)set.remove(Capability.PREVIOUS);
        if(current==null||InternetPolicy.adjacent(library.state(),current.id(),1,library.queue())==null)set.remove(Capability.NEXT);
        return set;
    }
    private Report report(){
        SourceModel.Metadata metadata=null;
        if(current!=null){
            String name=InternetLibrary.field(current,"name"),title=null,artist=null;
            if(player!=null){MediaMetadata m=player.getMediaMetadata();title=m.title==null?null:m.title.toString();artist=m.artist==null?null:m.artist.toString();}
            String subtitle=artist==null||artist.isEmpty()?title:artist+(title==null||title.isEmpty()?"":" — "+title);
            String logo=InternetLibrary.field(current,"favicon");
            metadata=new SourceModel.Metadata(current.id(),name,subtitle,"true".equals(library.setting("remote_logos","false"))&&InternetPolicy.valid(logo)?logo:null,null,null,null,null);
        }
        return new Report(Availability.READY,state,caps(),metadata,error,detail);
    }
    private void emit(){if(active&&sink!=null)sink.accept(report());}
    private void cancelRetry(){if(retry!=null){main.removeCallbacks(retry);retry=null;}}
    private void dispose(){ExoPlayer old=player;player=null;if(old!=null)old.release();}
    private void silence(Playback next,String message){
        intent=false;generation++;cancelRetry();dispose();state=next;detail=message;error=SourceModel.Error.NONE;emit();
    }
    private boolean choose(Entry entry){
        if(entry==null||InternetPolicy.streams(entry).isEmpty())return false;
        silence(Playback.IDLE,"Selezione senza avvio");current=entry;
        library.select(entry.id(),library.queue());emit();return true;
    }
    public CompletionStage<Boolean> command(Command c){return onMain(()->{
        if(!active)return false;
        switch(c.action()){
            case TUNE:return c.mediaId()!=null&&choose(library.state().entries().get(c.mediaId()));
            case PLAY:
                if(c.mediaId()!=null&&(current==null||!current.id().equals(c.mediaId()))&&!choose(library.state().entries().get(c.mediaId())))return false;
                if(current==null||InternetPolicy.streams(current).isEmpty())return false;
                if(intent&&player!=null)return true;
                urls=InternetPolicy.streams(current);urlIndex=0;retries=0;intent=true;closedRetry=false;generation++;
                library.remember(current.id());open(generation);return true;
            case PAUSE:silence(Playback.PAUSED,"In pausa — ripresa live manuale");return true;
            case STOP:silence(Playback.STOPPED,"Arrestata");return true;
            case PREVIOUS:case NEXT:
                if(current==null)return false;
                Entry next=InternetPolicy.adjacent(library.state(),current.id(),c.action()==Action.NEXT?1:-1,library.queue());
                if(next==null||InternetPolicy.streams(next).isEmpty())return false;
                boolean resume=intent;if(!choose(next))return false;
                if(resume){urls=InternetPolicy.streams(current);urlIndex=0;retries=0;intent=true;closedRetry=false;generation++;library.remember(current.id());open(generation);}
                return true;
            default:return false;
        }
    });}
    private void open(long token){
        if(!active||!intent||generation!=token)return;
        cancelRetry();dispose();state=Playback.BUFFERING;detail="Connessione allo stream";error=SourceModel.Error.NONE;emit();
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent("DriveRadio/0.2.1").setAllowCrossProtocolRedirects(false).setConnectTimeoutMs(8000).setReadTimeoutMs(12000);
        ExoPlayer next=new ExoPlayer.Builder(context).setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
        player=next;
        next.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        next.setHandleAudioBecomingNoisy(true);
        next.addListener(new Player.Listener(){
            private boolean owns(){return active&&generation==token&&player==next;}
            @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
                if(!owns())return;
                if(!ready&&(reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS||reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)){
                    // Permanent interruption or route removal never triggers retry/autoplay.
                    main.post(()->{if(owns())silence(Playback.PAUSED,"Interruzione audio — ripresa manuale");});
                }
            }
            @Override public void onEvents(Player observed,Player.Events events){
                if(!owns()||!intent||retry!=null)return;
                if(next.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE){state=Playback.PAUSED;detail="Audio focus sospeso";}
                else if(next.isPlaying()){state=Playback.PLAYING;detail="In riproduzione";retries=0;error=SourceModel.Error.NONE;}
                else if(next.getPlaybackState()==Player.STATE_BUFFERING){state=Playback.BUFFERING;detail="Buffering";}
                else if(next.getPlaybackState()==Player.STATE_ENDED){schedule(token,"Stream terminato",false);return;}
                else if(next.getPlaybackState()==Player.STATE_READY){state=Playback.PAUSED;detail="Stream pronto";}
                emit();
            }
            @Override public void onPlayerError(PlaybackException ex){
                if(!owns()||!intent)return;
                if(next.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE){main.post(()->{if(owns())silence(Playback.PAUSED,"Audio focus non disponibile");});return;}
                schedule(token,"Stream indisponibile ("+ex.getErrorCodeName()+")",true);
            }
        });
        String url=urls.get(urlIndex);
        next.setMediaItem(new MediaItem.Builder().setUri(url).setMediaId(current.id().external()).build());
        next.prepare();next.play();
    }
    private void schedule(long token,String why,boolean fallback){
        if(!active||!intent||generation!=token||retry!=null)return;
        if(fallback&&urlIndex+1<urls.size())urlIndex++;else if(++retries>6){
            intent=false;closedRetry=true;state=Playback.ERROR;detail=why+" — riprovare manualmente";error=SourceModel.Error.ADAPTER_FAILURE;
            main.post(()->{if(active&&generation==token&&!intent){dispose();emit();}});emit();return;
        }
        state=Playback.ERROR;detail=why+" — riconnessione";error=SourceModel.Error.ADAPTER_FAILURE;emit();
        retry=()->{
            retry=null;if(active&&intent&&generation==token&&!closedRetry){
                if(player!=null&&player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE){silence(Playback.PAUSED,"Focus audio sospeso");return;}
                open(token);
            }
        };
        main.postDelayed(retry,Math.min(30000L,1000L<<Math.min(retries,5)));
    }
    private void registerNetwork(){
        manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(manager==null)return;
        network=new ConnectivityManager.NetworkCallback(){@Override public void onAvailable(Network n){main.post(()->{
            if(active&&intent&&!closedRetry&&retry!=null){Runnable r=retry;main.removeCallbacks(r);main.post(r);}
        });}};
        try{manager.registerDefaultNetworkCallback(network);}catch(RuntimeException e){network=null;}
    }
    private void unregisterNetwork(){if(manager!=null&&network!=null)try{manager.unregisterNetworkCallback(network);}catch(RuntimeException ignored){}network=null;manager=null;}
}
