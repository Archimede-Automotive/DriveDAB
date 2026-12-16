package com.archimede.drivedab.qa;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.view.accessibility.AccessibilityNodeInfo;
import android.os.ParcelFileDescriptor;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.*;

@UnstableApi
public final class G2Probe extends Instrumentation {
    private Bundle args;
    private static final String[] NAMES={"Radio 105","R101","Radio Bruno","m2o","Radio Capital","Radio Cuore"};
    @Override public void onCreate(Bundle b){super.onCreate(b);args=b==null?new Bundle():b;start();}
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String mode=args.getString("mode","engine");
            if("engine".equals(mode))engine();
            else if("network".equals(mode))network();
            else throw new AssertionError("Unknown mode");
            out.putString("stream","\nPASS G2 "+mode+" probe\n");
            finish(Activity.RESULT_OK,out);
        }catch(Throwable e){
            out.putString("stream","\nFAIL G2 probe "+e.getClass().getSimpleName()+": "+e.getMessage()+"\n");
            finish(Activity.RESULT_CANCELED,out);
        }
    }
    private void status(String text){
        Bundle b=new Bundle();b.putString("stream","\n"+text+"\n");sendStatus(1,b);
    }
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void le(DataOutputStream o,int v)throws IOException{
        o.writeByte(v);o.writeByte(v>>>8);o.writeByte(v>>>16);o.writeByte(v>>>24);
    }
    private static void shortLE(DataOutputStream o,int v)throws IOException{o.writeByte(v);o.writeByte(v>>>8);}
    private void engine()throws Exception{
        Context c=getTargetContext();
        Activity foreground=startActivitySync(new Intent().setClassName(c,"com.archimede.drivedab.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            awaitForeground(foreground,c.getPackageName());
        }catch(Exception|AssertionError e){
            runOnMainSync(()->foreground.finish());
            throw e;
        }
        File f=new File(c.getCacheDir(),"g2-test-only-pcm.wav");
        // Test-only deterministic PCM. Not bundled with any application or catalog.
        int sampleRate=16000,samples=20*sampleRate,bytes=samples*2;
        try(DataOutputStream o=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f)))){
            o.writeBytes("RIFF");le(o,36+bytes);o.writeBytes("WAVEfmt ");le(o,16);
            shortLE(o,1);shortLE(o,1);le(o,sampleRate);le(o,sampleRate*2);shortLE(o,2);shortLE(o,16);
            o.writeBytes("data");le(o,bytes);
            for(int i=0;i<samples;i++)shortLE(o,(int)(Math.sin(i*2*Math.PI*440/sampleRate)*1000));
        }
        AtomicReference<ExoPlayer> ref=new AtomicReference<>();
        AtomicReference<String> error=new AtomicReference<>();
        try{
            runOnMainSync(()->{
                ExoPlayer p=new ExoPlayer.Builder(c).build();ref.set(p);
                p.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
                p.setHandleAudioBecomingNoisy(true);
                p.addListener(new Player.Listener(){@Override public void onPlayerError(PlaybackException e){error.set(e.getErrorCodeName());}});
                p.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)));p.prepare();p.play();
            });
            awaitProgress(ref,error);
            status("PASS deterministic Media3 PCM decoding, isPlaying and position advance (not Internet)");
            runOnMainSync(()->ref.get().pause());
            long paused=position(ref);
            SystemClock.sleep(900);
            require(Math.abs(position(ref)-paused)<200,"Position advances while paused");
            runOnMainSync(()->require(!ref.get().isPlaying(),"isPlaying while paused"));
            runOnMainSync(()->ref.get().play());
            awaitProgress(ref,error);
            runOnMainSync(()->{ref.get().stop();require(!ref.get().isPlaying(),"isPlaying after stop");});
            status("PASS deterministic pause, explicit resume and stop");
        }finally{
            if(ref.get()!=null)runOnMainSync(()->ref.get().release());
            runOnMainSync(()->foreground.finish());
            if(!f.delete()&&f.exists())throw new IOException("Cannot remove test PCM");
        }
    }
    /** Read actual focused window and resumed activity, not guesses about the overlay. */
    private String focusEvidence(UiAutomation automation)throws IOException{
        StringBuilder out=new StringBuilder();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys window"))))){
            String line;while((line=reader.readLine())!=null){
                if(line.contains("mCurrentFocus=")||line.contains("mFocusedApp="))out.append(line.trim()).append(" | ");
            }
        }
        return out.toString();
    }
    private void awaitForeground(Activity activity,String packageName)throws Exception{
        waitForIdleSync();
        UiAutomation automation=getUiAutomation();
        require(automation!=null,"UiAutomation unavailable");
        long deadline=SystemClock.elapsedRealtime()+30000;
        boolean dismissed=false;
        String evidence="";
        while(SystemClock.elapsedRealtime()<deadline){
            boolean[] focused=new boolean[1];
            runOnMainSync(()->focused[0]=activity.hasWindowFocus()&&!activity.isFinishing()&&!activity.isDestroyed());
            evidence=focusEvidence(automation);
            require(!evidence.contains("Application Not Responding:")&&!evidence.contains("Application Error:"),"Unexpected error window: "+evidence);
            AccessibilityNodeInfo root=automation.getRootInActiveWindow();
            if(root!=null){
                try{
                    String owner=String.valueOf(root.getPackageName());
                    if(focused[0]&&packageName.equals(owner)&&evidence.contains(packageName)&&!evidence.contains("ImmersiveModeConfirmation")){
                        SystemClock.sleep(300);
                        boolean[] stable=new boolean[1];
                        runOnMainSync(()->stable[0]=activity.hasWindowFocus()&&!activity.isFinishing()&&!activity.isDestroyed());
                        String second=focusEvidence(automation);
                        if(stable[0]&&second.equals(evidence)){
                            status("PASS deterministic engine foreground, actual activity window focus and accessibility owner: "+evidence);
                            return;
                        }
                    }
                    // Only the known Android fullscreen education prompt is eligible.
                    if(!dismissed&&"android".equals(owner)&&evidence.contains("ImmersiveModeConfirmation")){
                        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByText("Got it");
                        List<AccessibilityNodeInfo> buttons=new ArrayList<>();
                        for(AccessibilityNodeInfo node:nodes){
                            if("android".equals(String.valueOf(node.getPackageName()))&&"Got it".equals(String.valueOf(node.getText()))&&node.isEnabled()&&node.isClickable())buttons.add(node);
                        }
                        if(buttons.size()==1){
                            require(buttons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK),"Android fullscreen confirmation click failed");
                            dismissed=true;
                            status("Dismissed confirmed Android fullscreen education in PCM setup");
                        }
                        for(AccessibilityNodeInfo node:nodes)node.recycle();
                    }
                }finally{root.recycle();}
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Deterministic engine activity not foreground for audio focus; "+evidence);
    }
    private long position(AtomicReference<ExoPlayer> p){
        long[] v=new long[1];runOnMainSync(()->v[0]=p.get().getCurrentPosition());return v[0];
    }
    private void awaitProgress(AtomicReference<ExoPlayer> p,AtomicReference<String> error){
        long deadline=SystemClock.elapsedRealtime()+15000,base=-1;
        while(SystemClock.elapsedRealtime()<deadline){
            require(error.get()==null,"Media3 error "+error.get());
            boolean[] playing=new boolean[1];long[] pos=new long[1];
            runOnMainSync(()->{playing[0]=p.get().isPlaying();pos[0]=p.get().getCurrentPosition();});
            if(playing[0]){if(base<0)base=pos[0];else if(pos[0]-base>=400)return;}
            else base=-1;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Media3 did not sustain playback with advancing position");
    }
    private void network()throws Exception{
        Context c=getTargetContext();
        ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network active=cm==null?null:cm.getActiveNetwork();
        NetworkCapabilities cap=active==null?null:cm.getNetworkCapabilities(active);
        status("EMULATOR network active="+(active!=null)+" internet="+(cap!=null&&cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))+" validated="+(cap!=null&&cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)));
        JSONArray catalog;
        try(InputStream in=c.getAssets().open("internet-curated.json")){
            ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)o.write(b,0,n);
            catalog=new JSONArray(o.toString("UTF-8"));
        }
        int tested=0,reachable=0;
        for(String name:NAMES)for(int i=0;i<catalog.length();i++){
            JSONObject row=catalog.getJSONObject(i);
            if(!name.equals(row.getString("name")))continue;
            String address=row.getString("stream");URI u=URI.create(address);
            if(!"https".equalsIgnoreCase(u.getScheme()))throw new AssertionError("Non-HTTPS curated stream");
            tested++;
            try{
                InetAddress[] dns=InetAddress.getAllByName(u.getHost());
                status("EMULATOR DNS "+name+" "+u.getHost()+" addresses="+dns.length);
            }catch(Exception e){status("EMULATOR DNS FAIL "+name+" "+e.getClass().getSimpleName());break;}
            DefaultHttpDataSource source=new DefaultHttpDataSource.Factory().setUserAgent("DriveRadio/0.2.1").setAllowCrossProtocolRedirects(false).setConnectTimeoutMs(8000).setReadTimeoutMs(12000).createDataSource();
            try{
                source.open(new DataSpec.Builder().setUri(address).build());
                int bytes=source.read(new byte[4096],0,4096);
                status("EMULATOR Media3 HTTP "+name+" status="+source.getResponseCode()+" bytes="+bytes);
                if(bytes>0)reachable++;
            }catch(Exception e){
                String code=e instanceof DefaultHttpDataSource.InvalidResponseCodeException?" HTTP "+((DefaultHttpDataSource.InvalidResponseCodeException)e).responseCode:"";
                status("EMULATOR Media3 HTTP FAIL "+name+" "+e.getClass().getSimpleName()+code+" cause="+(e.getCause()==null?"none":e.getCause().getClass().getSimpleName()));
            }finally{try{source.close();}catch(IOException ignored){}}
            break;
        }
        status("EMULATOR reachability "+reachable+"/"+tested+" (HTTP bytes, not playback)");
        require(tested==NAMES.length,"Missing real curated endpoints");
        require(reachable>0,"No curated stream bytes received by emulator Media3");
    }
}
