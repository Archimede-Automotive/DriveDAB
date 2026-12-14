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
    private NightSkin nightSkin;
    private boolean nightPlayer(){return night&&screen==0;}
    private NightSkin skin(){if(nightSkin==null)nightSkin=new NightSkin(this);return nightSkin;}
    private void nightPanel(View v,String name){if(nightPlayer()){v.setBackground(skin().panel(name));v.setElevation(0);}}
    private void nightWeight(View v,float weight){if(nightPlayer()&&v.getLayoutParams() instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();p.height=-2;p.weight=weight;v.setLayoutParams(p);}}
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
    private int scaled(float n){float w=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;return dp(n*Math.max(.90f,Math.min(w/360f,1.65f)));}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setFontFeatureSettings("kern");
        if(bold)t.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));return t;
    }
    private TextView centered(String s,int sp,int color,boolean bold){TextView t=text(s,sp,color,bold);t.setGravity(Gravity.CENTER);return t;}
    private Drawable metal(boolean selected,boolean circle){
        return new GtMetal(night,selected,circle,getResources().getDisplayMetrics().density);
    }
    private void glyph(Button b,String label,String kind,boolean top,int size,boolean accent){
        b.setText(label);b.setContentDescription(label.isEmpty()?b.getContentDescription():label);
        Drawable g=nightPlayer()?skin().playbackGlyph(kind,b.isEnabled()):null;
        if(g==null)g=new GtGlyph(kind,b.isEnabled()?(accent?0xffef1722:fg):secondary);
        g.setBounds(0,0,dp(size),dp(size));
        if(top)b.setCompoundDrawables(null,g,null,null);else if(label.isEmpty())b.setCompoundDrawables(null,g,null,null);else b.setCompoundDrawables(g,null,null,null);
        b.setCompoundDrawablePadding(dp(3));b.setGravity(Gravity.CENTER);
    }
    private void divider(LinearLayout line){
        View v=new View(this);v.setBackgroundColor(edge);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(1),dp(34));p.setMargins(dp(2),0,dp(2),0);line.addView(v,p);
    }
    private GradientDrawable inset(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{base,metal});g.setCornerRadius(dp(9));g.setStroke(dp(1),edge);return g;}
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=column();c.setPadding(dp(12),dp(10),dp(12),dp(10));c.setElevation(dp(2));c.setBackground(metal(false,false));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(4),0,dp(4));parent.addView(c,p);return c;
    }
    private void add(TextView t,LinearLayout l){l.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    private Button button(String label,boolean enabled,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));b.setTextColor(enabled?fg:secondary);b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(metal(false,false));b.setElevation(dp(2));b.setEnabled(enabled);if(enabled)b.setOnClickListener(v->action.run());return b;
    }
    private void weighted(LinearLayout line,View v){weighted(line,v,1f);}
    private void weighted(LinearLayout line,View v,float weight){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,weight);p.setMargins(dp(2),dp(3),dp(2),dp(3));line.addView(v,p);}
    private void rule(LinearLayout parent){View line=new View(this);line.setBackgroundColor(red);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(0,dp(3),0,dp(3));parent.addView(line,p);}
    private void go(int destination,boolean favorite){screen=destination;favoritesOnly=favorite;render();}
    private void render(){
        if(engine==null||isFinishing())return;
        fg=night?0xfff2f2f2:0xff17191c;secondary=night?0xffb5b8bc:0xff4a5056;base=night?0xff090b0d:0xfff0f1f3;metal=night?0xff292c30:0xffd9dce0;edge=night?0xffa4a8ac:0xff71767c;
        final boolean immersive=night&&screen==0;
        getWindow().setStatusBarColor(base);getWindow().setNavigationBarColor(base);
        root=column();root.setBackground(immersive?skin().texture():new CarbonDrawable(night,getResources().getDisplayMetrics().density));root.setPadding(dp(5),dp(3),dp(5),dp(4));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(immersive?WindowInsets.Type.displayCutout():WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(5)+i.left,dp(3)+i.top,dp(5)+i.right,dp(4)+i.bottom);}
            return insets;
        });
        setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){if(immersive){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}else c.show(WindowInsets.Type.systemBars());int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;c.setSystemBarsAppearance(night?0:mask,mask);}
        }else getWindow().getDecorView().setSystemUiVisibility(immersive?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY):night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.requestApplyInsets();
        header();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(screen==0)player();else if(screen==1)stations();else settings();
        dock();
    }
    private void header(){
        LinearLayout header=row();
        LinearLayout brand=column();LinearLayout wordmark=row();
        TextView word=text("DriveDAB",30,fg,true);word.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));wordmark.addView(word);
        TextView slash=text(" ///",30,red,true);slash.setTypeface(Typeface.create("sans-serif",Typeface.BOLD_ITALIC));wordmark.addView(slash);
        brand.addView(wordmark);TextView tag=text("GT PERFORMANCE",12,fg,true);tag.setLetterSpacing(.15f);tag.setTypeface(Typeface.create("sans-serif-condensed",Typeface.ITALIC));add(tag,brand);
        brand.setMinimumHeight(dp(48));brand.setContentDescription("DriveDAB, torna al player");brand.setOnClickListener(v->go(0,false));
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));header.setBackground(metal(false,false));header.setPadding(dp(12),dp(4),dp(9),dp(4));
        TextView dab=centered("DAB+",14,fg,true);dab.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));dab.setBackground(metal(false,false));dab.setPadding(dp(8),dp(2),dp(8),dp(2));header.addView(dab);
        if(nightPlayer()){nightPanel(header,"header-shell");dab.setBackgroundColor(Color.TRANSPARENT);word.setTextSize(24);slash.setTextSize(24);tag.setTextSize(10);header.setMinimumHeight(scaled(55));header.setPadding(dp(10),dp(3),dp(8),dp(3));}
        root.addView(header);rule(root);
    }
    private void dock(){
        LinearLayout dock=row();dock.setBackground(metal(false,false));dock.setPadding(dp(2),dp(2),dp(2),dp(2));
        Button stations=button("Elenco stazioni",true,()->go(1,false));glyph(stations,"Elenco stazioni","list",true,24,false);stations.setBackground(metal(screen==1&&!favoritesOnly,false));weighted(dock,stations);divider(dock);
        Button favorites=button("Preferiti",true,()->go(1,true));glyph(favorites,"Preferiti","heart",true,24,true);favorites.setBackground(metal(screen==1&&favoritesOnly,false));weighted(dock,favorites);divider(dock);
        Button scan=button("Scansione",engine.state().supports(TunerBackend.Capability.SCAN),()->{go(1,false);engine.scan();});glyph(scan,"Scansione","antenna",true,24,false);weighted(dock,scan);divider(dock);
        Button settings=button("Impostazioni",true,()->go(2,false));glyph(settings,"Impostazioni","gear",true,24,false);settings.setBackground(metal(screen==2,false));weighted(dock,settings);
        for(Button item:new Button[]{stations,favorites,scan,settings}){item.setMinHeight(scaled(night&&screen==0?52:64));item.setTextSize(12);item.setPadding(dp(1),dp(4),dp(1),dp(4));}
        if(nightPlayer()){nightPanel(dock,"dock-shell");dock.setPadding(dp(4),dp(3),dp(4),dp(3));for(Button item:new Button[]{stations,favorites,scan,settings}){item.setBackground(skin().transparentControl());item.setElevation(0);item.setPadding(dp(1),dp(4),dp(1),dp(4));}}
        root.addView(dock);
    }
    private void usbStatus(LinearLayout parent){
        TunerBackend.Snapshot s=engine.state();
        LinearLayout status=row();TextView t=text("USB  •  "+stateLabel(s.state()),13,fg,true);status.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView indicator=centered(s.state()==TunerBackend.State.READY||s.state()==TunerBackend.State.PLAYING?"●":"○",18,s.state()==TunerBackend.State.READY||s.state()==TunerBackend.State.PLAYING?0xff178a42:secondary,true);status.addView(indicator);
        TextView slash=text("  ///",19,red,true);status.addView(slash);parent.addView(status);
        if(!s.detail().isEmpty()){TextView detail=text(s.detail(),night&&screen==0?11:12,secondary,false);if(night&&screen==0){detail.setMaxLines(2);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);}add(detail,parent);}
        if(s.state()==TunerBackend.State.PERMISSION_REQUIRED||s.state()==TunerBackend.State.PERMISSION_DENIED)parent.addView(button("Autorizza USB",true,engine::requestPermission));
    }
    private Station currentStation(RadioMetadata m){if(m!=null)for(Station s:engine.catalog().stations())if(s.key().equals(m.serviceKey()))return s;return null;}
    private void player(){
        final boolean compact=night;
        if(compact){body.setPadding(0,0,0,0);}
        usbStatus(body);
        TunerBackend.Snapshot s=engine.state();RadioMetadata m=engine.metadata();Station current=currentStation(m);
        LinearLayout hero=card(body);if(compact){nightPanel(hero,"hero-shell");hero.setGravity(Gravity.CENTER_VERTICAL);hero.setPadding(dp(6),dp(4),dp(6),dp(4));LinearLayout.LayoutParams hp=(LinearLayout.LayoutParams)hero.getLayoutParams();hp.setMargins(0,dp(2),0,dp(2));hero.setLayoutParams(hp);}LinearLayout split=row();split.setGravity(Gravity.TOP);
        LinearLayout cover=column();cover.setGravity(Gravity.CENTER);cover.setBackground(metal(false,false));if(compact)nightPanel(cover,"cover-shell");cover.setPadding(dp(3),dp(3),dp(3),dp(3));
        Bitmap artwork=null;if(m!=null){byte[] slide=m.slideshow();if(slide!=null&&slide.length<=1024*1024)artwork=BitmapFactory.decodeByteArray(slide,0,slide.length);}
        if(artwork!=null){ImageView iv=new ImageView(this);iv.setImageBitmap(artwork);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setContentDescription("Immagine ricevuta via DAB");cover.addView(iv,new LinearLayout.LayoutParams(-1,-1));}
        else {add(centered("DAB+",28,secondary,true),cover);add(centered("Nessuna immagine",11,secondary,false),cover);}
        int coverHeight=compact?Math.max(dp(112),Math.min(Math.round((getResources().getDisplayMetrics().widthPixels-dp(42))*.48f),Math.round(getResources().getDisplayMetrics().heightPixels*.24f))):scaled(142);
        LinearLayout.LayoutParams coverParams=new LinearLayout.LayoutParams(0,coverHeight,compact?0.48f:0.43f);coverParams.setMargins(0,0,dp(8),0);split.addView(cover,coverParams);
        LinearLayout info=column();add(text(current==null?"Nessuna stazione":current.name(),compact?20:24,fg,true),info);
        add(text("DAB+  |  Ensemble: "+(current==null?"—":current.ensemble()),12,secondary,false),info);
        add(text("Canale: —",14,fg,true),info);rule(info);
        add(text("In onda ora:",12,secondary,false),info);add(text(m!=null&&m.dls()!=null?m.dls():"Metadati non disponibili",15,fg,true),info);
        if(compact){for(int i=0;i<info.getChildCount();i++){View v=info.getChildAt(i);if(v instanceof TextView){TextView t=(TextView)v;t.setIncludeFontPadding(false);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);}}}
        split.addView(info,new LinearLayout.LayoutParams(0,-2,compact?0.52f:0.57f));hero.addView(split);if(compact)nightWeight(hero,4f);
        LinearLayout quality=card(body);if(compact){nightPanel(quality,"telemetry-shell");quality.setGravity(Gravity.CENTER_VERTICAL);quality.setPadding(dp(6),dp(3),dp(6),dp(3));LinearLayout.LayoutParams qp=(LinearLayout.LayoutParams)quality.getLayoutParams();qp.setMargins(0,dp(2),0,dp(2));quality.setLayoutParams(qp);}LinearLayout meters=row();LinearLayout signal=column();add(text("Segnale",12,fg,true),signal);add(text(m!=null&&m.cer()!=null?"CER "+m.cer():"—",15,secondary,true),signal);
        LinearLayout bars=row();for(int j=0;j<7;j++){View bar=new View(this);bar.setBackgroundColor(edge);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(4+j*2),1);bp.gravity=Gravity.BOTTOM;bp.setMargins(dp(1),0,dp(1),0);bars.addView(bar,bp);}bars.setContentDescription("Scala inattiva; nessun livello calibrato disponibile");signal.addView(bars);weighted(meters,signal);divider(meters);
        LinearLayout snr=column();add(text("Qualità (SNR)   "+(m!=null&&m.snrDb()!=null?m.snrDb()+" dB":"—"),12,fg,true),snr);View track=new View(this);track.setBackgroundColor(edge);snr.addView(track,new LinearLayout.LayoutParams(-1,dp(5)));weighted(meters,snr,1.4f);quality.addView(meters);rule(quality);
        LinearLayout data=row();weighted(data,text("Servizio:\n"+(current==null?"—":current.name()),12,fg,true));weighted(data,text("Ensemble:\n"+(current==null?"—":current.ensemble()),12,fg,true));weighted(data,text("Bitrate:\n"+(m!=null&&m.bitrateKbps()!=null?m.bitrateKbps()+" kbit/s":"—"),12,fg,true));quality.addView(data);if(compact){for(LinearLayout line:new LinearLayout[]{meters,data}){for(int i=0;i<line.getChildCount();i++){View v=line.getChildAt(i);if(v.getLayoutParams() instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();p.topMargin=0;p.bottomMargin=0;v.setLayoutParams(p);}}}}
        if(compact)nightWeight(quality,2f);
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);
        Button previous=button("",false,()->{});previous.setContentDescription("Stazione precedente non disponibile");glyph(previous,"","previous",true,32,false);previous.setMinHeight(scaled(compact?48:54));if(compact){nightPanel(previous,"playback-left-shell");previous.setPadding(dp(4),dp(4),dp(4),dp(4));}weighted(controls,previous);
        boolean stop=s.supports(TunerBackend.Capability.STOP);Button center=button("",stop,engine::stop);center.setContentDescription(stop?"Arresta riproduzione":"Riproduzione non disponibile");glyph(center,"",stop?"stop":"play",true,36,false);center.setBackground(metal(true,true));if(compact){nightPanel(center,"playback-center-ring");center.setPadding(dp(4),dp(4),dp(4),dp(4));}
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(scaled(compact?64:84),scaled(compact?64:84));cp.setMargins(dp(6),dp(compact?1:5),dp(6),dp(compact?1:5));controls.addView(center,cp);
        Button next=button("",false,()->{});next.setContentDescription("Stazione successiva non disponibile");glyph(next,"","next",true,32,false);next.setMinHeight(scaled(compact?48:54));if(compact){nightPanel(next,"playback-right-shell");next.setPadding(dp(4),dp(4),dp(4),dp(4));}weighted(controls,next);body.addView(controls);if(compact)nightWeight(controls,1.5f);
        LinearLayout shortcuts=row();Button heart=button("Preferiti",compact||current!=null,()->{if(current!=null){if(engine.catalog().toggleFavorite(current.key()))render();}else if(compact)go(1,true);});glyph(heart,"Preferiti","heart",false,23,true);weighted(shortcuts,heart);Button scan=button("Scansione",s.supports(TunerBackend.Capability.SCAN),engine::scan);glyph(scan,"Scansione","antenna",false,23,false);weighted(shortcuts,scan);if(compact){nightPanel(shortcuts,"actions-shell");shortcuts.setPadding(dp(3),dp(1),dp(3),dp(1));for(Button item:new Button[]{heart,scan}){item.setBackground(skin().transparentControl());item.setElevation(0);item.setPadding(dp(4),dp(3),dp(4),dp(3));}}body.addView(shortcuts);if(compact)nightWeight(shortcuts,.6f);
        if(compact)nightPlayerPresets(root);else presets(body);
    }
    private void nightPlayerPresets(LinearLayout parent){
        LinearLayout strip=card(parent);strip.setBackgroundColor(Color.TRANSPARENT);strip.setElevation(0);strip.setPadding(dp(6),dp(3),dp(6),dp(3));
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)strip.getLayoutParams();p.setMargins(0,dp(2),0,dp(2));strip.setLayoutParams(p);
        add(text("///  Preferiti",15,fg,true),strip);
        List<Station> favorites=engine.catalog().favorites();LinearLayout slots=row();
        for(int i=0;i<5;i++){
            final Station favorite=i<favorites.size()?favorites.get(i):null;
            Button slot=button(favorite==null?"—":favorite.name(),favorite!=null&&engine.state().supports(TunerBackend.Capability.TUNE),()->engine.tune(favorite));
            slot.setContentDescription(favorite==null?"Slot preferito vuoto "+(i+1):favorite.name());
            nightPanel(slot,"favorite-"+(i+1)+"-shell");slot.setTextSize(11);slot.setMaxLines(2);slot.setEllipsize(android.text.TextUtils.TruncateAt.END);slot.setPadding(dp(3),dp(3),dp(3),dp(3));
            int slotHeight=Math.max(dp(48),Math.min(scaled(60),Math.round(getResources().getDisplayMetrics().heightPixels*.095f)));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,slotHeight,1);lp.setMargins(dp(1),0,dp(1),0);slots.addView(slot,lp);
        }
        strip.addView(slots);
    }
    private void presets(LinearLayout parent){
        LinearLayout strip=card(parent);add(text("///  Preferiti",15,fg,true),strip);
        List<Station> favorites=engine.catalog().favorites();
        HorizontalScrollView horizontal=new HorizontalScrollView(this);horizontal.setHorizontalScrollBarEnabled(false);LinearLayout slots=row();
        int slotWidth=Math.max(dp(48),(getResources().getDisplayMetrics().widthPixels-dp(58))/5);
        for(int i=0;i<Math.max(5,favorites.size());i++){
            final Station favorite=i<favorites.size()?favorites.get(i):null;
            Button slot=button(favorite==null?"—":favorite.name(),favorite!=null&&engine.state().supports(TunerBackend.Capability.TUNE),()->engine.tune(favorite));
            slot.setContentDescription(favorite==null?"Slot preferito vuoto":favorite.name());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(slotWidth,Math.max(dp(48),scaled(57)));lp.setMargins(dp(2),dp(2),dp(2),dp(2));slots.addView(slot,lp);
        }
        horizontal.addView(slots);strip.addView(horizontal);if(favorites.isEmpty())add(text("Nessun preferito salvato",12,secondary,false),strip);
    }
    private void stations(){
        LinearLayout tabs=row();Button all=button("Elenco stazioni",true,()->go(1,false));glyph(all,"Elenco stazioni","list",false,20,false);all.setBackground(metal(!favoritesOnly,false));weighted(tabs,all);Button fav=button("Preferiti",true,()->go(1,true));glyph(fav,"Preferiti","heart",false,20,true);fav.setBackground(metal(favoritesOnly,false));weighted(tabs,fav);body.addView(tabs);
        LinearLayout search=row();EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(13);input.setTextColor(fg);input.setHintTextColor(secondary);input.setHint("Cerca stazione o servizio...");input.setText(query);input.setBackground(inset());input.setPadding(dp(8),dp(6),dp(8),dp(6));input.setMinimumHeight(dp(48));search.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        Button scan=button("Scansione",engine.state().supports(TunerBackend.Capability.SCAN),engine::scan);glyph(scan,"Scansione","antenna",false,20,false);search.addView(scan);body.addView(search);
        LinearLayout metrics=card(body);add(text("Ensemble: —   |   Canale: —   |   Segnale: —",12,fg,true),metrics);
        add(text("Archivio locale • "+engine.catalog().stations().size()+" stazioni salvate",12,secondary,false),metrics);
        LinearLayout filter=row();weighted(filter,button(favoritesOnly?"Preferiti":"Tutti",true,()->go(1,!favoritesOnly)));weighted(filter,button(descending?"Ordine: Z-A":"Ordine: A-Z",true,()->{descending=!descending;render();}));body.addView(filter);
        presets(body);LinearLayout headings=row();headings.setPadding(dp(8),0,dp(8),0);weighted(headings,text("Servizio",12,secondary,true),1.6f);weighted(headings,text("Ensemble",12,secondary,true));weighted(headings,text("Segnale",12,secondary,true));body.addView(headings);stationRows=column();body.addView(stationRows);fillStations();
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();fillStations();}public void afterTextChanged(Editable e){}});
    }
    private void fillStations(){
        if(stationRows==null)return;stationRows.removeAllViews();
        List<Station> list=new ArrayList<>(favoritesOnly?engine.catalog().favorites():engine.catalog().stations());
        Comparator<Station> order=Comparator.comparing(Station::name,String.CASE_INSENSITIVE_ORDER);list.sort(descending?order.reversed():order);
        String needle=query.trim().toLowerCase(Locale.ROOT);
        if(!needle.isEmpty())list.removeIf(s->!(s.name()+" "+s.ensemble()).toLowerCase(Locale.ROOT).contains(needle));
        if(list.isEmpty()){LinearLayout empty=card(stationRows);add(centered(needle.isEmpty()?(favoritesOnly?"Nessun preferito salvato":"Nessuna stazione salvata"):"Nessun risultato",17,fg,true),empty);add(centered(needle.isEmpty()?"Collega un ricevitore compatibile per avviare la scansione.":"Modifica la ricerca.",13,secondary,false),empty);return;}
        for(Station station:list){
            LinearLayout c=card(stationRows);LinearLayout line=row();TextView artwork=centered("DAB",14,secondary,true);artwork.setBackground(inset());line.addView(artwork,new LinearLayout.LayoutParams(dp(54),dp(48)));
            Button tune=button(station.name()+"\n"+station.ensemble(),engine.state().supports(TunerBackend.Capability.TUNE),()->{if(engine.tune(station))go(0,false);});line.addView(tune,new LinearLayout.LayoutParams(0,-2,1));
            TextView cached=text("Segnale\n—",11,secondary,false);line.addView(cached);
            boolean saved=engine.catalog().isFavorite(station.key());Button heart=button("",true,()->{engine.catalog().toggleFavorite(station.key());render();});glyph(heart,"",saved?"heart":"heartOutline",true,24,saved);heart.setContentDescription("Modifica preferito "+station.name());line.addView(heart,new LinearLayout.LayoutParams(dp(48),dp(48)));c.addView(line);
        }
    }
    private void settings(){
        LinearLayout c=card(body);add(text("IMPOSTAZIONI",20,fg,true),c);c.addView(button(night?"Modalità diurna":"Modalità notturna",true,()->{night=!night;store.setNight(night);render();}));usbStatus(c);c.addView(button("Aggiorna stato USB",true,engine::refresh));add(text("Offline • 0.1.2-dev",13,secondary,false),c);
    }
    private String stateLabel(TunerBackend.State s){switch(s){case HOST_UNAVAILABLE:return "Host assente";case DISCONNECTED:return "Non collegato";case PERMISSION_REQUIRED:return "Permesso richiesto";case PERMISSION_DENIED:return "Permesso negato";case UNSUPPORTED:return "Non supportato";case UNVERIFIED:return "Da verificare";case READY:return "Pronto";case SCANNING:return "Scansione";case PLAYING:return "In riproduzione";case SIGNAL_LOST:return "Segnale perso";default:return "Errore";}}
    /** Materiali GT ricostruiti proceduralmente: nessun pixel dimostrativo dei mockup. */
    private static final class GtMetal extends Drawable {
        final boolean night, selected, circle; final float density; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        GtMetal(boolean n,boolean s,boolean c,float d){night=n;selected=s;circle=c;density=d;}
        private void shape(Canvas c,RectF r,float rad){if(circle)c.drawOval(r,p);else c.drawRoundRect(r,rad,rad,p);}
        @Override public void draw(Canvas c){
            RectF r=new RectF(getBounds());r.inset(density,density);if(r.width()<=0||r.height()<=0)return;
            float rad=12*density; p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,new int[]{0xff484b50,0xfffcfcfe,0xff747981,0xfff8f9fa,0xff303238},null,Shader.TileMode.CLAMP));shape(c,r,rad);
            r.inset(2*density,2*density);
            int[] face=night?new int[]{0xff3d3f43,0xff18191c,0xff08090a,0xff1a1b1e}:new int[]{0xfffafbfc,0xffe8eaed,0xffb7bcc2,0xfff0f2f4};
            p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,face,new float[]{0,.32f,.72f,1},Shader.TileMode.CLAMP));shape(c,r,rad-2*density);
            p.setShader(null);c.save();Path clip=new Path();if(circle)clip.addOval(r,Path.Direction.CW);else clip.addRoundRect(r,rad-2*density,rad-2*density,Path.Direction.CW);c.clipPath(clip);
            p.setStrokeWidth(Math.max(.6f,density*.5f));p.setColor(night?0x0affffff:0x26ffffff);
            float step=Math.max(2f,3*density);for(float x=r.left-r.height();x<r.right;x+=step)c.drawLine(x,r.bottom,x+r.height(),r.top,p);
            if(selected){
                p.setShader(new RadialGradient(r.centerX(),r.centerY(),Math.max(r.width(),r.height())*.6f,new int[]{0x00ff1717,0x10ff1717,0x70ff1717},new float[]{0,.72f,1},Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);shape(c,r,rad-2*density);p.setShader(null);
            }c.restore();
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(density);p.setColor(night?0xff5d6066:0xff676d75);shape(c,r,rad-2*density);
            if(selected){r.inset(density,density);p.setColor(0xff92050c);p.setStrokeWidth(3*density);shape(c,r,rad-3*density);p.setColor(0xffff262c);p.setStrokeWidth(1.5f*density);shape(c,r,rad-3*density);}
            p.setStyle(Paint.Style.FILL);
        }
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private static final class GtGlyph extends Drawable {
        final String kind;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        GtGlyph(String k,int color){kind=k;p.setColor(color);}
        private void triangle(Canvas c,float a,float b,float d,float e,float f,float g){Path path=new Path();path.moveTo(a,b);path.lineTo(d,e);path.lineTo(f,g);path.close();c.drawPath(path,p);}
        @Override public void draw(Canvas c){
            c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setStyle(Paint.Style.FILL);
            switch(kind){
                case "heart":case "heartOutline":{Path h=new Path();h.moveTo(12,21);h.cubicTo(9,18,2,13,2,7);h.cubicTo(2,1,9,0,12,5);h.cubicTo(15,0,22,1,22,7);h.cubicTo(22,13,15,18,12,21);h.close();if(kind.equals("heartOutline")){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);}c.drawPath(h,p);break;}
                case "list":for(int y=5;y<=19;y+=7){c.drawCircle(3,y,1.7f,p);c.drawRoundRect(7,y-1.6f,22,y+1.6f,1,1,p);}break;
                case "antenna":p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(12,8,7,22,p);c.drawLine(12,8,17,22,p);c.drawLine(9,16,15,16,p);for(int i=0;i<2;i++){int q=5+i*4;c.drawArc(12-q,7-q,12+q,7+q,135,90,false,p);c.drawArc(12-q,7-q,12+q,7+q,-45,90,false,p);}p.setStyle(Paint.Style.FILL);c.drawCircle(12,7,2,p);break;
                case "gear":p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.drawCircle(12,12,6,p);p.setStyle(Paint.Style.FILL);for(int i=0;i<8;i++){c.save();c.rotate(i*45,12,12);c.drawRect(10,1,14,6,p);c.restore();}break;
                case "previous":c.drawRect(2,4,5,20,p);triangle(c,14,4,14,20,5,12);triangle(c,23,4,23,20,14,12);break;
                case "next":c.drawRect(19,4,22,20,p);triangle(c,1,4,1,20,10,12);triangle(c,10,4,10,20,19,12);break;
                case "stop":c.drawRoundRect(5,5,19,19,1,1,p);break;
                default:triangle(c,6,3,6,21,21,12);
            }c.restore();
        }
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private static final class CarbonDrawable extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        CarbonDrawable(boolean night,float density){
            int a=night?0xff101113:0xffd0d3d7,b=night?0xff222427:0xffe1e4e8,c=night?0xff303236:0xfff6f7f8;
            int n=24;Bitmap tile=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);
            for(int y=0;y<n;y++)for(int x=0;x<n;x++){int u=(x+y)%n,v=(x-y+n)%n;boolean warp=((u/6+v/6)&1)==0;int t=warp?u%6:v%6;tile.setPixel(x,y,t==0?a:t==1?c:b);}
            BitmapShader shader=new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);Matrix matrix=new Matrix();matrix.setScale(density*.55f,density*.55f);shader.setLocalMatrix(matrix);p.setShader(shader);
        }
        @Override public void draw(Canvas c){c.drawRect(getBounds(),p);}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
