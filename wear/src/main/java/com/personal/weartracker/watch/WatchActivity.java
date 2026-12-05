package com.personal.weartracker.watch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.json.*;
import com.google.android.gms.wearable.*;
import com.personal.weartracker.sync.SyncWire;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import java.util.UUID;

public class WatchActivity extends Activity {
    static final long MIN=60000L;
    static final int WHITE=0xfff4f4f5, MUTED=0xffa8a8ab, ACCENT=0xffb9d6cf;
    String[] NAMES={"Uyku","Kişisel Bakım","Yeme-İçme","Ev İşleri","Dış İşler","Ulaşım","Ders / Okul","Öğrenme","Üretken","Fiziksel Aktivite","Sosyal","Eğlence","Dinlenme","Amaçsız","Bekleme"};
    String[] COLORS={"#cfd9e2","#e2f4db","#faf3d8","#e4dbd0","#fbe4d8","#e9e9e9","#d1e5d0","#cdeae6","#d6d4ea","#e2d1ea","#d9ecf9","#f8d3df","#f0eeec","#f8d5d3","#d6d6d6"};
    String[] catIds={"c0","c1","c2","c3","c4","c5","c6","c7","c8","c9","c10","c11","c12","c13","c14"};
    JSONArray syncedCats=null; JSONObject syncBase=null; String activeNote="",syncToken=null,syncBefore=null,syncNode=null,syncStatus="Henüz eşitlenmedi"; boolean syncVisible=false,autoSync=true,quietSync=false; long nextAutoSync=0;
    final MessageClient.OnMessageReceivedListener syncListener=this::onSyncResponse;
    final Handler handler=new Handler(Looper.getMainLooper());
    SharedPreferences store; JSONArray logs=new JSONArray(); int active=-1, phase=0, focusState=0, count=0, cycle=0, work=25, rest=5, longRest=30, workCat=6, restCat=12, every=4;
    long started=0, deadline=0, remaining=25*MIN, duration=25*MIN; boolean longOn=true; String page="home";
    LinearLayout body; ScrollView scroll; TextView live,subtitle,adjustValue; Ring ring; String export;
    int statsDays=1,adjustDraft=1,adjustMin=1,adjustMax=180;
    final java.util.LinkedHashSet<String> favorites=new java.util.LinkedHashSet<>();
    int historyOffset=0,calendarScale=2,calendarScrollY=0; boolean calendarJump=true; int reminderMinutes=0; long idleSince=0; boolean focusAlerts=false; TextView homeNote; String voiceTarget=""; String entryReturn="history"; CalendarGrid calendarGrid; LinearLayout calendarHeader; String entryId=null,entryCat="",entryNote="",entryExpectedCat="",entryExpectedNote=""; long entryExpectedStart=0; boolean entryOpen=false; long entryStart=0,entryEnd=0,entryAnchor=0; TextView adjustPreview; boolean adjustClock=false,adjustStartClock=false; long clockAnchor=0,clockOriginal=0; int clockInitial=0; long lastRotary=0; int rotaryStreak=0; String adjustLabel="",adjustReturn="settings"; boolean adjustElapsed=false; IntAction adjustAction; float rotaryRemainder=0;
    final Runnable ticker=new Runnable(){public void run(){boolean changed=advance(System.currentTimeMillis(),true);if(changed)show(page.equals("adjust")&&adjustElapsed?"home":page);else refresh();maybeAutoSync();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);store=getSharedPreferences("native_watch_v1",MODE_PRIVATE);load();advance(System.currentTimeMillis(),false);if(idleSince<=0&&active<0)idleSince=System.currentTimeMillis();show("home");WatchAlerts.schedule(this);}
    @Override protected void onResume(){super.onResume();syncVisible=true;nextAutoSync=0;Wearable.getMessageClient(this).addListener(syncListener).addOnFailureListener(e->{syncStatus="Bağlantı hazır değil";});handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){syncVisible=false;syncToken=null;Wearable.getMessageClient(this).removeListener(syncListener);handler.removeCallbacks(ticker);super.onPause();}
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int color(int i){return i>=0&&i<COLORS.length?Color.parseColor(COLORS[i]):ACCENT;}
    String name(int i){return i>=0&&i<NAMES.length?NAMES[i]:"Aktivite seç";}
    int safeCat(int i,int fallback){return i>=0&&i<NAMES.length?i:fallback;}
    void load(){try{favorites.clear();JSONObject o=new JSONObject(store.getString("state","{}"));syncBase=o.optJSONObject("syncBase");reminderMinutes=Math.max(0,Math.min(180,o.optInt("reminderMinutes",0)));idleSince=o.optLong("idleSince",0);focusAlerts=o.optBoolean("focusAlerts",false);calendarScale=Math.max(0,Math.min(4,o.optInt("calendarScale",2)));autoSync=o.optBoolean("autoSync",true);JSONArray fav=o.optJSONArray("favorites");if(fav!=null)for(int i=0;i<fav.length();i++)favorites.add(fav.optString(i));syncedCats=o.optJSONArray("cats");if(syncedCats!=null)applyCats(syncedCats);activeNote=o.optString("activeNote","");logs=o.optJSONArray("logs");if(logs==null)logs=new JSONArray();active=safeCat(o.optInt("active",-1),-1);started=o.optLong("started",0);if(started<=0||started>System.currentTimeMillis())active=-1;phase=Math.max(0,Math.min(2,o.optInt("phase")));focusState=Math.max(0,Math.min(2,o.optInt("focusState")));deadline=o.optLong("deadline");work=Math.max(1,Math.min(180,o.optInt("work",25)));rest=Math.max(1,Math.min(120,o.optInt("rest",5)));longRest=Math.max(1,Math.min(180,o.optInt("longRest",30)));every=Math.max(1,Math.min(12,o.optInt("every",4)));longOn=o.optBoolean("longOn",true);duration=Math.max(MIN,o.optLong("duration",phaseMinutes()*MIN));remaining=Math.max(0,Math.min(duration,o.optLong("remaining",duration)));count=Math.max(0,o.optInt("count"));cycle=Math.max(0,Math.min(every,o.optInt("cycle")));workCat=safeCat(o.optInt("workCat",6),safeCat(6,0));restCat=safeCat(o.optInt("restCat",12),safeCat(12,0));if(focusState==1&&deadline<=0){focusState=0;deadline=0;remaining=duration;}}catch(Exception e){Toast.makeText(this,"Kayıt okunamadı",Toast.LENGTH_LONG).show();}}
    boolean save(){try{JSONObject previous=WatchAlerts.state(this);JSONObject o=new JSONObject();if(active<0&&idleSince<=0)idleSince=System.currentTimeMillis();if(active>=0)idleSince=0;o.put("reminderMinutes",reminderMinutes);o.put("idleSince",idleSince);o.put("focusAlerts",focusAlerts);o.put("logs",logs);o.put("autoSync",autoSync);o.put("calendarScale",calendarScale);JSONArray fav=new JSONArray();for(String id:favorites)fav.put(id);o.put("favorites",fav);o.put("cats",categoryJson());o.put("syncBase",syncBase==null?JSONObject.NULL:syncBase);o.put("activeNote",activeNote);o.put("active",active);o.put("started",started);o.put("phase",phase);o.put("focusState",focusState);o.put("deadline",deadline);o.put("remaining",remaining);o.put("duration",duration);o.put("count",count);o.put("cycle",cycle);o.put("work",work);o.put("rest",rest);o.put("longRest",longRest);o.put("every",every);o.put("longOn",longOn);o.put("workCat",workCat);o.put("restCat",restCat);if(!store.edit().putString("state",o.toString()).commit()){Toast.makeText(this,"Kayıt saklanamadı",Toast.LENGTH_LONG).show();return false;}WatchAlerts.schedule(this);if(previous.optInt("active",-1)!=active||previous.optLong("started",0)!=started||!String.valueOf(previous.optJSONArray("cats")).equals(String.valueOf(o.optJSONArray("cats"))))WatchGlance.refresh(this);return true;}catch(JSONException e){Toast.makeText(this,"Kayıt hatası",Toast.LENGTH_LONG).show();return false;}}
    void closeActive(long end){end=Math.min(end,activeBoundary());if(active>=0&&end>started){try{JSONObject l=new JSONObject();l.put("id",UUID.randomUUID().toString());l.put("cat",catIds[active]);l.put("start",started);l.put("end",end);l.put("note",activeNote);logs.put(l);}catch(JSONException e){throw new IllegalStateException(e);}}active=-1;started=0;activeNote="";}
    void switchTo(int i,long now){if(active==i)return;closeActive(now);active=i;started=i>=0?now:0;}
    void stopActivity(){choose(-1);}
    void selectCategory(int i){if(active==i&&i>=0){editActiveTask();return;}choose(i);}
    int previousCategory(){
        if(active<0)return -1;
        return WatchMerge.previousCategory(logs,catIds,active,started);
    }
    void activeActions(){
        if(active<0)return;final int expected=active;final long since=started;final int previous=previousCategory();
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();java.util.ArrayList<Runnable> actions=new java.util.ArrayList<>();
        labels.add(previous>=0?"Son · "+name(previous)+" →":"Son · Bitir");
        actions.add(()->{if(active!=expected||started!=since){toast("Aktif kayıt değişti");return;}if(previousCategory()!=previous){toast("Önceki kayıt değişti. Tekrar seç.");return;}choose(previous);});
        if(previous>=0){labels.add("Sadece bitir");actions.add(()->{if(active==expected&&started==since)stopActivity();else toast("Aktif kayıt değişti");});}
        labels.add("Başlangıç saatini ayarla");actions.add(()->{if(active==expected&&started==since)editElapsed();else toast("Aktif kayıt değişti");});
        labels.add("Son kaydın bitişinden başlat");actions.add(()->extendToLastEnd(expected,since));
        labels.add("Not ekle");actions.add(()->{if(active==expected&&started==since)activeNoteDialog();else toast("Aktif kayıt değişti");});
        new AlertDialog.Builder(this).setTitle(name(expected)).setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("İptal",null).show();
    }
    void extendToLastEnd(int expected,long since){
        if(active!=expected||started!=since){toast("Aktif kayıt değişti");return;}
        long end=0;for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&l.optLong("end")<=since)end=Math.max(end,l.optLong("end"));}
        if(end<=0||end==since){toast("Doldurulacak önceki boşluk yok.");return;}
        final long candidate=end;
        new AlertDialog.Builder(this).setMessage(clockAt(candidate)+" saatinden itibaren kaydedilsin mi?").setNegativeButton("İptal",null).setPositiveButton("Başlat",(d,w)->{
            if(active!=expected||started!=since){toast("Aktif kayıt değişti");return;}
            for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&overlap(candidate,since,l.optLong("start"),l.optLong("end"))>0){toast("Önceki kayıtla çakışıyor.");return;}}
            started=candidate;if(!save())started=since;else requestQuickSync();show("home");
        }).show();
    }
    void requestQuickSync(){if(autoSync)nextAutoSync=System.currentTimeMillis()+1500;}
    void choose(int i){long now=System.currentTimeMillis();advance(now,false);if(i>=0&&plannedNow(now)){Toast.makeText(this,"Planlı kayıt var. Takvimden düzenle.",Toast.LENGTH_LONG).show();return;}int next=i;if(focusState==1){remaining=Math.max(0,deadline-now);focusState=2;deadline=0;closeActive(now);}switchTo(next,now);if(save())requestQuickSync();else load();show("home");}
    int phaseMinutes(){return phase==0?work:phase==1?rest:longRest;}
    String phaseName(){return phase==0?"Çalışma":phase==1?"Kısa mola":"Uzun mola";}
    void ready(int p){phase=p;focusState=0;deadline=0;duration=remaining=phaseMinutes()*MIN;}
    void nextPhase(boolean completed,long at){if(focusState==1)closeActive(at);if(phase==0){if(completed){count++;cycle++;}if(longOn&&cycle>=every)ready(2);else {if(!longOn&&cycle>=every)cycle=0;ready(1);}}else{if(phase==2)cycle=0;ready(0);}save();}
    boolean advance(long now,boolean sound){long boundary=activeBoundary();if(active>=0&&boundary<=now&&(focusState!=1||boundary<deadline)){if(focusState==1){remaining=Math.max(0,deadline-boundary);focusState=2;deadline=0;}closeActive(boundary);save();return true;}if(focusState!=1||now<deadline)return false;long end=deadline;nextPhase(true,end);if(sound){if(focusAlerts){try{android.os.Vibrator vib=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE);if(vib!=null)vib.vibrate(android.os.VibrationEffect.createWaveform(new long[]{0,160,100,160},-1));}catch(Exception ignored){}}try{android.media.ToneGenerator tone=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,65);tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,300);handler.postDelayed(tone::release,500);}catch(Exception ignored){}}return true;}
    void toggleFocus(){long now=System.currentTimeMillis();if(advance(now,false)){show("focus");return;}if(focusState==1){remaining=Math.max(0,deadline-now);closeActive(now);focusState=2;deadline=0;}else{if(plannedNow(now)){Toast.makeText(this,"Planlı kayıt var.",Toast.LENGTH_SHORT).show();return;}switchTo(phase==0?workCat:restCat,now);deadline=now+remaining;focusState=1;}save();show("focus");}
    void stopFocus(){long now=System.currentTimeMillis();advance(now,false);if(focusState==1)closeActive(now);cycle=0;ready(0);save();show("focus");}
    String fmt(long ms){long s=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
    String countdown(long ms){long s=(Math.max(0,ms)+999)/1000;return String.format(Locale.US,"%02d:%02d",s/60,s%60);}
    GradientDrawable bg(int fill,int stroke,float radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    TextView text(String value,float size,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);return v;}
    void add(View v,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);body.addView(v,p);}
    TextView title(String s){TextView v=text(s,13,MUTED);add(v,-2,0);return v;}
    TextView action(String label,int tint,boolean selected,Runnable action){
        TextView b=text(label,13,selected?tint:WHITE);
        b.setMinHeight(dp(44));b.setPadding(dp(6),dp(7),dp(6),dp(7));
        int fill=selected?0xff151d1b:0xff151517;
        GradientDrawable base=bg(fill,selected?tint:0,23);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),base,null));
        b.setClickable(true);b.setFocusable(true);
        b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
        return b;
    }
    void button(String label,int tint,boolean selected,Runnable action){add(action(label,tint,selected,action),-2,5);}
    void pair(String left,int tint,boolean selected,Runnable l,String right,int tint2,boolean selected2,Runnable r){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-2,1);a.rightMargin=dp(4);row.addView(action(left,tint,selected,l),a);
        LinearLayout.LayoutParams b=new LinearLayout.LayoutParams(0,-2,1);b.leftMargin=dp(4);row.addView(action(right,tint2,selected2,r),b);add(row,-2,5);
    }
    java.util.ArrayList<Integer> recent(){
        java.util.LinkedHashSet<Integer> items=new java.util.LinkedHashSet<>();
        if(active>=0)items.add(active);for(String id:favorites){int i=catIndex(id);if(i>=0&&items.size()<4)items.add(i);}
        for(int i=logs.length()-1;i>=0&&items.size()<4;i--){JSONObject l=logs.optJSONObject(i);if(l==null)continue;try{int c=catIndex(l.optString("cat"));if(safeCat(c,-1)>=0)items.add(c);}catch(Exception ignored){}}
        for(String id:new String[]{"c6","c12","c2","c0"}){int c=catIndex(id);if(c>=0&&items.size()<4)items.add(c);}for(int c=0;c<NAMES.length&&items.size()<4;c++)items.add(c);
        return new java.util.ArrayList<>(items);
    }
    void categoryRow(int index){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(13),dp(5),dp(10),dp(5));row.setMinimumHeight(dp(44));boolean selected=active==index;
        row.setBackground(bg(selected?0xff15201b:0xff141416,selected?color(index):0,24));
        View dot=new View(this);dot.setBackground(bg(color(index),0,8));LinearLayout.LayoutParams dotParams=new LinearLayout.LayoutParams(dp(8),dp(8));dotParams.rightMargin=dp(9);row.addView(dot,dotParams);
        TextView label=text(name(index),13,WHITE);label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setMaxLines(2);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if(selected||favorites.contains(catIds[index])){TextView mark=text(selected?"✓":"★",14,color(index));row.addView(mark,new LinearLayout.LayoutParams(dp(16),-2));}
        row.setClickable(true);row.setFocusable(true);row.setContentDescription(name(index)+(selected?", aktif":""));row.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);selectCategory(index);});row.setOnLongClickListener(v->{String id=catIds[index];if(favorites.contains(id)){favorites.remove(id);Toast.makeText(this,"Favoriden çıkarıldı",Toast.LENGTH_SHORT).show();}else if(favorites.size()<4){favorites.add(id);Toast.makeText(this,"Favorilere eklendi",Toast.LENGTH_SHORT).show();}else{Toast.makeText(this,"En fazla 4 favori",Toast.LENGTH_SHORT).show();return true;}save();show(page);return true;});add(row,-2,5);
    }
    java.util.ArrayList<Integer> quickCategories(){
        java.util.LinkedHashSet<Integer> out=new java.util.LinkedHashSet<>();
        for(String id:favorites){int c=catIndex(id);if(c>=0&&c!=active)out.add(c);}
        java.util.ArrayList<JSONObject> sorted=new java.util.ArrayList<>();for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&l.optLong("end")<=System.currentTimeMillis())sorted.add(l);}
        sorted.sort((x,y)->Long.compare(y.optLong("end"),x.optLong("end")));for(JSONObject l:sorted){int c=catIndex(l.optString("cat"));if(c>=0&&c!=active&&out.size()<4)out.add(c);if(out.size()>=4)break;}
        for(String id:new String[]{"c6","c12","c2","c0"}){int c=catIndex(id);if(c>=0&&c!=active&&out.size()<4)out.add(c);}
        for(int i=0;i<NAMES.length&&out.size()<4;i++)if(i!=active)out.add(i);return new java.util.ArrayList<>(out);
    }
    void quickRow(int i){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(44));row.setPadding(dp(12),0,dp(8),0);
        View dot=new View(this);dot.setBackground(bg(color(i),0,8));LinearLayout.LayoutParams d=new LinearLayout.LayoutParams(dp(7),dp(7));d.rightMargin=dp(10);row.addView(dot,d);
        TextView label=text(name(i),14,WHITE);label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setMaxLines(2);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=text(favorites.contains(catIds[i])?"★":"›",12,MUTED);row.addView(arrow,new LinearLayout.LayoutParams(dp(18),-2));
        row.setContentDescription(name(i)+" başlat");row.setClickable(true);row.setFocusable(true);GradientDrawable base=bg(0xff101012,0,22);row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),base,null));row.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);selectCategory(i);});row.setOnLongClickListener(v->{String id=catIds[i];if(favorites.contains(id))favorites.remove(id);else if(favorites.size()<4)favorites.add(id);else{toast("En fazla 4 favori");return true;}save();show("home");return true;});add(row,-2,4);
    }
    void categoryGrid(){
        int size=NAMES.length;LinearLayout row=null;
        for(int i=0;i<size;i++){
            if(i%3==0){row=new LinearLayout(this);row.setGravity(Gravity.CENTER);add(row,-2,4);}
            final int index=i;LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);cell.setPadding(dp(1),dp(2),dp(1),dp(3));
            CategoryIcon icon=new CategoryIcon(this,catIds[i],color(i),i==active,favorites.contains(catIds[i]));cell.addView(icon,new LinearLayout.LayoutParams(dp(47),dp(47)));
            TextView label=text(name(i),10,i==active?color(i):WHITE);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);label.setMinHeight(dp(25));cell.addView(label,new LinearLayout.LayoutParams(-1,-2));
            cell.setContentDescription(name(i)+(i==active?", aktif, düzenle":" başlat"));cell.setClickable(true);cell.setFocusable(true);
            cell.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);selectCategory(index);});
            cell.setOnLongClickListener(v->{String id=catIds[index];if(favorites.contains(id))favorites.remove(id);else if(favorites.size()<4)favorites.add(id);else{toast("En fazla 4 favori");return true;}save();show("home");return true;});
            row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
            if(i==size-1&&i%3!=2)for(int k=i%3;k<2;k++)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        }
    }
    static int reportColor(int input){
        float[] hsv=new float[3];Color.colorToHSV(input,hsv);if(hsv[1]<.035f){hsv[2]=Math.min(hsv[2],.76f);}else{hsv[1]=Math.min(.86f,Math.max(.46f,hsv[1]*1.75f+.16f));hsv[2]=Math.min(.92f,hsv[2]);}return Color.HSVToColor(hsv);
    }
    void homeMenu(){
        String[] items={"Takvim","Yeni kayıt","Odak","Bugünün raporu","Aktif kayda not","Eşitle","Ayarlar"};
        new AlertDialog.Builder(this).setItems(items,(d,i)->{switch(i){case 0:historyOffset=0;calendarJump=true;show("calendar");break;case 1:historyOffset=0;newEntry();break;case 2:show("focus");break;case 3:statsDays=1;show("day");break;case 4:activeNoteDialog();break;case 5:startSync();break;case 6:show("settings");break;}}).show();
    }
    void activeNoteDialog(){if(active<0){toast("Aktif kayıt yok.");return;}final int cat=active;final long start=started;EditText e=new EditText(this);e.setText(activeNote);e.setHint("Not");e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(250)});
        new AlertDialog.Builder(this).setTitle("Aktif kayıt notu").setView(e).setNegativeButton("İptal",null).setNeutralButton("Sesle",(d,w)->voiceNote("active")).setPositiveButton("Kaydet",(d,w)->{if(active!=cat||started!=start){toast("Aktif kayıt değişti");return;}activeNote=e.getText().toString();save();show(page);}).show();
    }
    long voiceStart=0;int voiceCat=-1;
    void voiceNote(String target){voiceTarget=target;voiceStart=started;voiceCat=active;Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"tr-TR").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Not söyle");try{startActivityForResult(i,91);}catch(Exception e){voiceTarget="";toast("Ses tanıma kullanılamıyor. Yazılı not ekleyebilirsin.");}}
    void alertPermission(){if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},92);}
    void reminderSettings(){String[] labels={"Kapalı","5 dakika","10 dakika","15 dakika","30 dakika","60 dakika","120 dakika"};int[] mins={0,5,10,15,30,60,120};int selected=0;for(int i=0;i<mins.length;i++)if(mins[i]==reminderMinutes)selected=i;
        new AlertDialog.Builder(this).setTitle("Kayıtsız zaman uyarısı").setSingleChoiceItems(labels,selected,(d,i)->{reminderMinutes=mins[i];idleSince=active<0?System.currentTimeMillis():0;getSharedPreferences("watch_alerts",MODE_PRIVATE).edit().remove("lastIdle").apply();save();d.dismiss();if(reminderMinutes>0)alertPermission();show("settings");}).setNegativeButton("İptal",null).show();
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] results){super.onRequestPermissionsResult(req,permissions,results);if(req==92){WatchAlerts.schedule(this);if(results.length==0||results[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED)toast("Bildirim izni kapalı; uyarılar gösterilemez.");}}
    void activePanel(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);panel.setPadding(dp(5),dp(5),dp(5),dp(5));
        if(active>=0){GradientDrawable border=bg(Color.BLACK,0,18);border.setStroke(dp(1),color(active));panel.setBackground(border);}
        subtitle=text(active>=0?name(active)+" · Aktif":"Aktif kayıt yok",13,active>=0?color(active):MUTED);subtitle.setMaxLines(2);panel.addView(subtitle,new LinearLayout.LayoutParams(-1,-2));
        live=text(active>=0?fmt(System.currentTimeMillis()-started):"00:00:00",26,WHITE);live.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));if(active>=0){live.setClickable(true);live.setFocusable(true);live.setContentDescription("Başlangıç saatini ayarla");live.setOnClickListener(v->editElapsed());}LinearLayout.LayoutParams time=new LinearLayout.LayoutParams(-1,-2);time.topMargin=dp(4);panel.addView(live,time);if(active>=0&&!activeNote.isEmpty()){homeNote=text(activeNote,10,MUTED);homeNote.setMaxLines(1);homeNote.setEllipsize(android.text.TextUtils.TruncateAt.END);panel.addView(homeNote,new LinearLayout.LayoutParams(-1,-2));}
        panel.setClickable(true);panel.setFocusable(true);panel.setContentDescription(active>=0?name(active)+", aktif. Bitir, önceki aktiviteye dön veya düzenle":"Aktivite seç");panel.setOnClickListener(v->{if(active>=0)editActiveTask();else show("cats");});panel.setOnLongClickListener(v->{if(active>=0){activeNoteDialog();return true;}return false;});add(panel,-2,2);
    }
    void show(String target){if(page.equals("calendar")&&scroll!=null&&!calendarJump)calendarScrollY=scroll.getScrollY();page=target;calendarGrid=null;calendarHeader=null;live=null;subtitle=null;ring=null;adjustValue=null;adjustPreview=null;rotaryRemainder=0;rotaryStreak=0;lastRotary=0;ScrollView sc=new ScrollView(this);scroll=sc;sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);sc.setBackgroundColor(Color.BLACK);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);int width=getResources().getConfiguration().screenWidthDp;int pad=Math.max(16,Math.round(width*.12f));body.setPadding(dp(pad),dp(15),dp(pad),dp(27));sc.addView(body,new ScrollView.LayoutParams(-1,-2));if(target.equals("calendar")){LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);calendarHeader=new LinearLayout(this);calendarHeader.setGravity(Gravity.CENTER_VERTICAL);calendarHeader.setPadding(dp(pad),dp(22),dp(pad),dp(2));root.addView(calendarHeader,new LinearLayout.LayoutParams(-1,-2));body.setPadding(dp(Math.max(12,Math.round(width*.09f))),dp(3),dp(Math.max(12,Math.round(width*.09f))),dp(32));root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);}else setContentView(sc);
      if(target.equals("home")){
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(calendarControl("▤",18,MUTED,"Günlük takvim",()->{historyOffset=0;calendarJump=true;show("calendar");}),new LinearLayout.LayoutParams(dp(32),-2));
        TextView brand=text("Ne yapıyorsun?",14,WHITE);brand.setMaxLines(2);head.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        head.addView(calendarControl("⋮",22,MUTED,"Diğer araçlar",this::homeMenu),new LinearLayout.LayoutParams(dp(32),-2));add(head,-2,0);
        if(active>=0)activePanel();
        categoryGrid();
        
      }
      else if(target.equals("cats")){
        title("Aktivite seç");categoryGrid();
        button("Geri",ACCENT,false,()->show("home"));
      }
      else if(target.equals("focus")){
        title(phaseName()+" · "+cycle+"/"+every);ring=new Ring();add(ring,Math.min(112,Math.round(width*.56f)),3);
        if(focusState==0){ring.setClickable(true);ring.setFocusable(true);ring.setContentDescription("Seans süresini ayarla");ring.setOnClickListener(v->openAdjust("Seans süresi",(int)Math.min(180,Math.max(1,duration/MIN)),180,"focus",n->{duration=remaining=n*MIN;}));add(text("Süreye dokun · ayarla",10,MUTED),-2,0);}
        pair(focusState==1?"Duraklat":focusState==2?"Devam":"Başlat",ACCENT,true,this::toggleFocus,"+1 dk",ACCENT,false,()->{
          long now=System.currentTimeMillis();if(advance(now,false)){show("focus");return;}if(duration<1440*MIN){duration+=MIN;if(focusState==1)deadline+=MIN;else remaining+=MIN;save();}refresh();});
        pair("Atla",ACCENT,false,()->{long now=System.currentTimeMillis();if(!advance(now,false))nextPhase(false,now);show("focus");},"Durdur",ACCENT,false,this::stopFocus);
        add(text(count+" tamamlanan seans",11,MUTED),-2,8);button("Geri",ACCENT,false,()->show("home"));
      }
      else if(target.equals("calendar")){showCalendar();}
      else if(target.equals("day")){showStats(width);}
      else if(target.equals("history")){showHistory();}
      else if(target.equals("entry")){showEntry();}
      else if(target.equals("adjust")){
        title(adjustLabel);
        adjustValue=text(adjustClock?adjustClockText():String.valueOf(adjustDraft),adjustClock?38:42,WHITE);add(adjustValue,-2,12);
        adjustPreview=text(adjustClock?adjustDateText():(adjustElapsed?"Dakika önce · çerçeveyi döndür":"Çerçeveyi döndür"),11,MUTED);add(adjustPreview,-2,3);
        pair("−",ACCENT,false,()->changeDraft(-1),"+",ACCENT,false,()->changeDraft(1));
        if(adjustClock||adjustElapsed)pair("−15",ACCENT,false,()->changeDraft(-15),"+15",ACCENT,false,()->changeDraft(15));if(adjustStartClock)button("Şimdi",ACCENT,false,()->{adjustMax=(int)((System.currentTimeMillis()-clockAnchor)/MIN);changeDraft(adjustMax-adjustDraft);});
        pair("İptal",ACCENT,false,()->show(adjustReturn),"Kaydet",ACCENT,true,()->{try{if(adjustAction!=null){adjustAction.set(adjustDraft);if(!save()){load();show(adjustReturn);return;}requestQuickSync();}show(adjustReturn);}catch(IllegalArgumentException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}});
      }
      else {title("Ayarlar");button("Telefonla eşitle",ACCENT,false,this::startSync);add(text(syncStatus,11,MUTED),-2,5);button("Otomatik eşitleme "+(autoSync?"açık":"kapalı"),ACCENT,autoSync,()->{autoSync=!autoSync;nextAutoSync=0;save();show("settings");});add(text("İki uygulama açıkken",10,MUTED),-2,4);button("Çalışma · "+work+" dk",ACCENT,false,()->number("Çalışma",work,180,v->{work=v;}));button("Kısa mola · "+rest+" dk",ACCENT,false,()->number("Kısa mola",rest,120,v->{rest=v;}));button("Uzun mola · "+longRest+" dk",ACCENT,false,()->number("Uzun mola",longRest,180,v->{longRest=v;}));button("Uzun mola "+(longOn?"açık":"kapalı"),ACCENT,false,()->{longOn=!longOn;save();show("settings");});button("Seans · "+every,ACCENT,false,()->number("Seans sayısı",every,12,v->{every=v;}));button("İş · "+name(workCat),ACCENT,false,()->categorySetting(true));button("Mola · "+name(restCat),ACCENT,false,()->categorySetting(false));button("Kayıtsız zaman · "+(reminderMinutes==0?"kapalı":reminderMinutes+" dk"),ACCENT,reminderMinutes>0,this::reminderSettings);button("Odak bildirimi "+(focusAlerts?"açık":"kapalı"),ACCENT,focusAlerts,()->{focusAlerts=!focusAlerts;save();if(focusAlerts)alertPermission();show("settings");});button("JSON dışa aktar",ACCENT,false,this::exportJson);add(text("WearTracker 3.1",11,MUTED),-2,12);button("Geri",ACCENT,false,()->show("home"));}
      refresh();
    }
    interface IntAction{void set(int value);}
    void openAdjust(String label,int initial,int max,String back,IntAction action){
        adjustElapsed=false;adjustClock=false;adjustStartClock=false;adjustMin=1;adjustLabel=label;adjustMax=max;adjustDraft=Math.max(adjustMin,Math.min(max,initial));adjustReturn=back;adjustAction=action;show("adjust");
    }
    void editElapsed(){
        long now=System.currentTimeMillis();if(advance(now,false)||active<0){show("home");return;}
        final int expectedCat=active;final long expectedStart=started;
        long earliest=Math.min(shiftDay(midnight(now),-7),midnight(started));
        for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&l.optLong("end")<=started)earliest=Math.max(earliest,l.optLong("end"));}
        clockAnchor=midnight(earliest);clockOriginal=started;
        adjustElapsed=true;adjustClock=true;adjustStartClock=true;
        adjustMin=(int)Math.max(0,(earliest-clockAnchor+MIN-1)/MIN);
        clockInitial=(int)((started-clockAnchor)/MIN);adjustMin=Math.min(adjustMin,clockInitial);
        adjustMax=(int)((now-clockAnchor)/MIN);adjustDraft=clockInitial;
        adjustLabel="Başlangıç";adjustReturn=page.equals("calendar")?"calendar":"home";
        adjustAction=minutes->{
            long savedAt=System.currentTimeMillis();
            if((focusState==1&&savedAt>=deadline)||active!=expectedCat||started!=expectedStart)throw new IllegalArgumentException("Kayıt değişti. Yeniden aç.");
            long candidate=minutes==clockInitial?clockOriginal:clockAnchor+minutes*MIN;
            if(candidate>savedAt)throw new IllegalArgumentException("Başlangıç gelecekte olamaz.");
            for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&overlap(candidate,savedAt,l.optLong("start"),l.optLong("end"))>0)throw new IllegalArgumentException("Önceki kayıtla çakışıyor.");
            }
            started=candidate;
        };
        show("adjust");
    }
    void changeDraft(int step){if(adjustStartClock)adjustMax=(int)((System.currentTimeMillis()-clockAnchor)/MIN);int next=Math.max(adjustMin,Math.min(adjustMax,adjustDraft+step));if(next==adjustDraft)return;adjustDraft=next;if(adjustValue!=null){adjustValue.setText(adjustClock?adjustClockText():String.valueOf(adjustDraft));if(adjustClock&&adjustPreview!=null)adjustPreview.setText(adjustDateText());adjustValue.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}}
    void number(String label,int initial,int max,IntAction action){
        if(focusState!=0){Toast.makeText(this,"Önce odak seansını durdur",Toast.LENGTH_SHORT).show();return;}
        openAdjust(label,initial,max,"settings",v->{action.set(v);cycle=Math.min(cycle,every);ready(phase);});
    }
    long midnight(long stamp){Calendar c=Calendar.getInstance();c.setTimeInMillis(stamp);c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);return c.getTimeInMillis();}
    long shiftDay(long stamp,int amount){Calendar c=Calendar.getInstance();c.setTimeInMillis(stamp);c.add(Calendar.DAY_OF_YEAR,amount);return c.getTimeInMillis();}
    long historyStart(){return shiftDay(midnight(System.currentTimeMillis()),historyOffset);}
    String stamp(long v,String pattern){return new java.text.SimpleDateFormat(pattern,new Locale("tr","TR")).format(new java.util.Date(v));}
    String clockAt(long v){return stamp(v,"HH:mm");}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    final int[] calendarHourDp={8,16,32,48,72};
    void calendarMove(int days){historyOffset=Math.max(-3650,Math.min(365,historyOffset+days));calendarJump=true;show("calendar");}
    void calendarDatePicker(){
        Calendar c=Calendar.getInstance();c.setTimeInMillis(historyStart());
        android.app.DatePickerDialog picker=new android.app.DatePickerDialog(this,(v,y,m,d)->{
            Calendar selected=Calendar.getInstance();selected.clear();selected.set(y,m,d,12,0);long target=midnight(selected.getTimeInMillis());long today=midnight(System.currentTimeMillis());int n=0;long s=today;
            while(s<target&&n<365){s=shiftDay(s,1);n++;}while(s>target&&n> -3650){s=shiftDay(s,-1);n--;}
            historyOffset=n;calendarJump=true;show("calendar");
        },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH));picker.show();
    }
    long calendarFirst(){return historyStart();}
    TextView calendarControl(String label,float size,int tint,String desc,Runnable run){
        TextView v=text(label,size,tint);v.setMinHeight(dp(40));v.setContentDescription(desc);v.setClickable(true);v.setFocusable(true);v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),null,bg(Color.WHITE,0,16)));v.setOnClickListener(w->{w.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);run.run();});return v;
    }
    void calendarMenu(){
        String[] options={active>=0?"Aktif kayıt · "+name(active):"Aktivite başlat","Yeni kayıt","Bugüne dön","Yakınlaştır","Uzaklaştır","24 saat görünümü","Geçmiş / liste","Odak","Rapor","Eşitle","Ayarlar"};
        new AlertDialog.Builder(this).setItems(options,(d,i)->{switch(i){
            case 0:show("home");break;
            case 1:newEntry();break;
            case 2:historyOffset=0;calendarJump=true;show("calendar");break;
            case 3:zoomCalendar(1);break;
            case 4:zoomCalendar(-1);break;
            case 5:calendarScale=0;calendarJump=true;save();show("calendar");break;
            case 6:show("history");break;
            case 7:show("focus");break;
            case 8:show("day");break;
            case 9:startSync();break;
            case 10:show("settings");break;
        }}).show();
    }
    void showCalendar(){
        String date=historyOffset==0?"Bugün":stamp(historyStart(),"d MMM");
        calendarHeader.addView(calendarControl("‹",23,MUTED,"Önceki gün",()->calendarMove(-1)),new LinearLayout.LayoutParams(dp(32),-2));
        TextView dateButton=calendarControl(date,13,WHITE,"Tarih seç: "+date,this::calendarDatePicker);dateButton.setMaxLines(1);dateButton.setEllipsize(android.text.TextUtils.TruncateAt.END);calendarHeader.addView(dateButton,new LinearLayout.LayoutParams(0,-2,1));
        calendarHeader.addView(calendarControl("›",23,MUTED,"Sonraki gün",()->calendarMove(1)),new LinearLayout.LayoutParams(dp(32),-2));
        calendarHeader.addView(calendarControl("⋮",21,ACCENT,"Takvim menüsü",this::calendarMenu),new LinearLayout.LayoutParams(dp(32),-2));
        calendarGrid=new CalendarGrid(calendarFirst(),1,calendarHourDp[calendarScale]);final CalendarGrid grid=calendarGrid;add(grid,24*calendarHourDp[calendarScale]+grid.headerDp+8,0);
        final ScrollView sc=scroll;final boolean jump=calendarJump;calendarJump=false;
        sc.post(()->{if(scroll!=sc||calendarGrid!=grid)return;if(jump){if(historyOffset==0&&calendarScale>0){long now=System.currentTimeMillis(),a=midnight(now),b=shiftDay(a,1);float y=grid.gridY(now,a,b);sc.scrollTo(0,Math.max(0,grid.getTop()+(int)y-sc.getHeight()/2));}else sc.scrollTo(0,0);}else sc.scrollTo(0,calendarScrollY);});
    }
    void zoomCalendar(int step){int next=Math.max(0,Math.min(calendarHourDp.length-1,calendarScale+step));if(next==calendarScale)return;calendarScale=next;calendarJump=true;save();show("calendar");}
    class CalendarGrid extends View{
        final long first;final int days,hourDp,headerDp;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float gutter;float downX,downY;boolean moved;
        CalendarGrid(long first,int days,int hourDp){super(WatchActivity.this);this.first=first;this.days=days;this.hourDp=hourDp;headerDp=days==7?23:7;gutter=dp(35);setContentDescription("Saat eksenli takvim. Kayıt veya boş zaman seçmek için dokun.");setClickable(true);}
        float gridY(long time,long a,long b){return dp(headerDp)+Math.max(0,Math.min(1f,(float)(time-a)/(b-a)))*dp(hourDp*24);}
        float colWidth(){return Math.max(1,(getWidth()-gutter)/days);}
        float left(int col){return gutter+col*colWidth();}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);long now=System.currentTimeMillis();float top=dp(headerDp),bottom=top+dp(24*hourDp),cw=colWidth();
            p.setStyle(Paint.Style.FILL);p.setColor(Color.BLACK);c.drawRect(gutter,top,getWidth(),bottom,p);
            p.setTextSize(dp(9));p.setTypeface(Typeface.DEFAULT);p.setTextAlign(Paint.Align.RIGHT);int labelEvery=hourDp<=8?3:hourDp<=16?2:1;
            for(int h=0;h<=24;h++){
                float y=top+dp(hourDp*h);p.setColor(0xff292929);p.setStrokeWidth(dp(0.6f));c.drawLine(gutter,y,getWidth(),y,p);
                if(hourDp>=32&&h<24){p.setColor(0xff141414);c.drawLine(gutter,y+dp(hourDp/2f),getWidth(),y+dp(hourDp/2f),p);}
                if(h%labelEvery==0){p.setColor(MUTED);c.drawText(String.format(Locale.US,"%02d:00",h),gutter-dp(3),Math.max(dp(9),y+dp(3)),p);}
            }
            for(int col=0;col<days;col++){
                long a=shiftDay(first,col),b=shiftDay(a,1);float x=left(col);
                if(days==7){p.setTextAlign(Paint.Align.CENTER);p.setColor(now>=a&&now<b?ACCENT:MUTED);p.setTextSize(dp(9));c.drawText(stamp(a,"d"),x+cw/2,dp(15),p);}
                p.setColor(0xff232323);c.drawLine(x,top,x,bottom,p);
                for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null)drawBlock(c,a,b,col,l.optLong("start"),l.optLong("end"),catIndex(l.optString("cat")),false,l.optLong("end")>now);}
                if(active>=0)drawBlock(c,a,b,col,started,Math.min(now,activeBoundary()),active,true,false);
                if(now>=a&&now<b){float y=gridY(now,a,b);p.setColor(0xffdf767b);p.setStrokeWidth(Math.max(1,dp(0.8f)));c.drawLine(x,y,x+cw,y,p);if(days==1)c.drawCircle(x,y,dp(2),p);}
            }
        }
        void drawBlock(Canvas c,long a,long b,int col,long start,long end,int ci,boolean running,boolean future){
            if(ci<0||overlap(start,end,a,b)<=0)return;float x=left(col)+dp(1),right=left(col+1)-dp(1),y=gridY(start,a,b),bottom=gridY(end,a,b);
            if(bottom-y<1)bottom=y+1;int tint=color(ci);p.setStyle(Paint.Style.FILL);p.setColor((future?0x14000000:0x2b000000)|(tint&0xffffff));c.drawRoundRect(x,y,right,bottom,dp(3),dp(3),p);
            p.setColor(tint);c.drawRoundRect(x,y,Math.min(right,x+dp(days==1?2:1)),bottom,dp(1),dp(1),p);
            if(running){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawRoundRect(x,y,right,bottom,dp(3),dp(3),p);p.setStyle(Paint.Style.FILL);}
            if(days==1&&bottom-y>=dp(12)){
                c.save();c.clipRect(x+dp(5),y,right-dp(2),bottom);p.setColor(tint);p.setTextAlign(Paint.Align.LEFT);p.setTextSize(dp(10));String label=name(ci)+(future?" · planlı":"");int n=p.breakText(label,true,Math.max(0,right-x-dp(8)),null);if(n>0)c.drawText(label.substring(0,n),x+dp(6),y+dp(11),p);
                if(bottom-y>=dp(25)){p.setColor(MUTED);p.setTextSize(dp(9));c.drawText(clockAt(Math.max(a,start))+"–"+clockAt(Math.min(b,end)),x+dp(6),y+dp(22),p);}c.restore();
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();moved=false;return true;
                case MotionEvent.ACTION_MOVE:if(Math.abs(e.getX()-downX)>ViewConfiguration.get(WatchActivity.this).getScaledTouchSlop()||Math.abs(e.getY()-downY)>ViewConfiguration.get(WatchActivity.this).getScaledTouchSlop())moved=true;return true;
                case MotionEvent.ACTION_CANCEL:moved=true;return true;
                case MotionEvent.ACTION_UP:if(!moved){performClick();tap(e.getX(),e.getY());}return true;
            }return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
        void tap(float x,float y){
            if(x<gutter)return;int col=Math.max(0,Math.min(days-1,(int)((x-gutter)/colWidth())));long a=shiftDay(first,col),b=shiftDay(a,1);
            
            if(y<dp(headerDp)||y>dp(headerDp+24*hourDp))return;long now=System.currentTimeMillis();long at=a+(long)((y-dp(headerDp))/(float)dp(24*hourDp)*(b-a));at=Math.min(b-1,Math.max(a,at));
            for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&l.optLong("start")<=at&&at<l.optLong("end")){editExisting(l.optString("id"));return;}}
            if(active>=0&&at>=started&&at<Math.min(now,activeBoundary())){editActiveTask();return;}
            long gapStart=a,gapEnd=b;for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l==null)continue;long s=l.optLong("start"),e=l.optLong("end");if(e<=at)gapStart=Math.max(gapStart,e);if(s>at)gapEnd=Math.min(gapEnd,s);}
            if(active>=0){if(at<started)gapEnd=Math.min(gapEnd,started);else if(at>=now)gapStart=Math.max(gapStart,now);}
            entryOpen=false;entryReturn="calendar";entryId=null;entryCat=catIds[recent().get(0)];entryNote="";entryStart=Math.max(gapStart,a+((at-a)/(15*MIN))*15*MIN);entryEnd=Math.min(gapEnd,entryStart+15*MIN);if(entryEnd<=entryStart){toast("Bu aralıkta boş zaman yok");return;}entryAnchor=midnight(entryStart);show("entry");
        }
    }
    void showHistory(){
        title("Zaman çizelgesi");long a=historyStart(),b=shiftDay(a,1),now=System.currentTimeMillis();
        add(text(historyOffset==0?"Bugün":stamp(a,"d MMM"),18,WHITE),-2,7);
        pair("‹",ACCENT,false,()->{historyOffset=Math.max(-3650,historyOffset-1);show("history");},"›",ACCENT,false,()->{historyOffset=Math.min(365,historyOffset+1);show("history");});
        button("+ Manuel kayıt",ACCENT,true,this::newEntry);
        java.util.ArrayList<JSONObject> list=new java.util.ArrayList<>();
        for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&overlap(a,b,l.optLong("start"),l.optLong("end"))>0)list.add(l);}
        list.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));
        add(new DayStrip(a,b,now,list),12,10);
        long cursor=a,elapsedEnd=Math.min(now,b);
        if(active>=0&&overlap(a,b,started,Math.min(now,activeBoundary()))>0){try{list.add(new JSONObject().put("id","@active").put("cat",catIds[active]).put("start",started).put("end",Math.min(now,activeBoundary())));}catch(JSONException ignored){}list.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));}
        for(JSONObject l:list){long from=Math.max(a,l.optLong("start")),to=Math.min(b,l.optLong("end"));if(from>cursor&&cursor<elapsedEnd)gapRow(cursor,Math.min(from,elapsedEnd));cursor=Math.max(cursor,to);int ci=catIndex(l.optString("cat"));final String id=l.optString("id");String label=clockAt(from)+"–"+clockAt(to)+"\n"+name(ci)+(id.equals("@active")?" · aktif":l.optLong("end")>now?" · planlı":"")+"\n"+compactTime(to-from);button(label,color(ci),id.equals("@active"),()->{if(id.equals("@active"))editActiveTask();else editExisting(id);});}
        if(cursor<elapsedEnd)gapRow(cursor,elapsedEnd);
        if(list.isEmpty()&&elapsedEnd<=a)add(text("Bu günde kayıt yok",12,MUTED),-2,10);
        button("Geri",ACCENT,false,()->show("home"));
    }
    void gapRow(long start,long end){if(end-start<MIN)return;button(clockAt(start)+"–"+clockAt(end)+"\nKayıtsız · "+compactTime(end-start),MUTED,false,()->{entryOpen=false;entryReturn="history";entryId=null;entryCat=catIds[recent().get(0)];entryStart=start;entryEnd=end;entryAnchor=midnight(start);entryNote="";show("entry");});}
    class DayStrip extends View{
        final long a,b,now;final java.util.ArrayList<JSONObject> list;final Paint p=new Paint(3);
        DayStrip(long a,long b,long now,java.util.ArrayList<JSONObject> list){super(WatchActivity.this);this.a=a;this.b=b;this.now=now;this.list=new java.util.ArrayList<>(list);setContentDescription("Günlük zaman dağılımı");}
        protected void onDraw(Canvas c){p.setColor(0xff252528);c.drawRoundRect(0,0,getWidth(),getHeight(),dp(4),dp(4),p);for(JSONObject l:list)segment(c,l.optLong("start"),l.optLong("end"),catIndex(l.optString("cat")));if(active>=0)segment(c,started,Math.min(now,activeBoundary()),active);}
        void segment(Canvas c,long start,long end,int ci){long s=Math.max(a,start),e=Math.min(b,end);if(e<=s)return;p.setColor(color(ci));float x=(float)(s-a)/(b-a)*getWidth(),y=(float)(e-a)/(b-a)*getWidth();c.drawRect(x,0,Math.max(x+1,y),getHeight(),p);}
    }
    JSONObject findEntry(String id){if(id==null)return null;for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&id.equals(l.optString("id")))return l;}return null;}
    void newEntry(){entryOpen=false;entryReturn=page.equals("calendar")?"calendar":page.equals("home")?"home":"history";long a=historyStart(),b=shiftDay(a,1),now=System.currentTimeMillis();entryId=null;entryCat=catIds[recent().get(0)];entryNote="";entryEnd=historyOffset==0?now:a+12*60*MIN;entryStart=Math.max(a,entryEnd-15*MIN);if(entryEnd<=entryStart)entryEnd=Math.min(b,entryStart+15*MIN);entryAnchor=midnight(entryStart);show("entry");}
    void editExisting(String id){entryOpen=false;entryReturn=page.equals("calendar")?"calendar":"history";JSONObject l=findEntry(id);if(l==null){toast("Kayıt bulunamadı");show("history");return;}entryId=id;entryCat=l.optString("cat");entryStart=l.optLong("start");entryEnd=l.optLong("end");entryAnchor=midnight(entryStart);entryNote=l.optString("note","");show("entry");}
    void editActiveTask(){
        long now=System.currentTimeMillis();if(advance(now,false)||active<0){show("home");return;}
        entryReturn=page.equals("calendar")?"calendar":page.equals("history")?"history":"home";
        entryId="@active";entryExpectedCat=catIds[active];entryExpectedStart=started;entryExpectedNote=activeNote;
        entryCat=entryExpectedCat;entryStart=started;entryEnd=0;entryOpen=true;entryNote=activeNote;entryAnchor=midnight(entryStart);show("entry");
    }
    boolean isActiveEntry(){return "@active".equals(entryId);}
    boolean activeEntryMatches(){return active>=0&&started==entryExpectedStart&&catIds[active].equals(entryExpectedCat)&&activeNote.equals(entryExpectedNote);}
    void taskQuick(boolean start,int delta){
        long now=System.currentTimeMillis(),at=start?entryStart:entryOpen?now:entryEnd;
        if(delta==Integer.MIN_VALUE){
            long limit=start?(entryOpen?now:entryEnd):now,last=0;
            for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&!l.optString("id").equals(entryId)&&l.optLong("end")<=limit)last=Math.max(last,l.optLong("end"));}
            if(last==0){toast("Önceki kayıt bulunamadı");return;}at=last;
        }else if(delta==Integer.MAX_VALUE)at=now;else at+=delta*MIN;
        if(start)entryStart=at;else{entryEnd=at;entryOpen=false;}
        show("entry");
    }
    void taskShortcuts(boolean start){
        pair("Son",ACCENT,false,()->taskQuick(start,Integer.MIN_VALUE),"Şimdi",ACCENT,false,()->taskQuick(start,Integer.MAX_VALUE));
        pair("−30",ACCENT,false,()->taskQuick(start,-30),"+30",ACCENT,false,()->taskQuick(start,30));
        pair("−15",ACCENT,false,()->taskQuick(start,-15),"+15",ACCENT,false,()->taskQuick(start,15));
    }
    void saveActiveEntry(){
        long now=System.currentTimeMillis();advance(now,false);
        if(!activeEntryMatches()){toast("Aktif kayıt değişti; yeniden aç.");show(entryReturn);return;}
        int ci=catIndex(entryCat);long until=entryOpen?now:entryEnd;
        if(ci<0||entryStart>now||(!entryOpen&&until<=entryStart)){toast("Başlangıç ve bitişi kontrol et.");return;}
        for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&(overlap(entryStart,until,l.optLong("start"),l.optLong("end"))>0||(entryOpen&&l.optLong("start")<=now&&l.optLong("end")>now))){toast("Başka kayıtla çakışıyor.");return;}}
        try{
            if(!entryOpen){java.util.ArrayList<JSONObject> next=new java.util.ArrayList<>();for(int k=0;k<logs.length();k++)if(logs.optJSONObject(k)!=null)next.add(logs.optJSONObject(k));
                next.add(new JSONObject().put("id",UUID.randomUUID().toString()).put("cat",entryCat).put("start",entryStart).put("end",entryEnd).put("note",entryNote));next.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));logs=new JSONArray(next);}
            if(focusState==1&&(!entryOpen||ci!=active)){remaining=Math.max(0,deadline-now);focusState=2;deadline=0;}
            active=entryOpen?ci:-1;started=entryOpen?entryStart:0;activeNote=entryOpen?entryNote:"";
            if(!save()){load();toast("Kayıt saklanamadı.");return;}requestQuickSync();show(entryReturn);
        }catch(JSONException ex){load();toast("Kayıt oluşturulamadı.");}
    }
    void deleteActiveTask(){
        new AlertDialog.Builder(this).setMessage("Aktif görev girişi tamamen silinsin mi? Süre kaydedilmez.").setNegativeButton("İptal",null).setPositiveButton("Sil",(d,w)->{
            if(!activeEntryMatches()){toast("Aktif kayıt değişti.");show(entryReturn);return;}
            if(focusState==1){remaining=Math.max(0,deadline-System.currentTimeMillis());focusState=2;deadline=0;}
            active=-1;started=0;activeNote="";if(!save()){load();return;}requestQuickSync();show(entryReturn);
        }).show();
    }
    void showEntry(){
        boolean activeDraft=isActiveEntry();
        title(activeDraft?"Aktif görev":entryId==null?"Yeni kayıt":"Görevi düzenle");
        button(name(catIndex(entryCat)),color(catIndex(entryCat)),true,()->new AlertDialog.Builder(this).setTitle("Görev").setSingleChoiceItems(NAMES,catIndex(entryCat),(d,i)->{entryCat=catIds[i];d.dismiss();show("entry");}).setNegativeButton("İptal",null).show());
        button("Başlangıç\n"+stamp(entryStart,"d MMM HH:mm"),ACCENT,false,()->editClock(true));taskShortcuts(true);
        button(entryOpen?"+ Bitiş ekle":"Bitiş\n"+stamp(entryEnd,"d MMM HH:mm"),ACCENT,false,()->editClock(false));
        if(activeDraft&&!entryOpen)button("Bitişi temizle",ACCENT,false,()->{entryOpen=true;entryEnd=0;show("entry");});
        taskShortcuts(false);
        add(text(entryOpen?"Devam ediyor · "+compactTime(System.currentTimeMillis()-entryStart):entryEnd>entryStart?compactTime(entryEnd-entryStart):"Bitiş başlangıçtan sonra olmalı",12,MUTED),-2,6);
        button(entryNote.isEmpty()?"Not ekle":"Not · "+(entryNote.length()>24?entryNote.substring(0,24)+"…":entryNote),ACCENT,false,this::editNote);
        pair("İptal",ACCENT,false,()->show(entryReturn),"Bitti",ACCENT,true,()->{if(activeDraft)saveActiveEntry();else saveEntry();});
        if(activeDraft){
            button("Bitir · şimdi",ACCENT,false,()->{entryEnd=System.currentTimeMillis();entryOpen=false;saveActiveEntry();});
            int prev=previousCategory();if(prev>=0)button("Önceki · "+name(prev),ACCENT,false,()->{if(!activeEntryMatches()){toast("Aktif kayıt değişti");return;}new AlertDialog.Builder(this).setMessage("Taslak değişiklikler kaydedilmeden önceki aktiviteye dönülsün mü?").setNegativeButton("İptal",null).setPositiveButton("Dön",(d,w)->{if(activeEntryMatches())choose(prev);else toast("Aktif kayıt değişti");}).show();});
            button("Görev girişini sil",0xffff9c9c,false,this::deleteActiveTask);
        }else if(entryId!=null)button("Görev girişini sil",0xffff9c9c,false,()->new AlertDialog.Builder(this).setMessage("Bu kayıt silinsin mi?").setNegativeButton("İptal",null).setPositiveButton("Sil",(d,w)->deleteEntry()).show());
    }

    void editNote(){EditText e=new EditText(this);e.setText(entryNote);e.setHint("Not");e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(250)});new AlertDialog.Builder(this).setTitle("Not").setView(e).setNegativeButton("İptal",null).setNeutralButton("Sesle",(d,w)->voiceNote("entry")).setPositiveButton("Kaydet",(d,w)->{entryNote=e.getText().toString();show("entry");}).show();}
    String adjustClockText(){return clockAt((adjustStartClock?clockAnchor:entryAnchor)+adjustDraft*MIN);}
    String adjustDateText(){long at=(adjustStartClock?clockAnchor:entryAnchor)+adjustDraft*MIN;return adjustStartClock?(midnight(at)==midnight(System.currentTimeMillis())?"Bugün":stamp(at,"d MMM"))+" · "+compactTime(System.currentTimeMillis()-at)+" önce":stamp(at,"d MMM")+" · Çerçeveyi döndür";}
    void editClock(boolean start){long value=start?entryStart:entryOpen?System.currentTimeMillis():entryEnd;entryAnchor=shiftDay(midnight(Math.min(entryStart,value)),-7);adjustElapsed=false;adjustClock=true;adjustStartClock=false;adjustMin=0;adjustMax=Math.max(20160,(int)Math.max(0,(value-entryAnchor)/MIN)+10080);adjustDraft=(int)Math.max(0,(value-entryAnchor)/MIN);final int initial=adjustDraft;adjustLabel=start?"Başlangıç":"Bitiş";adjustReturn="entry";adjustAction=m->{long chosen=m==initial?value:entryAnchor+m*MIN;if(start)entryStart=chosen;else{entryEnd=chosen;entryOpen=false;}};show("adjust");}
    void saveEntry(){
        long now=System.currentTimeMillis();advance(now,false);
        if(entryEnd<=entryStart||catIndex(entryCat)<0){toast("Başlangıç, bitiş ve kategoriyi kontrol et.");return;}
        if(entryId!=null&&findEntry(entryId)==null){toast("Kayıt değişti.");show(entryReturn);return;}
        if(active>=0&&entryStart<Math.min(now,activeBoundary())&&entryEnd>started){toast("Aktif kayıtla çakışıyor.");return;}
        java.util.ArrayList<JSONObject> next=new java.util.ArrayList<>();
        for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l==null||l.optString("id").equals(entryId))continue;if(overlap(entryStart,entryEnd,l.optLong("start"),l.optLong("end"))>0){toast("Başka kayıtla çakışıyor.");return;}next.add(l);}
        try{next.add(new JSONObject().put("id",entryId==null?UUID.randomUUID().toString():entryId).put("cat",entryCat).put("start",entryStart).put("end",entryEnd).put("note",entryNote));next.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));JSONArray previous=logs;logs=new JSONArray(next);if(!save()){logs=previous;return;}requestQuickSync();show(entryReturn);}catch(JSONException e){toast("Kayıt oluşturulamadı.");}
    }
    void deleteEntry(){JSONArray previous=logs,next=new JSONArray();for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&!l.optString("id").equals(entryId))next.put(l);}logs=next;if(!save()){logs=previous;return;}requestQuickSync();show(entryReturn);}
    String compactTime(long ms){long minutes=Math.max(0,ms)/MIN;return minutes>=60?(minutes/60)+"sa "+(minutes%60)+"dk":minutes>0?minutes+" dk":(Math.max(0,ms)/1000)+" sn";}
    long periodStart(int days,long now){Calendar cal=Calendar.getInstance();cal.setTimeInMillis(now);cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);cal.add(Calendar.DAY_OF_YEAR,1-days);return cal.getTimeInMillis();}
    static long overlap(long start,long end,long from,long to){return Math.max(0,Math.min(end,to)-Math.max(start,from));}
    long[] stats(long from,long now){long[] values=new long[NAMES.length];for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l==null)continue;try{int c=catIndex(l.optString("cat"));if(c>=0&&c<values.length)values[c]+=overlap(l.optLong("start"),l.optLong("end"),from,now);}catch(Exception ignored){}}if(active>=0)values[active]+=overlap(started,Math.min(now,activeBoundary()),from,now);return values;}
    void showStats(int width){
        title("İstatistik");
        statsDays=1;
        long now=System.currentTimeMillis(),from=periodStart(statsDays,now),budget=Math.max(0,now-from);long[] values=stats(from,now);long total=0;for(long v:values)total+=v;
        add(new StatsRing(values,total,budget),Math.min(126,Math.round(width*.62f)),8);
        int pct=budget>0?(int)Math.round(Math.min(1d,(double)total/budget)*100):0;
        add(text("Kapsama %"+pct+" · "+(statsDays==1?"Bugün":"Son "+statsDays+" gün"),11,MUTED),-2,4);
        add(text("Kayıtsız "+compactTime(Math.max(0,budget-total)),12,WHITE),-2,5);
        if(total==0)add(text("Bu aralıkta kayıt yok",12,MUTED),-2,10);
        java.util.ArrayList<Integer> sorted=new java.util.ArrayList<>();for(int i=0;i<values.length;i++)if(values[i]>0)sorted.add(i);sorted.sort((x,y)->Long.compare(values[y],values[x]));
        final long sum=total;
        for(int index:sorted){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setOrientation(LinearLayout.HORIZONTAL);
            TextView label=text(name(index),12,reportColor(color(index)));label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setMaxLines(2);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            TextView value=text(compactTime(values[index]),11,WHITE);row.addView(value,new LinearLayout.LayoutParams(-2,-2));add(row,-2,12);
            final float share=sum>0?(float)values[index]/sum:0;
            View bar=new View(this){final Paint paint=new Paint(3);@Override protected void onDraw(Canvas canvas){paint.setColor(0xff242426);canvas.drawRoundRect(0,0,getWidth(),getHeight(),dp(2),dp(2),paint);paint.setColor(reportColor(color(index)));canvas.drawRoundRect(0,0,getWidth()*share,getHeight(),dp(2),dp(2),paint);}};add(bar,4,5);
        }
        if(statsDays==1)showGoals(values);button("Geri",ACCENT,false,()->show("home"));
    }
    void showGoals(long[] values){if(syncedCats==null)return;boolean head=false;for(int i=0;i<syncedCats.length();i++){JSONObject c=syncedCats.optJSONObject(i);if(c==null)continue;double goal=c.optDouble("goal",0);if(goal<=0)continue;int k=catIndex(c.optString("id"));if(k<0)continue;if(!head){add(text("Günlük hedefler",13,WHITE),-2,16);head=true;}long target=Math.round(goal*MIN);boolean max=c.optString("goalType").equals("max");boolean met=max?values[k]<=target:values[k]>=target;add(text(name(k)+" · "+(max?"en çok":"en az")+"\n"+compactTime(values[k])+" / "+compactTime(target)+(met?" ✓":""),12,color(k)),-2,8);}}
    class StatsRing extends View{
        final long[] values;final long total,budget;final Paint p=new Paint(3);
        StatsRing(long[] values,long total,long budget){super(WatchActivity.this);this.values=values;this.total=total;this.budget=budget;setContentDescription("Kayıtlı süre "+compactTime(total));}
        @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(8);if(r<=0)return;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(12));p.setStrokeCap(Paint.Cap.BUTT);p.setColor(0xff252528);c.drawCircle(x,y,r,p);
            float angle=-90;long denominator=Math.max(1,Math.max(total,budget));for(int i=0;i<values.length;i++){float sweep=360f*values[i]/denominator;if(sweep<=0)continue;p.setColor(reportColor(color(i)));c.drawArc(x-r,y-r,x+r,y+r,angle,sweep,false,p);angle+=sweep;}
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setColor(WHITE);p.setTextSize(dp(18));p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));c.drawText(compactTime(total),x,y+dp(2),p);p.setColor(MUTED);p.setTextSize(dp(10));p.setTypeface(Typeface.DEFAULT);c.drawText("Kayıtlı",x,y+dp(17),p);
        }
    }
    void categorySetting(boolean isWork){if(focusState!=0){Toast.makeText(this,"Önce seansı durdur",Toast.LENGTH_SHORT).show();return;}new AlertDialog.Builder(this).setTitle(isWork?"Çalışma kategorisi":"Mola kategorisi").setSingleChoiceItems(NAMES,isWork?workCat:restCat,(dialog,which)->{if(isWork)workCat=which;else restCat=which;save();dialog.dismiss();show("settings");}).setNegativeButton("İptal",null).show();}
    void refresh(){if(live!=null)live.setText(active>=0?fmt(System.currentTimeMillis()-started):"00:00:00");if(ring!=null)ring.invalidate();if(calendarGrid!=null)calendarGrid.invalidate();}
    class Ring extends View{final Paint p=new Paint(3);Ring(){super(WatchActivity.this);}protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(6);long left=focusState==1?Math.max(0,deadline-System.currentTimeMillis()):remaining;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(6));p.setColor(0xff252528);c.drawCircle(x,y,r,p);p.setColor(WHITE);p.setStrokeCap(Paint.Cap.ROUND);c.drawArc(x-r,y-r,x+r,y+r,-90,360f*Math.min(1f,(float)left/Math.max(1,duration)),false,p);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(26));c.drawText(countdown(left),x,y-(p.ascent()+p.descent())/2,p);}}
    int catIndex(String id){for(int i=0;i<catIds.length;i++)if(catIds[i].equals(id))return i;return -1;}
    JSONArray categoryJson()throws JSONException{
        if(syncedCats!=null)return syncedCats;JSONArray a=new JSONArray();
        for(int i=0;i<NAMES.length;i++)a.put(new JSONObject().put("id",catIds[i]).put("name",NAMES[i]).put("color",COLORS[i]).put("desc","").put("goal",0).put("goalType","min"));
        return a;
    }
    void applyCats(JSONArray a)throws JSONException{
        if(a.length()==0||a.length()>1000)throw new JSONException("Geçersiz kategoriler");
        String[] ids=new String[a.length()],names=new String[a.length()],colors=new String[a.length()];java.util.HashSet<String> seen=new java.util.HashSet<>();
        for(int i=0;i<a.length();i++){JSONObject c=a.getJSONObject(i);ids[i]=c.getString("id");names[i]=c.getString("name");colors[i]=c.getString("color");if(!seen.add(ids[i])||!colors[i].matches("#[0-9a-fA-F]{6}")||names[i].trim().isEmpty())throw new JSONException("Geçersiz kategori");}
        catIds=ids;NAMES=names;COLORS=colors;syncedCats=a;
    }
    JSONObject snapshot()throws JSONException{
        JSONObject o=new JSONObject().put("version",1).put("cats",categoryJson()).put("logs",logs);
        if(active>=0)o.put("active",new JSONObject().put("cat",catIds[active]).put("start",started).put("note",activeNote));else o.put("active",JSONObject.NULL);
        return o;
    }
    long activeBoundary(){long end=Long.MAX_VALUE;if(active>=0)for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&l.optLong("start")>=started)end=Math.min(end,l.optLong("start"));}return end;}
    boolean plannedNow(long now){for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null&&l.optLong("start")<=now&&now<l.optLong("end"))return true;}return false;}
    void syncMessage(String s){syncStatus=s;if(!quietSync){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}if(page.equals("settings"))show("settings");}
    void failSync(String token,String message){if(token.equals(syncToken)){syncToken=null;syncMessage(message);}}
    SharedPreferences syncQueue(){return getSharedPreferences("wear_sync_queue",MODE_PRIVATE);}
    void clearPending(){syncQueue().edit().remove("request").commit();}
    void maybeAutoSync(){long now=System.currentTimeMillis();if(!autoSync||!syncVisible||syncToken!=null||focusState==1||!(page.equals("home")||page.equals("day")||page.equals("calendar"))||now<nextAutoSync)return;nextAutoSync=now+30000;startSync(true);}
    void startSync(){startSync(false);}
    void startSync(boolean quiet){
        if(syncToken!=null){if(!quiet){quietSync=false;Toast.makeText(this,"Eşitleme devam ediyor.",Toast.LENGTH_SHORT).show();}return;}
        quietSync=quiet;advance(System.currentTimeMillis(),false);
        if(focusState==1){syncMessage("Önce Odak seansını duraklat.");return;}
        try{
            String pending=syncQueue().getString("request",null);JSONObject req;
            if(pending!=null){req=new JSONObject(pending);}else{req=new JSONObject().put("token",UUID.randomUUID().toString()).put("state",snapshot()).put("base",syncBase==null?JSONObject.NULL:syncBase);}
            syncBefore=req.getJSONObject("state").toString();final String token=req.getString("token");syncToken=token;
            byte[] data=SyncWire.encode(req);
            if(pending==null&&!syncQueue().edit().putString("request",req.toString()).commit())throw new IllegalStateException("Eşitleme sırası kaydedilemedi.");
            syncMessage("Telefon uygulamasını açık tut.");
            Wearable.getNodeClient(this).getConnectedNodes().addOnSuccessListener(nodes->{
                if(!token.equals(syncToken)||!syncVisible)return;
                java.util.ArrayList<Node> near=new java.util.ArrayList<>();for(Node n:nodes)if(n.isNearby())near.add(n);
                if(near.size()==1)syncNode=near.get(0).getId();else if(near.isEmpty()&&nodes.size()==1)syncNode=nodes.get(0).getId();else{failSync(token,"Telefon bulunamadı veya birden fazla cihaz bağlı.");return;}
                Wearable.getMessageClient(this).sendMessage(syncNode,SyncWire.REQUEST,data).addOnFailureListener(e->failSync(token,"Telefon bağlantısı kurulamadı."));
            }).addOnFailureListener(e->failSync(token,"Telefon bulunamadı."));
            handler.postDelayed(()->failSync(token,"Yanıt alınamadı. İki uygulamayı açık tutup tekrar dene."),20000);
        }catch(Exception e){syncToken=null;syncMessage(String.valueOf(e.getMessage()));}
    }
    void onSyncResponse(MessageEvent e){
        if(!syncVisible||!SyncWire.RESPONSE.equals(e.getPath())||syncToken==null||!e.getSourceNodeId().equals(syncNode))return;
        try{
            JSONObject reply=SyncWire.decode(e.getData());if(!syncToken.equals(reply.optString("token")))return;
            if(!reply.optBoolean("ok")){clearPending();failSync(syncToken,reply.optString("error","Eşitleme başarısız."));return;}
            if(focusState==1||page.equals("entry")||page.equals("adjust")){failSync(syncToken,"Düzenleme bitince eşitleme sürdürülecek.");return;}
            JSONObject state=reply.getJSONObject("state");JSONObject mergedState=state;if(!snapshot().toString().equals(syncBefore)){mergedState=WatchMerge.rebase(new JSONObject(syncBefore),snapshot(),state,System.currentTimeMillis());}JSONArray incoming=mergedState.getJSONArray("logs"),cats=mergedState.getJSONArray("cats");
            JSONObject a=mergedState.optJSONObject("active");
            java.util.HashSet<String> ids=new java.util.HashSet<>();for(int i=0;i<cats.length();i++)ids.add(cats.getJSONObject(i).getString("id"));
            if(a!=null&&!ids.contains(a.getString("cat")))throw new JSONException("Aktif kategori geçersiz");
            long prev=Long.MIN_VALUE;for(int i=0;i<incoming.length();i++){JSONObject l=incoming.getJSONObject(i);long start=l.getLong("start"),end=l.getLong("end");if(!ids.contains(l.getString("cat"))||start<prev||end<=start)throw new JSONException("Geçersiz kayıt sırası");prev=end;}
            String oldSnapshot=snapshot().toString();String wc=catIds[workCat],rc=catIds[restCat];applyCats(cats);workCat=safeCat(catIndex(wc),safeCat(catIndex("c6"),0));restCat=safeCat(catIndex(rc),safeCat(catIndex("c12"),0));
            logs=incoming;active=a==null?-1:catIndex(a.getString("cat"));started=a==null?0:a.getLong("start");activeNote=a==null?"":a.optString("note","");
            syncBase=new JSONObject(state.toString());if(!save()){load();syncToken=null;syncMessage("Saatte kayıt saklanamadı. Tekrar eşitle.");return;}clearPending();syncToken=null;syncMessage("Telefonla eşitlendi.");if(!quietSync||!oldSnapshot.equals(snapshot().toString()))show(page.equals("adjust")||page.equals("entry")?"home":page);if(mergedState!=state)requestQuickSync();
        }catch(Exception ex){syncToken=null;syncMessage("Eşitleme yanıtı geçersiz: "+ex.getMessage());}
    }
    void exportJson(){try{export=snapshot().toString();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"weartracker-watch.json");startActivityForResult(i,90);}catch(Exception e){Toast.makeText(this,"Dosya seçici bulunamadı",Toast.LENGTH_LONG).show();}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==91){String target=voiceTarget;voiceTarget="";if(result==RESULT_OK&&data!=null){java.util.ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()){String n=words.get(0);if(n.length()>250)n=n.substring(0,250);if(target.equals("active")&&active==voiceCat&&started==voiceStart&&active>=0){activeNote=n;save();show("home");}else if(target.equals("entry")&&page.equals("entry")){entryNote=n;show("entry");}else toast("Kayıt değişti; not eklenmedi.");}}return;}if(req==90&&result==RESULT_OK&&data!=null&&export!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IllegalStateException();out.write(export.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"Yedek kaydedildi",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Yedek kaydedilemedi",Toast.LENGTH_LONG).show();}}}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){if(scroll!=null&&e.getAction()==MotionEvent.ACTION_SCROLL&&e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)){float delta=e.getAxisValue(MotionEvent.AXIS_SCROLL);if(delta!=0){if(page.equals("adjust")){rotaryRemainder-=delta;int steps=(int)rotaryRemainder;if(steps!=0){rotaryRemainder-=steps;long at=android.os.SystemClock.elapsedRealtime();rotaryStreak=at-lastRotary<140?Math.min(12,rotaryStreak+1):0;lastRotary=at;int multiplier=adjustClock?(rotaryStreak>=7?15:rotaryStreak>=3?5:1):1;changeDraft(Math.max(-5,Math.min(5,steps))*multiplier);}return true;}scroll.scrollBy(0,Math.round(-delta*ViewConfiguration.get(this).getScaledVerticalScrollFactor()));return true;}}return super.dispatchGenericMotionEvent(e);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(!page.equals("entry")&&!page.equals("adjust"))show("home");}
    @Override public void onBackPressed(){if(page.equals("adjust"))show(adjustReturn);else if(page.equals("entry"))show(entryReturn);else if(!page.equals("home"))show("home");else super.onBackPressed();}
}