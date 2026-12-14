package com.archimede.drivedab;
import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import com.archimede.drivedab.radio.sources.*;
import static com.archimede.drivedab.radio.sources.SourceModel.*;
import static com.archimede.drivedab.radio.sources.SourceCatalog.*;

/** Separate functional test screen: the approved GT raster and its hitboxes are not changed. */
final class InternetPanel {
    static final int IMPORT=6101,EXPORT=6102;
    private final MainActivity host;private final G1Runtime runtime;private final InternetLibrary library;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Dialog dialog;private TextView status,metadata,notice;private ImageView logo;
    private Button play,pause,stop,previous,next,favorite,refresh,remove;
    private EditText search;private Spinner country;private ListView list;
    private boolean favorites,descending,history,closed,loading;
    private List<Entry> rows=Collections.emptyList();
    private String imageUrl;private long imageToken;
    private final Runnable tick=new Runnable(){public void run(){if(!closed&&dialog!=null&&dialog.isShowing()){paintState();ui.postDelayed(this,500);}}};
    InternetPanel(MainActivity host,G1Runtime runtime){this.host=host;this.runtime=runtime;this.library=runtime.library;}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private TextView text(String value,int size){TextView t=new TextView(host);t.setText(value);t.setTextSize(size);t.setPadding(dp(4),dp(3),dp(4),dp(3));return t;}
    private Button button(String text,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(text);b.setOnClickListener(v->action.run());return b;}
    private void weight(LinearLayout r,Button b){r.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
    private void error(Exception e){if(!closed&&notice!=null)notice.setText(e.getMessage()==null?"Operazione non riuscita":e.getMessage());}
    private String code(){return new String[]{"IT","MA","GB"}[Math.max(0,country.getSelectedItemPosition())];}
    void show(){
        try{library.seed(host);}catch(Exception e){Toast.makeText(host,"Archivio Internet: "+e.getMessage(),Toast.LENGTH_LONG).show();close();return;}
        Ack ack=runtime.coordinator.select(Id.INTERNET_RADIO,"internet-open").join();
        if(ack.result()!=Result.ACCEPTED){Toast.makeText(host,"Sorgente non disponibile",Toast.LENGTH_LONG).show();close();return;}
        dialog=new Dialog(host);dialog.setTitle("Radio Internet");
        LinearLayout root=col();root.setPadding(dp(10),dp(10),dp(10),dp(8));
        TextView heading=text("Radio Internet",22);root.addView(heading);
        status=text("Pronta — riproduzione manuale",15);root.addView(status);
        LinearLayout now=row();logo=new ImageView(host);logo.setContentDescription("Logo stazione, se disponibile");logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        now.addView(logo,new LinearLayout.LayoutParams(dp(54),dp(54)));metadata=text("Nessuna radio selezionata",14);
        now.addView(metadata,new LinearLayout.LayoutParams(0,-2,1));root.addView(now);
        LinearLayout transport=row();previous=button("Prec.",()->command(Action.PREVIOUS,null));play=button("Play",()->command(Action.PLAY,null));pause=button("Pausa",()->command(Action.PAUSE,null));stop=button("Stop",()->command(Action.STOP,null));next=button("Succ.",()->command(Action.NEXT,null));
        for(Button b:Arrays.asList(previous,play,pause,stop,next))weight(transport,b);root.addView(transport);
        LinearLayout actions=row();
        favorite=button("Preferito",()->{try{Entry e=library.selected();if(e!=null){runtime.catalog.favorite(e.id(),!library.state().favorites().contains(e.id()));fill();}}catch(Exception e){error(e);}});
        refresh=button("Aggiorna",this::refresh);
        Button add=button("Aggiungi",this::custom);remove=button("Elimina",this::deleteCustom);
        for(Button b:Arrays.asList(favorite,refresh,add,remove))weight(actions,b);root.addView(actions);
        LinearLayout filters=row();country=new Spinner(host);
        ArrayAdapter<String> countries=new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"Italia","Marocco","Regno Unito"});
        country.setAdapter(countries);country.setSelection(Math.max(0,Arrays.asList("IT","MA","GB").indexOf(library.setting("country_code","IT"))));
        filters.addView(country,new LinearLayout.LayoutParams(0,-2,1));
        weight(filters,button("Tutte",()->{favorites=false;history=false;fill();}));weight(filters,button("Preferiti",()->{favorites=true;history=false;fill();}));weight(filters,button("Cronologia",()->{history=true;favorites=false;fill();}));weight(filters,button("A/Z",()->{descending=!descending;fill();}));root.addView(filters);
        search=new EditText(host);search.setSingleLine(true);search.setHint("Cerca radio, genere, lingua");root.addView(search);
        notice=text("Catalogo locale; nessun avvio automatico",12);root.addView(notice);
        list=new ListView(host);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((p,v,position,id)->{
            if(position>=rows.size())return;
            try{Entry e=rows.get(position);List<MediaId> q=new ArrayList<>();for(Entry r:rows)q.add(r.id());library.select(e.id(),q);command(Action.TUNE,e.id());}catch(Exception e){error(e);}
        });
        LinearLayout bottom=row();weight(bottom,button("Dati e impostazioni",this::settings));weight(bottom,button("Torna al DAB+",()->dialog.dismiss()));root.addView(bottom);
        dialog.setContentView(root);dialog.setOnDismissListener(d->close());
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){fill();}public void afterTextChanged(Editable e){}});
        country.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){try{if(!code().equals(library.setting("country_code","IT")))library.setSetting("country_code",code());fill();}catch(Exception e){error(e);}}public void onNothingSelected(AdapterView<?> p){}});
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);fill();paintState();ui.post(tick);
    }
    private void fill(){
        if(closed||list==null)return;
        try{
            State s=library.state();String q=search.getText().toString();
            if(history){
                rows=new ArrayList<>();for(MediaId id:library.history()){
                    Entry e=s.entries().get(id);if(e!=null&&!InternetPolicy.streams(e).isEmpty()&&InternetPolicy.norm(InternetLibrary.field(e,"name")).contains(InternetPolicy.norm(q)))rows.add(e);
                }
            }else rows=InternetPolicy.visible(s,code(),q,favorites,descending);
            List<String> labels=new ArrayList<>();
            for(Entry e:rows){String bitrate=InternetLibrary.field(e,"bitrate");labels.add((s.favorites().contains(e.id())?"★ ":"")+InternetLibrary.field(e,"name")+"\n"+InternetLibrary.field(e,"countryCode")+" "+InternetLibrary.field(e,"codec")+(!bitrate.isEmpty()&&!"0".equals(bitrate)?" • "+bitrate+" kbps dichiarati":""));}
            list.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,labels));
            if(!loading)notice.setText(rows.size()+" stazioni • seleziona, poi Play");
        }catch(Exception e){error(e);}
    }
    private void command(Action action,MediaId id){
        try{
            runtime.coordinator.command(new Command(UUID.randomUUID().toString(),action,id,null)).whenComplete((ack,e)->ui.post(()->{
                if(closed)return;if(e!=null||ack.result()!=Result.ACCEPTED)notice.setText("Comando non disponibile");paintState();
            }));
        }catch(Exception e){error(e);}
    }
    void stopForBackground(){
        if(runtime.coordinator.snapshot().source()==Id.INTERNET_RADIO&&runtime.coordinator.snapshot().report().capabilities().contains(Capability.STOP))command(Action.STOP,null);
    }
    private void paintState(){
        if(closed||status==null)return;
        Snapshot s=runtime.coordinator.snapshot();Report r=s.report();status.setText(r.detail()==null?r.playback().name():r.detail());
        Set<Capability> caps=r.capabilities();
        play.setEnabled(caps.contains(Capability.PLAY)&&r.playback()!=Playback.PLAYING&&r.playback()!=Playback.BUFFERING);
        pause.setEnabled(caps.contains(Capability.PAUSE));stop.setEnabled(caps.contains(Capability.STOP));previous.setEnabled(caps.contains(Capability.PREVIOUS));next.setEnabled(caps.contains(Capability.NEXT));
        Entry e=library.selected();favorite.setEnabled(e!=null);favorite.setText(e!=null&&library.state().favorites().contains(e.id())?"★ Preferito":"Preferito");
        remove.setEnabled(e!=null&&"custom".equals(InternetLibrary.field(e,"source"))&&r.playback()!=Playback.PLAYING&&r.playback()!=Playback.BUFFERING);
        Metadata m=r.metadata();
        metadata.setText(m==null?"Nessuna radio selezionata":m.title()+(m.subtitle()==null||m.subtitle().isEmpty()?"":"\n"+m.subtitle()));
        loadLogo(e==null?null:InternetLibrary.field(e,"favicon"));
    }
    private void loadLogo(String url){
        // No network access for logos without the explicit opt-in.
        if(!"true".equals(library.setting("remote_logos","false"))||!InternetPolicy.valid(url))url=null;
        if(Objects.equals(url,imageUrl))return;imageUrl=url;logo.setImageDrawable(null);long token=++imageToken;
        if(url==null||closed)return;String selected=url;
        worker.execute(()->{try{
            byte[] b=InternetLibrary.download(selected,512*1024);BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,opt);
            if(opt.outWidth<=0||opt.outHeight<=0||opt.outWidth>4096||opt.outHeight>4096)return;
            opt.inJustDecodeBounds=false;opt.inSampleSize=Math.max(1,Math.max(opt.outWidth,opt.outHeight)/128);
            Bitmap bitmap=BitmapFactory.decodeByteArray(b,0,b.length,opt);
            ui.post(()->{if(!closed&&imageToken==token&&"true".equals(library.setting("remote_logos","false")))logo.setImageBitmap(bitmap);});
        }catch(Exception ignored){}});
    }
    private void refresh(){
        if(loading||closed)return;loading=true;refresh.setEnabled(false);notice.setText("Aggiornamento directory HTTPS…");String selected=code();
        worker.execute(()->{try{List<Entry> found=InternetLibrary.fetch(selected);ui.post(()->{if(closed)return;try{library.merge(found);loading=false;refresh.setEnabled(true);fill();notice.setText(found.size()+" record ricevuti • catalogo locale conservato");}catch(Exception e){loading=false;refresh.setEnabled(true);error(e);}});}
            catch(Exception e){ui.post(()->{if(!closed){loading=false;refresh.setEnabled(true);error(e);}});}});
    }
    private void custom(){
        LinearLayout c=col();EditText name=new EditText(host),url=new EditText(host),fallback=new EditText(host);
        name.setHint("Nome");url.setHint("URL HTTPS");fallback.setHint("URL fallback (facoltativo)");for(EditText t:Arrays.asList(name,url,fallback))c.addView(t);
        new AlertDialog.Builder(host).setTitle("Radio personale").setView(c).setNegativeButton("Annulla",null).setPositiveButton("Salva",(d,w)->{
            try{library.custom(name.getText().toString(),url.getText().toString().trim(),fallback.getText().toString().trim(),code());fill();}catch(Exception e){error(e);}
        }).show();
    }
    private void deleteCustom(){
        Entry e=library.selected();if(e==null)return;
        new AlertDialog.Builder(host).setTitle("Eliminare radio personale?").setMessage("Solo l'archivio DriveRadio; DriveWave resta invariata.").setNegativeButton("Annulla",null).setPositiveButton("Elimina",(d,w)->{
            try{stopForBackground();library.deleteCustom(e.id());runtime.coordinator.select(Id.DAB_USB,"reset-selection").join();runtime.coordinator.select(Id.INTERNET_RADIO,"reopen-internet").join();fill();paintState();}catch(Exception ex){error(ex);}
        }).show();
    }
    private void settings(){
        LinearLayout c=col();Switch logos=new Switch(host);logos.setText("Loghi online (siti emittenti ricevono IP)");logos.setChecked("true".equals(library.setting("remote_logos","false")));c.addView(logos);
        logos.setOnCheckedChangeListener((b,v)->{try{library.setSetting("remote_logos",String.valueOf(v));if(!v)loadLogo(null);}catch(Exception e){error(e);}});
        c.addView(text("Importazione volontaria, mai autoplay. DriveWave non offre ancora export compatibile. Le preferenze importate restano archiviate.",13));
        c.addView(button("Importa file compatibile",()->{stopForBackground();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);host.startActivityForResult(i,IMPORT);}));
        c.addView(button("Esporta backup DriveRadio",()->{stopForBackground();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"DriveRadio-backup.json");host.startActivityForResult(i,EXPORT);}));
        c.addView(button("Annulla ultima importazione",()->{new AlertDialog.Builder(host).setTitle("Ripristinare archivio precedente?").setMessage("Consentito solo se l'archivio non è cambiato dopo l'importazione.").setNegativeButton("Annulla",null).setPositiveButton("Ripristina",(d,w)->{
            try{stopForBackground();library.rollback();resetSelection();fill();}catch(Exception e){error(e);}
        }).show();}));
        new AlertDialog.Builder(host).setTitle("Dati e impostazioni Internet").setView(c).setPositiveButton("Chiudi",null).show();
    }
    private void resetSelection(){
        runtime.coordinator.select(Id.DAB_USB,"import-release").join();runtime.coordinator.select(Id.INTERNET_RADIO,"import-probe").join();paintState();
    }
    void fileResult(int request,Uri uri){
        if(closed||uri==null)return;
        if(request==EXPORT){
            try{String data=library.exportSnapshot("0.2.1-dev");worker.execute(()->{try(java.io.OutputStream out=host.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("File non disponibile");out.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));ui.post(()->{if(!closed)notice.setText("Backup DriveRadio esportato");});}catch(Exception e){ui.post(()->error(e));}});}
            catch(Exception e){error(e);}
        }else if(request==IMPORT){
            worker.execute(()->{try{String data=InternetLibrary.read(host.getContentResolver().openInputStream(uri),InternetLibrary.MAX_FILE);
                ui.post(()->{if(closed)return;try{InternetLibrary.ImportPlan p=library.preview(data);
                    if(p.plan.alreadyApplied()){notice.setText("Importazione già eseguita, nessuna modifica");return;}
                    new AlertDialog.Builder(host).setTitle("Conferma importazione").setMessage(p.plan.records()+" record; "+p.unavailable+" senza stream HTTPS valido (conservati, non riprodotti). Nessun avvio automatico.").setNegativeButton("Annulla",null).setPositiveButton("Importa",(d,w)->{
                        try{library.apply(p);resetSelection();fill();notice.setText("Importazione completata; originali conservati");}catch(Exception ex){error(ex);}
                    }).show();
                }catch(Exception e){error(e);}});
            }catch(Exception e){ui.post(()->error(e));}});
        }
    }
    void close(){
        if(closed)return;closed=true;ui.removeCallbacks(tick);worker.shutdownNow();
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
        runtime.coordinator.select(Id.DAB_USB,"return-dab");
    }
    boolean isClosed(){return closed;}
}
