package com.archimede.drivedab;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import com.archimede.drivedab.radio.*;
import com.archimede.drivedab.usb.UsbTunerBackend;
import java.util.*;

public final class MainActivity extends Activity {
    private RadioEngine engine;
    private LocalStore store;
    private boolean night, favoritesOnly, descending;
    private int screen;
    private String query="";
    private LinearLayout root, body, stationRows;
    private int fg,secondary,base,metal,edge;
    private final int red=0xffd71920;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new LocalStore(this);night=store.isNight();
        if(b!=null){screen=b.getInt("screen");favoritesOnly=b.getBoolean("favorites");descending=b.getBoolean("descending");query=b.getString("query","");}
        engine=new RadioEngine(new UsbTunerBackend(this),new Catalog(store),null,null,this::render);
        engine.start();
    }
    @Override protected void onResume(){super.onResume();if(engine!=null)engine.refresh();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("screen",screen);b.putBoolean("favorites",favoritesOnly);b.putBoolean("descending",descending);b.putString("query",query);}
    @Override protected void onDestroy(){if(engine!=null)engine.close();super.onDestroy();}
    @Override public void onBackPressed(){if(screen!=0){screen=0;render();}else super.onBackPressed();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private int scaled(float n){float w=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;return dp(Math.max(n,n*Math.min(w/288f,1.8f)));}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setFontFeatureSettings("kern");
        if(bold)t.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));return t;
    }
    private TextView centered(String s,int sp,int color,boolean bold){TextView t=text(s,sp,color,bold);t.setGravity(Gravity.CENTER);return t;}
    private GradientDrawable metal(boolean selected,boolean circle){
        int hi=night?0xff44474b:0xfff8f9fa, mid=night?0xff212326:0xffc7cbd0, low=night?0xff0a0b0c:0xffe6e8eb;
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{hi,mid,low});
        if(circle)g.setShape(GradientDrawable.OVAL);else g.setCornerRadius(dp(10));
        g.setStroke(dp(selected?2:1),selected?red:edge);return g;
    }
    private GradientDrawable inset(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{base,metal});g.setCornerRadius(dp(9));g.setStroke(dp(1),edge);return g;}
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=column();c.setPadding(dp(9),dp(8),dp(9),dp(8));c.setBackground(metal(false,false));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(4),0,dp(4));parent.addView(c,p);return c;
    }
    private void add(TextView t,LinearLayout l){l.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    private Button button(String label,boolean enabled,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(enabled?fg:secondary);b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(metal(false,false));b.setEnabled(enabled);if(enabled)b.setOnClickListener(v->action.run());return b;
    }
    private void weighted(LinearLayout line,View v){weighted(line,v,1f);}
    private void weighted(LinearLayout line,View v,float weight){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,weight);p.setMargins(dp(2),dp(3),dp(2),dp(3));line.addView(v,p);}
    private void rule(LinearLayout parent){View line=new View(this);line.setBackgroundColor(red);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(0,dp(3),0,dp(3));parent.addView(line,p);}
    private void go(int destination,boolean favorite){screen=destination;favoritesOnly=favorite;render();}
    private void render(){
        if(engine==null||isFinishing())return;
        fg=night?0xfff2f2f2:0xff17191c;secondary=night?0xffb5b8bc:0xff4a5056;base=night?0xff090b0d:0xfff0f1f3;metal=night?0xff292c30:0xffd9dce0;edge=night?0xffa4a8ac:0xff71767c;
        getWindow().setStatusBarColor(base);getWindow().setNavigationBarColor(base);
        root=column();root.setBackground(new CarbonDrawable(night));root.setPadding(dp(5),dp(3),dp(5),dp(4));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(5)+i.left,dp(3)+i.top,dp(5)+i.right,dp(4)+i.bottom);}
            return insets;
        });
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;c.setSystemBarsAppearance(night?0:mask,mask);}
        }else getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        setContentView(root);root.requestApplyInsets();
        header();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(screen==0)player();else if(screen==1)stations();else settings();
        dock();
    }
    private void header(){
        LinearLayout header=row();
        LinearLayout brand=column();LinearLayout wordmark=row();
        TextView word=text("DriveDAB",25,fg,true);word.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD_ITALIC));wordmark.addView(word);
        TextView slash=text(" ///",25,red,true);slash.setTypeface(Typeface.create("sans-serif",Typeface.BOLD_ITALIC));wordmark.addView(slash);
        brand.addView(wordmark);TextView tag=text("G T   P E R F O R M A N C E",10,fg,true);tag.setTypeface(Typeface.create("sans-serif-condensed",Typeface.ITALIC));add(tag,brand);
        brand.setMinimumHeight(dp(48));brand.setContentDescription("DriveDAB, torna al player");brand.setOnClickListener(v->go(0,false));
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView dab=centered("DAB+",14,fg,true);dab.setBackground(metal(false,false));dab.setPadding(dp(8),dp(2),dp(8),dp(2));header.addView(dab);
        root.addView(header);rule(root);
    }
    private void dock(){
        LinearLayout dock=row();dock.setBackground(metal(false,false));dock.setPadding(dp(2),dp(2),dp(2),dp(2));
        Button stations=button("☷\nElenco stazioni",true,()->go(1,false));stations.setBackground(metal(screen==1&&!favoritesOnly,false));weighted(dock,stations);
        Button favorites=button("♥\nPreferiti",true,()->go(1,true));favorites.setBackground(metal(screen==1&&favoritesOnly,false));weighted(dock,favorites);
        Button scan=button("⌁\nScansione",engine.state().supports(TunerBackend.Capability.SCAN),()->{go(1,false);engine.scan();});weighted(dock,scan);
        Button settings=button("⚙\nImpostazioni",true,()->go(2,false));settings.setBackground(metal(screen==2,false));weighted(dock,settings);
        root.addView(dock);
    }
    private void usbStatus(LinearLayout parent){
        TunerBackend.Snapshot s=engine.state();
        LinearLayout status=row();TextView t=text("USB  •  "+stateLabel(s.state()),13,fg,true);status.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView indicator=centered(s.state()==TunerBackend.State.READY||s.state()==TunerBackend.State.PLAYING?"●":"○",18,s.state()==TunerBackend.State.READY||s.state()==TunerBackend.State.PLAYING?0xff178a42:secondary,true);status.addView(indicator);
        TextView slash=text("  ///",19,red,true);status.addView(slash);parent.addView(status);
        if(!s.detail().isEmpty())add(text(s.detail(),12,secondary,false),parent);
        if(s.state()==TunerBackend.State.PERMISSION_REQUIRED||s.state()==TunerBackend.State.PERMISSION_DENIED)parent.addView(button("Autorizza USB",true,engine::requestPermission));
    }
    private Station currentStation(RadioMetadata m){if(m!=null)for(Station s:engine.catalog().stations())if(s.key().equals(m.serviceKey()))return s;return null;}
    private void player(){
        usbStatus(body);
        TunerBackend.Snapshot s=engine.state();RadioMetadata m=engine.metadata();Station current=currentStation(m);
        LinearLayout hero=card(body);LinearLayout split=row();split.setGravity(Gravity.TOP);
        LinearLayout cover=column();cover.setGravity(Gravity.CENTER);cover.setBackground(inset());
        Bitmap artwork=null;if(m!=null){byte[] slide=m.slideshow();if(slide!=null&&slide.length<=1024*1024)artwork=BitmapFactory.decodeByteArray(slide,0,slide.length);}
        if(artwork!=null){ImageView iv=new ImageView(this);iv.setImageBitmap(artwork);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setContentDescription("Immagine ricevuta via DAB");cover.addView(iv,new LinearLayout.LayoutParams(-1,-1));}
        else {add(centered("DAB+",28,secondary,true),cover);add(centered("Nessuna immagine",11,secondary,false),cover);}
        LinearLayout.LayoutParams coverParams=new LinearLayout.LayoutParams(0,scaled(116),0.43f);coverParams.setMargins(0,0,dp(8),0);split.addView(cover,coverParams);
        LinearLayout info=column();add(text(current==null?"Nessuna stazione":current.name(),22,fg,true),info);
        add(text("DAB+  |  Ensemble: "+(current==null?"—":current.ensemble()),12,secondary,false),info);
        add(text("Canale: —",14,fg,true),info);rule(info);
        add(text("In onda ora:",12,secondary,false),info);add(text(m!=null&&m.dls()!=null?m.dls():"Metadati non disponibili",15,fg,true),info);
        split.addView(info,new LinearLayout.LayoutParams(0,-2,0.57f));hero.addView(split);
        LinearLayout quality=card(body);LinearLayout meters=row();LinearLayout signal=column();add(text("Segnale",12,fg,true),signal);add(text(m!=null&&m.cer()!=null?"CER "+m.cer():"—",15,secondary,true),signal);
        LinearLayout bars=row();for(int j=0;j<7;j++){View bar=new View(this);bar.setBackgroundColor(edge);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(4+j*2),1);bp.gravity=Gravity.BOTTOM;bp.setMargins(dp(1),0,dp(1),0);bars.addView(bar,bp);}bars.setContentDescription("Indicatore grafico non calibrato, valore numerico sopra");signal.addView(bars);weighted(meters,signal);
        LinearLayout snr=column();add(text("Qualità (SNR)   "+(m!=null&&m.snrDb()!=null?m.snrDb()+" dB":"—"),12,fg,true),snr);View track=new View(this);track.setBackgroundColor(edge);snr.addView(track,new LinearLayout.LayoutParams(-1,dp(5)));weighted(meters,snr,1.4f);quality.addView(meters);
        LinearLayout data=row();weighted(data,text("Servizio:\n"+(current==null?"—":current.name()),12,fg,true));weighted(data,text("Ensemble:\n"+(current==null?"—":current.ensemble()),12,fg,true));weighted(data,text("Bitrate:\n"+(m!=null&&m.bitrateKbps()!=null?m.bitrateKbps()+" kbit/s":"—"),12,fg,true));quality.addView(data);
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);
        Button previous=button("⏮",false,()->{});previous.setContentDescription("Stazione precedente non disponibile");previous.setTextSize(24);weighted(controls,previous);
        boolean stop=s.supports(TunerBackend.Capability.STOP);Button center=button(stop?"■":"Ⅱ",stop,engine::stop);center.setContentDescription(stop?"Arresta riproduzione":"Riproduzione non disponibile");center.setTextSize(30);center.setBackground(metal(true,true));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(scaled(64),scaled(64));cp.setMargins(dp(6),dp(5),dp(6),dp(5));controls.addView(center,cp);
        Button next=button("⏭",false,()->{});next.setContentDescription("Stazione successiva non disponibile");next.setTextSize(24);weighted(controls,next);body.addView(controls);
        LinearLayout shortcuts=row();weighted(shortcuts,button("♥  Preferiti",current!=null,()->{if(engine.catalog().toggleFavorite(current.key()))render();}));weighted(shortcuts,button("⌁  Scansione",s.supports(TunerBackend.Capability.SCAN),engine::scan));body.addView(shortcuts);
        presets(body);
    }
    private void presets(LinearLayout parent){
        LinearLayout strip=card(parent);add(text("///  Preferiti",15,fg,true),strip);
        List<Station> favorites=engine.catalog().favorites();
        HorizontalScrollView horizontal=new HorizontalScrollView(this);horizontal.setHorizontalScrollBarEnabled(false);LinearLayout slots=row();
        int slotWidth=Math.max(dp(48),scaled(50));
        for(int i=0;i<Math.max(5,favorites.size());i++){
            final Station favorite=i<favorites.size()?favorites.get(i):null;
            Button slot=button(favorite==null?"—":favorite.name(),favorite!=null&&engine.state().supports(TunerBackend.Capability.TUNE),()->engine.tune(favorite));
            slot.setContentDescription(favorite==null?"Slot preferito vuoto":favorite.name());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(slotWidth,scaled(48));lp.setMargins(dp(2),dp(2),dp(2),dp(2));slots.addView(slot,lp);
        }
        horizontal.addView(slots);strip.addView(horizontal);if(favorites.isEmpty())add(text("Nessun preferito salvato",12,secondary,false),strip);
    }
    private void stations(){
        LinearLayout tabs=row();Button all=button("☷  Elenco stazioni",true,()->go(1,false));all.setBackground(metal(!favoritesOnly,false));weighted(tabs,all);Button fav=button("♥  Preferiti",true,()->go(1,true));fav.setBackground(metal(favoritesOnly,false));weighted(tabs,fav);body.addView(tabs);
        LinearLayout search=row();EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(13);input.setTextColor(fg);input.setHintTextColor(secondary);input.setHint("Cerca stazione o servizio...");input.setText(query);input.setBackground(inset());input.setPadding(dp(8),dp(6),dp(8),dp(6));input.setMinimumHeight(dp(48));search.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        Button scan=button("⌁ Scansione",engine.state().supports(TunerBackend.Capability.SCAN),engine::scan);search.addView(scan);body.addView(search);
        LinearLayout metrics=card(body);add(text("Ensemble: —   |   Canale: —   |   Segnale: —",12,fg,true),metrics);
        add(text("Archivio locale • "+engine.catalog().stations().size()+" stazioni salvate",12,secondary,false),metrics);
        LinearLayout filter=row();weighted(filter,button(favoritesOnly?"Preferiti":"Tutti",true,()->go(1,!favoritesOnly)));weighted(filter,button(descending?"Ordine: Z-A":"Ordine: A-Z",true,()->{descending=!descending;render();}));body.addView(filter);
        presets(body);stationRows=column();body.addView(stationRows);fillStations();
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();fillStations();}public void afterTextChanged(Editable e){}});
    }
    private void fillStations(){
        if(stationRows==null)return;stationRows.removeAllViews();
        List<Station> list=new ArrayList<>(favoritesOnly?engine.catalog().favorites():engine.catalog().stations());
        Comparator<Station> order=Comparator.comparing(Station::name,String.CASE_INSENSITIVE_ORDER);list.sort(descending?order.reversed():order);
        String needle=query.trim().toLowerCase(Locale.ROOT);
        if(!needle.isEmpty())list.removeIf(s->!(s.name()+" "+s.ensemble()).toLowerCase(Locale.ROOT).contains(needle));
        if(list.isEmpty()){LinearLayout empty=card(stationRows);add(centered(needle.isEmpty()?"Nessuna stazione salvata":"Nessun risultato",17,fg,true),empty);add(centered(needle.isEmpty()?"Collega un ricevitore compatibile per avviare la scansione.":"Modifica la ricerca.",13,secondary,false),empty);return;}
        for(Station station:list){
            LinearLayout c=card(stationRows);LinearLayout line=row();TextView artwork=centered("DAB",14,secondary,true);artwork.setBackground(inset());line.addView(artwork,new LinearLayout.LayoutParams(dp(54),dp(48)));
            Button tune=button(station.name()+"\n"+station.ensemble(),engine.state().supports(TunerBackend.Capability.TUNE),()->{if(engine.tune(station))go(0,false);});line.addView(tune,new LinearLayout.LayoutParams(0,-2,1));
            TextView cached=text("Segnale\n—",11,secondary,false);line.addView(cached);
            Button heart=button(engine.catalog().isFavorite(station.key())?"♥":"♡",true,()->{engine.catalog().toggleFavorite(station.key());render();});heart.setTextColor(engine.catalog().isFavorite(station.key())?red:fg);heart.setContentDescription("Modifica preferito "+station.name());line.addView(heart,new LinearLayout.LayoutParams(dp(48),dp(48)));c.addView(line);
        }
    }
    private void settings(){
        LinearLayout c=card(body);add(text("IMPOSTAZIONI",20,fg,true),c);c.addView(button(night?"Modalità diurna":"Modalità notturna",true,()->{night=!night;store.setNight(night);render();}));usbStatus(c);c.addView(button("Aggiorna stato USB",true,engine::refresh));add(text("Offline • 0.1.0-dev",13,secondary,false),c);
    }
    private String stateLabel(TunerBackend.State s){switch(s){case HOST_UNAVAILABLE:return "Host assente";case DISCONNECTED:return "Non collegato";case PERMISSION_REQUIRED:return "Permesso richiesto";case PERMISSION_DENIED:return "Permesso negato";case UNSUPPORTED:return "Non supportato";case UNVERIFIED:return "Da verificare";case READY:return "Pronto";case SCANNING:return "Scansione";case PLAYING:return "In riproduzione";case SIGNAL_LOST:return "Segnale perso";default:return "Errore";}}
    private static final class CarbonDrawable extends Drawable {
        private final Paint p=new Paint();
        CarbonDrawable(boolean night){
            int a=night?0xff101214:0xffd7dade,b=night?0xff1a1d21:0xffe5e7e9,c=night?0xff24272a:0xfff1f2f3;
            Bitmap tile=Bitmap.createBitmap(12,12,Bitmap.Config.ARGB_8888);
            for(int y=0;y<12;y++)for(int x=0;x<12;x++){int diagonal=(x+y)%6;int color=diagonal==0?c:(((x-y+12)/3+(x+y)/6)%2==0?a:b);tile.setPixel(x,y,color);}
            p.setShader(new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
        }
        @Override public void draw(Canvas c){c.drawRect(getBounds(),p);}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
