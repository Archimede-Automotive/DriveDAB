package com.archimede.drivedab;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import com.archimede.drivedab.radio.*;
import com.archimede.drivedab.usb.UsbTunerBackend;

public final class MainActivity extends Activity {
    private RadioEngine engine;
    private LocalStore store;
    private boolean night, favoritesOnly;
    private int screen;
    private LinearLayout root, body;
    private int fg,secondary,base,metal;
    private final int red=Color.rgb(215,25,32);
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new LocalStore(this);night=store.isNight();
        if(b!=null){screen=b.getInt("screen");favoritesOnly=b.getBoolean("favorites");}
        engine=new RadioEngine(new UsbTunerBackend(this),new Catalog(store),null,null,this::render);
        render();engine.start();
    }
    @Override protected void onResume(){super.onResume();if(engine!=null)engine.refresh();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("screen",screen);b.putBoolean("favorites",favoritesOnly);}
    @Override protected void onDestroy(){if(engine!=null)engine.close();super.onDestroy();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private GradientDrawable panel(boolean selected){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{metal,base});g.setCornerRadius(dp(12));g.setStroke(dp(selected?2:1),selected?red:secondary);return g;}
    private LinearLayout card(LinearLayout parent){LinearLayout c=column();c.setPadding(dp(14),dp(12),dp(14),dp(12));c.setBackground(panel(false));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(6),0,dp(6));parent.addView(c,p);return c;}
    private void add(TextView t,LinearLayout l){l.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    private Button button(String label,boolean enabled,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(enabled?fg:secondary);b.setMinHeight(dp(56));b.setMinimumHeight(dp(56));b.setBackground(panel(false));b.setEnabled(enabled);if(enabled)b.setOnClickListener(v->action.run());return b;}
    private void weighted(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(v,p);}
    private void render(){
        if(engine==null||isFinishing())return;
        fg=night?0xfff2f2f2:0xff17191c;secondary=night?0xffa5a9ae:0xff535960;base=night?0xff141619:0xffe6e8eb;metal=night?0xff303438:0xfffafafa;
        getWindow().setStatusBarColor(base);getWindow().setNavigationBarColor(base);
        root=column();root.setBackground(new CarbonDrawable(night));root.setPadding(dp(12),dp(8),dp(12),dp(8));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets i=null;
            if(android.os.Build.VERSION.SDK_INT>=30){i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(12)+i.left,dp(8)+i.top,dp(12)+i.right,dp(8)+i.bottom);}
            return insets;
        });
        if(android.os.Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        setContentView(root);root.requestApplyInsets();
        LinearLayout header=row();TextView brand=text("///  DriveDAB",26,fg,true);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));TextView gt=text("GT",18,red,true);header.addView(gt);root.addView(header);
        TextView sub=text("DIGITAL RADIO  •  DAB / DAB+",12,secondary,true);add(sub,root);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(screen==0)player();else if(screen==1)stations();else settings();
        LinearLayout dock=row();weighted(dock,nav("Radio",0));weighted(dock,nav("Stazioni",1));weighted(dock,nav("Impostazioni",2));root.addView(dock);
    }
    private Button nav(String name,int destination){Button b=button(name,true,()->{screen=destination;render();});b.setBackground(panel(screen==destination));return b;}
    private void player(){
        TunerBackend.Snapshot s=engine.state();
        LinearLayout status=card(body);add(text("USB  •  "+stateLabel(s.state()),15,s.state()==TunerBackend.State.PLAYING?fg:red,true),status);add(text(s.detail().isEmpty()?"Ricevitore DAB non collegato":s.detail(),14,secondary,false),status);
        if(s.state()==TunerBackend.State.PERMISSION_REQUIRED||s.state()==TunerBackend.State.PERMISSION_DENIED)status.addView(button("Autorizza USB",true,engine::requestPermission));
        LinearLayout p=card(body);
        TextView logo=text("DAB+",40,secondary,true);logo.setGravity(Gravity.CENTER);logo.setContentDescription("Nessun logo stazione disponibile");p.addView(logo,new LinearLayout.LayoutParams(-1,dp(130)));
        RadioMetadata m=engine.metadata();String name="Nessuna stazione";
        if(m!=null)for(Station station:engine.catalog().stations())if(station.key().equals(m.serviceKey()))name=station.name();
        TextView station=text(name,25,fg,true);station.setGravity(Gravity.CENTER);add(station,p);
        TextView dls=text(m!=null&&m.dls()!=null?m.dls():"Metadati non disponibili",15,secondary,false);dls.setGravity(Gravity.CENTER);add(dls,p);
        LinearLayout quality=row();TextView q=text("CER  "+(m!=null&&m.cer()!=null?m.cer():"—"),14,secondary,true);weighted(quality,q);weighted(quality,text("SNR  "+(m!=null&&m.snrDb()!=null?m.snrDb()+" dB":"—"),14,secondary,true));weighted(quality,text("kbit/s  "+(m!=null&&m.bitrateKbps()!=null?m.bitrateKbps():"—"),14,secondary,true));p.addView(quality);
        LinearLayout controls=row();weighted(controls,button("⏮",false,()->{}));weighted(controls,button("■ Stop",s.supports(TunerBackend.Capability.STOP),engine::stop));weighted(controls,button("⏭",false,()->{}));p.addView(controls);
        LinearLayout presets=card(body);add(text("PREFERITI",17,fg,true),presets);
        java.util.List<Station> fav=engine.catalog().favorites();
        if(fav.isEmpty())add(text("Nessun preferito salvato",15,secondary,false),presets);
        else for(int i=0;i<fav.size();i+=2){LinearLayout line=row();for(int j=i;j<Math.min(i+2,fav.size());j++){Station stationItem=fav.get(j);weighted(line,button(stationItem.name(),s.supports(TunerBackend.Capability.TUNE),()->engine.tune(stationItem)));}presets.addView(line);}
        presets.addView(button("Elenco stazioni",true,()->{screen=1;favoritesOnly=false;render();}));
    }
    private void stations(){
        LinearLayout c=card(body);add(text("STAZIONI E PREFERITI",20,fg,true),c);
        LinearLayout tabs=row();Button all=button("Tutte",true,()->{favoritesOnly=false;render();});all.setBackground(panel(!favoritesOnly));Button fav=button("Preferiti",true,()->{favoritesOnly=true;render();});fav.setBackground(panel(favoritesOnly));weighted(tabs,all);weighted(tabs,fav);c.addView(tabs);
        c.addView(button("Scansione Band III",engine.state().supports(TunerBackend.Capability.SCAN),engine::scan));
        java.util.List<Station> list=favoritesOnly?engine.catalog().favorites():engine.catalog().stations();add(text(list.size()+" stazioni salvate • archivio locale",14,secondary,false),c);
        if(list.isEmpty())add(text("Nessuna stazione salvata. Collega un ricevitore compatibile.",16,secondary,false),c);
        for(Station station:list){LinearLayout line=row();Button tune=button(station.name()+"\n"+station.ensemble(),engine.state().supports(TunerBackend.Capability.TUNE),()->engine.tune(station));line.addView(tune,new LinearLayout.LayoutParams(0,-2,1));Button heart=button(engine.catalog().isFavorite(station.key())?"♥":"♡",true,()->{engine.catalog().toggleFavorite(station.key());render();});heart.setContentDescription("Modifica preferito "+station.name());line.addView(heart,new LinearLayout.LayoutParams(dp(64),dp(64)));c.addView(line);}
    }
    private void settings(){
        LinearLayout c=card(body);add(text("IMPOSTAZIONI",20,fg,true),c);c.addView(button(night?"Modalità diurna":"Modalità notturna",true,()->{night=!night;store.setNight(night);render();}));add(text("Hardware: "+stateLabel(engine.state().state()),16,fg,true),c);add(text(engine.state().detail(),14,secondary,false),c);c.addView(button("Aggiorna stato USB",true,engine::refresh));if(engine.state().state()==TunerBackend.State.PERMISSION_REQUIRED||engine.state().state()==TunerBackend.State.PERMISSION_DENIED)c.addView(button("Autorizza USB",true,engine::requestPermission));add(text("Offline • 0.1.0-dev",13,secondary,false),c);
    }
    private String stateLabel(TunerBackend.State s){switch(s){case HOST_UNAVAILABLE:return "Host assente";case DISCONNECTED:return "Non collegato";case PERMISSION_REQUIRED:return "Permesso richiesto";case PERMISSION_DENIED:return "Permesso negato";case UNSUPPORTED:return "Non supportato";case UNVERIFIED:return "Da verificare";case READY:return "Pronto";case SCANNING:return "Scansione";case PLAYING:return "In riproduzione";case SIGNAL_LOST:return "Segnale perso";default:return "Errore";}}
    private static final class CarbonDrawable extends Drawable {
        private final Paint p=new Paint();private final BitmapShader shader;
        CarbonDrawable(boolean night){int a=night?0xff17191b:0xffd5d8db,b=night?0xff202327:0xffe1e3e5;Bitmap tile=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888);for(int y=0;y<8;y++)for(int x=0;x<8;x++)tile.setPixel(x,y,((x/4+y/4)%2==0)?a:b);shader=new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);p.setShader(shader);}
        @Override public void draw(Canvas c){c.drawRect(getBounds(),p);}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
