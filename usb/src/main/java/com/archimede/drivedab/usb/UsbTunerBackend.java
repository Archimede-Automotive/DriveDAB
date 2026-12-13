package com.archimede.drivedab.usb;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.usb.*;
import android.os.Build;
import com.archimede.drivedab.radio.*;
import java.util.*;
/** USB discovery and permission only. C100 candidate never assumed compatible from VID/PID. */
public final class UsbTunerBackend implements TunerBackend {
    private final Context context;
    private final UsbManager manager;
    private final String permissionAction;
    private Listener listener;
    private boolean registered;
    private String deniedDevice;
    private String requestedDevice;
    private String selectedDevice;
    public UsbTunerBackend(Context context){this.context=context.getApplicationContext();manager=(UsbManager)this.context.getSystemService(Context.USB_SERVICE);permissionAction=this.context.getPackageName()+".USB_PERMISSION";}
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(permissionAction.equals(i.getAction())){
                if(requestedDevice!=null){
                    UsbDevice d=manager.getDeviceList().get(requestedDevice);
                    if(d!=null)deniedDevice=manager.hasPermission(d)?null:requestedDevice;
                    requestedDevice=null;
                }
            } else if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction())){
                if(deniedDevice!=null&&!manager.getDeviceList().containsKey(deniedDevice))deniedDevice=null;
                if(requestedDevice!=null&&!manager.getDeviceList().containsKey(requestedDevice))requestedDevice=null;
            }
            refresh();
        }
    };
    @Override public void start(Listener l){
        if(registered)throw new IllegalStateException("Already started");listener=l;
        IntentFilter filter=new IntentFilter(permissionAction);filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);else context.registerReceiver(receiver,filter);
        registered=true;refresh();
    }
    @Override public void refresh(){
        if(listener==null)return;
        if(manager==null||!context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST)){emit(State.HOST_UNAVAILABLE,"USB Host non disponibile");return;}
        List<UsbDevice> candidates=new ArrayList<>();
        for(UsbDevice d:manager.getDeviceList().values())if(d.getVendorId()==0x16c0&&d.getProductId()==0x05dc)candidates.add(d);
        selectedDevice=null;
        if(candidates.isEmpty()){emit(State.DISCONNECTED,"Ricevitore DAB non rilevato");return;}
        if(candidates.size()!=1){emit(State.UNSUPPORTED,"Più candidati USB: identificazione necessaria");return;}
        UsbDevice d=candidates.get(0);selectedDevice=d.getDeviceName();
        if(!manager.hasPermission(d)){emit(selectedDevice.equals(deniedDevice)?State.PERMISSION_DENIED:State.PERMISSION_REQUIRED,"Candidato C100: accesso USB richiesto");return;}
        if(!hasCandidateEndpoints(d)){emit(State.UNSUPPORTED,"Descrittori USB non compatibili con il candidato C100");return;}
        emit(State.UNVERIFIED,"Candidato C100 rilevato: revisione e firmware da validare");
    }
    private static boolean hasCandidateEndpoints(UsbDevice d){
        for(int i=0;i<d.getInterfaceCount();i++){UsbInterface f=d.getInterface(i);if(f.getId()!=0)continue;boolean in=false,out=false;
            for(int j=0;j<f.getEndpointCount();j++){UsbEndpoint e=f.getEndpoint(j);if(e.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK)continue;in|=e.getAddress()==0x82;out|=e.getAddress()==0x02;}
            if(in&&out)return true;
        }return false;
    }
    private void emit(State state,String detail){if(listener!=null)listener.onState(new Snapshot(state,detail,Collections.emptySet()));}
    @Override public void requestPermission(){
        if(!registered||manager==null||selectedDevice==null||requestedDevice!=null)return;
        UsbDevice d=manager.getDeviceList().get(selectedDevice);
        if(d==null||manager.hasPermission(d)){refresh();return;}
        requestedDevice=selectedDevice;deniedDevice=null;
        Intent intent=new Intent(permissionAction).setPackage(context.getPackageName());
        PendingIntent pi=PendingIntent.getBroadcast(context,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        try{manager.requestPermission(d,pi);}catch(RuntimeException e){requestedDevice=null;emit(State.ERROR,"Richiesta USB non riuscita");}
    }
    @Override public boolean scan(){return false;}
    @Override public boolean tune(Station s){return false;}
    @Override public boolean stop(){return false;}
    @Override public void close(){if(registered){context.unregisterReceiver(receiver);registered=false;}listener=null;requestedDevice=null;selectedDevice=null;deniedDevice=null;}
}
