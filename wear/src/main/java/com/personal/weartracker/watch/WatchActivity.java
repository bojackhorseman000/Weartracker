package com.personal.weartracker.watch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import com.google.android.gms.wearable.*;
import com.personal.weartracker.sync.SyncWire;
import com.personal.weartracker.sync.MergeEngine;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import java.util.UUID;

public class WatchActivity extends Activity {
    static final long MIN=60000L;
    static final int WHITE=0xfff3f6f4, MUTED=0xffa9b5b1, ACCENT=0xffbce3d4;
    static final int SURFACE=0xff161b1a, SELECTED=0xff1c2b25, ON_ACCENT=0xff10241d;
    String[] NAMES={"Uyku","Kişisel Bakım","Yeme-İçme","Ev İşleri","Dış İşler","Ulaşım","Ders / Okul","Öğrenme","Üretken","Fiziksel Aktivite","Sosyal","Eğlence","Dinlenme","Amaçsız","Bekleme"};
    String[] COLORS={"#cfd9e2","#e2f4db","#faf3d8","#e4dbd0","#fbe4d8","#e9e9e9","#d1e5d0","#cdeae6","#d6d4ea","#e2d1ea","#d9ecf9","#f8d3df","#f0eeec","#f8d5d3","#d6d6d6"};
    String[] catIds={"c0","c1","c2","c3","c4","c5","c6","c7","c8","c9","c10","c11","c12","c13","c14"};
    JSONArray syncedCats=null,syncConflicts=new JSONArray(); JSONObject syncBase=null; String activeNote="",syncToken=null,syncBefore=null,syncNode=null,syncStatus="Henüz eşitlenmedi"; boolean syncVisible=false,autoSync=true,quietSync=false; long nextAutoSync=0,lastSyncAt=0,syncAttempt=0; String appliedSyncToken="";
    
    final Handler handler=new Handler(Looper.getMainLooper());
    SharedPreferences store; JSONArray logs=new JSONArray(); int active=-1, phase=0, focusState=0, count=0, cycle=0, work=25, rest=5, longRest=30, workCat=6, restCat=12, every=4;
    long started=0, deadline=0, remaining=25*MIN, duration=25*MIN; boolean longOn=true; String page="home";
    LinearLayout body; ScrollView scroll; TextView live,subtitle,adjustValue; Ring ring; String export;
    TextView syncStatusView, lastSyncView;
    TextView entryStartView, entryEndView, entryDurationView, entryProblemView, entryFitView;
    TextView entryFinishView, entryClearView, entryDeleteView;
    EntryTimes.Gap entryFit;
    boolean entryStale, entryStartedFromTimer;
    String entryInitial="", undoExpected="";
    JSONArray undoLogs;
    String undoCat, undoNote;
    long undoStarted, undoUntil;
    int adjustInitial;
    long undoIdle;
    final java.util.Map<String,Integer> pageScroll=new java.util.HashMap<>();
    TextView undoView;

    int statsDays=1,adjustDraft=1,adjustMin=1,adjustMax=180;
    final java.util.LinkedHashSet<String> favorites=new java.util.LinkedHashSet<>();
    int historyOffset=0,calendarScale=2,calendarScrollY=0; boolean calendarJump=true; int reminderMinutes=0; long idleSince=0; boolean focusAlerts=false; TextView homeNote; String voiceTarget=""; String entryReturn="history"; CalendarGrid calendarGrid; LinearLayout calendarHeader; String entryId=null,entryCat="",entryNote="",entryExpectedCat="",entryExpectedNote="",entryOriginal=""; long entryExpectedStart=0; boolean entryOpen=false; long entryStart=0,entryEnd=0,entryAnchor=0; TextView adjustPreview,adjustError; boolean adjustClock=false,adjustingStart=false; Long adjustExactTime; int entryScrollY; long lastRotary=0; int rotaryStreak=0; String adjustLabel="",adjustReturn="settings"; IntAction adjustAction; float rotaryRemainder=0;
    final Runnable ticker=new Runnable(){public void run(){WatchVibration.deliverIfDue(WatchActivity.this);boolean changed=advance(System.currentTimeMillis(),true);if(changed){if(isEditing()){if(isActiveEntry()&&(page.equals("entry")||adjustReturn.equals("entry")))entryStale=!activeEntryMatches();if(page.equals("entry"))updateEntry();}else show(page);}refresh();WatchSync.drain(WatchActivity.this);WatchSync.maybeRetry(WatchActivity.this);handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);store=getSharedPreferences("native_watch_v1",MODE_PRIVATE);load();advance(System.currentTimeMillis(),false);if(!store.contains("state")||!WatchAlerts.state(this).optBoolean("syncV2Migrated",false)||idleSince<=0&&active<0){if(active<0)idleSince=System.currentTimeMillis();save();}WatchAlerts.schedule(this);}
    @Override protected void onResume(){super.onResume();syncVisible=true;WatchSync.attach(this);load();if(!isEditing())show(page);else if(page.equals("entry"))updateEntry();WatchVibration.schedule(this);handler.removeCallbacks(ticker);handler.post(ticker);WatchSync.catchUp(this);WatchSync.kick(this,false,true);}
    @Override protected void onPause(){syncVisible=false;handler.removeCallbacks(ticker);WatchSync.detach(this);super.onPause();}
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int color(int i){return i>=0&&i<COLORS.length?Color.parseColor(COLORS[i]):ACCENT;}
    String name(int i){return i>=0&&i<NAMES.length?NAMES[i]:"Aktivite seç";}
    int safeCat(int i,int fallback){return i>=0&&i<NAMES.length?i:fallback;}
    void load(){try{favorites.clear();JSONObject o=new JSONObject(store.getString("state","{}"));syncBase=o.optJSONObject("syncBase");syncConflicts=o.optJSONArray("conflicts");if(syncConflicts==null)syncConflicts=new JSONArray();lastSyncAt=o.optLong("lastSyncAt",0);syncStatus=WatchSync.queue(this).getString("status",o.optString("syncStatus",lastSyncAt>0?"Telefonla eşitlendi.":"Bağlantı bekleniyor"));appliedSyncToken=o.optString("appliedSyncToken","");reminderMinutes=Math.max(0,Math.min(180,o.optInt("reminderMinutes",0)));idleSince=o.optLong("idleSince",0);focusAlerts=o.optBoolean("focusAlerts",false);calendarScale=Math.max(0,Math.min(4,o.optInt("calendarScale",2)));autoSync=!o.optBoolean("syncV2Migrated",false)||o.optBoolean("autoSync",true);JSONArray fav=o.optJSONArray("favorites");if(fav!=null)for(int i=0;i<fav.length();i++)favorites.add(fav.optString(i));syncedCats=o.optJSONArray("cats");if(syncedCats!=null)applyCats(syncedCats);activeNote=o.optString("activeNote","");logs=o.optJSONArray("logs");if(logs==null)logs=new JSONArray();active=safeCat(o.optInt("active",-1),-1);started=o.optLong("started",0);if(started<=0||started>System.currentTimeMillis())active=-1;phase=Math.max(0,Math.min(2,o.optInt("phase")));focusState=Math.max(0,Math.min(2,o.optInt("focusState")));deadline=o.optLong("deadline");work=Math.max(1,Math.min(180,o.optInt("work",25)));rest=Math.max(1,Math.min(120,o.optInt("rest",5)));longRest=Math.max(1,Math.min(180,o.optInt("longRest",30)));every=Math.max(1,Math.min(12,o.optInt("every",4)));longOn=o.optBoolean("longOn",true);duration=Math.max(MIN,o.optLong("duration",phaseMinutes()*MIN));remaining=Math.max(0,Math.min(duration,o.optLong("remaining",duration)));count=Math.max(0,o.optInt("count"));cycle=Math.max(0,Math.min(every,o.optInt("cycle")));workCat=safeCat(o.optInt("workCat",6),safeCat(6,0));restCat=safeCat(o.optInt("restCat",12),safeCat(12,0));if(focusState==1&&deadline<=0){focusState=0;deadline=0;remaining=duration;}}catch(Exception e){Toast.makeText(this,"Kayıt okunamadı",Toast.LENGTH_LONG).show();}}
    boolean save(){try{JSONObject previous=WatchAlerts.state(this);JSONObject o=new JSONObject();if(active<0&&idleSince<=0)idleSince=System.currentTimeMillis();if(active>=0)idleSince=0;o.put("reminderMinutes",reminderMinutes);o.put("idleSince",idleSince);o.put("focusAlerts",focusAlerts);o.put("logs",logs);o.put("autoSync",autoSync);o.put("syncV2Migrated",true);o.put("calendarScale",calendarScale);JSONArray fav=new JSONArray();for(String id:favorites)fav.put(id);o.put("favorites",fav);o.put("cats",categoryJson());o.put("syncBase",syncBase==null?JSONObject.NULL:syncBase);o.put("conflicts",syncConflicts);o.put("syncStatus",syncStatus);o.put("lastSyncAt",lastSyncAt);o.put("appliedSyncToken",appliedSyncToken);o.put("activeNote",activeNote);o.put("active",active);o.put("started",started);o.put("phase",phase);o.put("focusState",focusState);o.put("deadline",deadline);o.put("remaining",remaining);o.put("duration",duration);o.put("count",count);o.put("cycle",cycle);o.put("work",work);o.put("rest",rest);o.put("longRest",longRest);o.put("every",every);o.put("longOn",longOn);o.put("workCat",workCat);o.put("restCat",restCat);if(!store.edit().putString("state",o.toString()).commit()){Toast.makeText(this,"Kayıt saklanamadı",Toast.LENGTH_LONG).show();return false;}WatchAlerts.schedule(this);if(previous.optInt("active",-1)!=active||previous.optLong("started",0)!=started||!String.valueOf(previous.optJSONArray("cats")).equals(String.valueOf(o.optJSONArray("cats"))))WatchGlance.refresh(this);WatchSync.kick(this,false,false);return true;}catch(JSONException e){Toast.makeText(this,"Kayıt hatası",Toast.LENGTH_LONG).show();return false;}}
    void closeActive(long end){end=Math.min(end,activeBoundary());if(active>=0&&end>started){try{JSONObject l=new JSONObject();l.put("id",UUID.randomUUID().toString());l.put("cat",catIds[active]);l.put("start",started);l.put("end",end);l.put("note",activeNote);logs.put(l);sortLogs();}catch(JSONException e){throw new IllegalStateException(e);}}active=-1;started=0;activeNote="";}
    void sortLogs(){java.util.ArrayList<JSONObject> sorted=new java.util.ArrayList<>();for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null)sorted.add(l);}sorted.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));logs=new JSONArray(sorted);}
    void switchTo(int i,long now){if(active==i)return;closeActive(now);active=i;started=i>=0?now:0;}
    void stopActivity(){
        if(active<0)return;
        undoUntil=0;
        // Keep a short-lived, local undo only when no Pomodoro would need rewinding.
        long now=System.currentTimeMillis();
        if(advance(now,false)||active<0){show(page);return;}
        if(focusState!=1){
            undoLogs=new JSONArray();
            for(int i=0;i<logs.length();i++)undoLogs.put(logs.optJSONObject(i));
            undoCat=catIds[active];undoNote=activeNote;undoStarted=started;undoIdle=idleSince;
        }else undoLogs=null;
        boolean committed=changeActivity(-1,now);
        if(committed&&undoLogs!=null&&active<0){
            undoExpected=trackingSignature();undoUntil=android.os.SystemClock.elapsedRealtime()+8000;
        }else undoLogs=null;
        resetHomeScroll();show("home");
    }
    void undoStop(){
        if(undoLogs==null)return;
        load();
        if(!WatchUiState.undoStillValid(android.os.SystemClock.elapsedRealtime(),undoUntil,undoExpected,trackingSignature())||catIndex(undoCat)<0){
            undoLogs=null;toast("Kayıt değişti; geri alınamadı.");show(page);return;
        }
        if(!WatchUiState.canResume(undoLogs,undoStarted,System.currentTimeMillis())){
            undoLogs=null;toast("Yeni bir zaman aralığı başladı; geri alınamadı.");show(page);return;
        }
        logs=undoLogs;active=catIndex(undoCat);started=undoStarted;activeNote=undoNote;idleSince=undoIdle;
        undoLogs=null;
        if(save()){requestQuickSync();toast("Sayaç geri açıldı");}else load();
        show("home");
    }
    String trackingSignature(){
        try{return snapshot().toString()+"|"+focusState+"|"+deadline+"|"+remaining+"|"+phase+"|"+count+"|"+cycle;}
        catch(JSONException e){return "";}
    }
    void selectCategory(int i){if(active==i&&i>=0){editActiveTask();return;}choose(i);}
    int previousCategory(){
        if(active<0)return -1;
        return WatchMerge.previousCategory(logs,catIds,active,started);
    }
    void requestQuickSync(){WatchSync.kick(this,false,false);}
    void resetHomeScroll(){
        if(page.equals("home")&&scroll!=null)scroll.scrollTo(0,0);
        pageScroll.remove("home");
    }
    boolean changeActivity(int i,long now){
        if(i>=0&&active==i)return false;
        if(i>=0&&plannedNow(now)){
            toast("Planlı kayıt var. Takvimden düzenle.");return false;
        }
        if(focusState==1){
            remaining=Math.max(0,deadline-now);focusState=2;deadline=0;closeActive(now);
        }
        switchTo(i,now);
        if(save()){requestQuickSync();return true;}
        load();return false;
    }
    void choose(int i){
        long now=System.currentTimeMillis();
        advance(now,false);
        undoLogs=null;
        if(changeActivity(i,now))resetHomeScroll();
        show("home");
    }
    int phaseMinutes(){return phase==0?work:phase==1?rest:longRest;}
    String phaseName(){return phase==0?"Çalışma":phase==1?"Kısa mola":"Uzun mola";}
    void ready(int p){phase=p;focusState=0;deadline=0;duration=remaining=phaseMinutes()*MIN;}
    void nextPhase(boolean completed,long at){if(focusState==1)closeActive(at);if(phase==0){if(completed){count++;cycle++;}if(longOn&&cycle>=every)ready(2);else {if(!longOn&&cycle>=every)cycle=0;ready(1);}}else{if(phase==2)cycle=0;ready(0);}if(save())requestQuickSync();else load();}
    boolean advance(long now,boolean sound){long boundary=activeBoundary();if(active>=0&&boundary<=now&&(focusState!=1||boundary<deadline)){if(focusState==1){remaining=Math.max(0,deadline-boundary);focusState=2;deadline=0;}closeActive(boundary);if(save())requestQuickSync();else load();return true;}if(focusState!=1||now<deadline)return false;long end=deadline;nextPhase(true,end);if(sound){if(focusAlerts){try{android.os.Vibrator vib=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE);if(vib!=null)vib.vibrate(android.os.VibrationEffect.createWaveform(new long[]{0,160,100,160},-1));}catch(Exception ignored){}}try{android.media.ToneGenerator tone=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,65);tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,300);handler.postDelayed(tone::release,500);}catch(Exception ignored){}}return true;}
    void toggleFocus(){long now=System.currentTimeMillis();if(advance(now,false)){show("focus");return;}if(focusState==1){remaining=Math.max(0,deadline-now);closeActive(now);focusState=2;deadline=0;}else{if(plannedNow(now)){Toast.makeText(this,"Planlı kayıt var.",Toast.LENGTH_SHORT).show();return;}switchTo(phase==0?workCat:restCat,now);deadline=now+remaining;focusState=1;}if(save())requestQuickSync();else load();show("focus");}
    void stopFocus(){long now=System.currentTimeMillis();advance(now,false);if(focusState==1)closeActive(now);cycle=0;ready(0);if(save())requestQuickSync();else load();show("focus");}
    String fmt(long ms){long s=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
    String countdown(long ms){long s=(Math.max(0,ms)+999)/1000;return String.format(Locale.US,"%02d:%02d",s/60,s%60);}
    GradientDrawable bg(int fill,int stroke,float radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    TextView text(String value,float size,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);return v;}
    void add(View v,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(top);body.addView(v,p);}
    TextView title(String s){TextView v=text(s,13,MUTED);add(v,-2,0);return v;}
    TextView action(String label,int tint,boolean selected,Runnable action){
        Button b=new Button(this);
        b.setText(label);b.setAllCaps(false);b.setTextSize(14);
        b.setTextColor(selected?tint:WHITE);b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setStateListAnimator(null);b.setLetterSpacing(0);
        b.setBackground(ripple(selected?SELECTED:SURFACE,0,24));
        b.setPadding(dp(8),dp(7),dp(8),dp(7));
        b.setClickable(true);b.setFocusable(true);
        b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});
        return b;
    }
    android.graphics.drawable.RippleDrawable ripple(int fill,int stroke,float radius){
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x28ffffff),bg(fill,stroke,radius),null);
    }
    TextView primaryAction(String label,Runnable run){
        TextView button=action(label,ACCENT,true,run);
        button.setTextColor(ON_ACCENT);
        button.setBackground(ripple(ACCENT,0,24));
        return button;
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
    void toggleFavorite(int index){
        String id=catIds[index];
        if(favorites.contains(id)){favorites.remove(id);toast("Favoriden çıkarıldı");}
        else if(favorites.size()<4){favorites.add(id);toast("Favorilere eklendi");}
        else{toast("En fazla 4 favori");return;}
        if(!save())load();show(page);
    }
    java.util.List<Integer> orderedCategories(){
        return WatchUiState.categoryOrder(catIds,favorites);
    }
    void categoryGrid(){
        int columns=getResources().getConfiguration().screenWidthDp<185||
                getResources().getConfiguration().fontScale>1.15f?2:3;
        java.util.List<Integer> order=orderedCategories();
        LinearLayout row=null;
        for(int pos=0;pos<order.size();pos++){
            final int index=order.get(pos);
            if(pos%columns==0){row=new LinearLayout(this);row.setGravity(Gravity.CENTER);add(row,-2,5);}
            LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);cell.setPadding(dp(1),dp(3),dp(1),dp(5));
            cell.setMinimumHeight(dp(80));
            cell.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x24bce3d4),null,bg(Color.WHITE,0,18)));
            CategoryIcon icon=new CategoryIcon(this,catIds[index],color(index),index==active,favorites.contains(catIds[index]));
            cell.addView(icon,new LinearLayout.LayoutParams(dp(46),dp(46)));
            TextView label=text(name(index),11,index==active?color(index):WHITE);
            label.setMaxLines(3);label.setEllipsize(android.text.TextUtils.TruncateAt.END);label.setMinHeight(dp(28));
            cell.addView(label,new LinearLayout.LayoutParams(-1,-2));
            cell.setContentDescription(name(index)+(index==active?", aktif, düzenle":" başlat")+(favorites.contains(catIds[index])?", favori":""));
            cell.setClickable(true);cell.setFocusable(true);
            cell.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);selectCategory(index);});
            cell.setOnLongClickListener(v->{toggleFavorite(index);return true;});
            row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
            if(pos==order.size()-1)for(int k=pos%columns+1;k<columns;k++)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        }
    }
    void favoriteSettings(){
        String[] labels=NAMES.clone();
        for(int i=0;i<labels.length;i++)labels[i]=(favorites.contains(catIds[i])?"★ ":"")+labels[i];
        new AlertDialog.Builder(this).setTitle("Favoriler · "+favorites.size()+"/4")
                .setItems(labels,(dialog,index)->{toggleFavorite(index);favoriteSettings();})
                .setNegativeButton("Bitti",null).show();
    }
    static int reportColor(int input){
        float[] hsv=new float[3];Color.colorToHSV(input,hsv);if(hsv[1]<.035f){hsv[2]=Math.min(hsv[2],.76f);}else{hsv[1]=Math.min(.86f,Math.max(.46f,hsv[1]*1.75f+.16f));hsv[2]=Math.min(.92f,hsv[2]);}return Color.HSVToColor(hsv);
    }
    void homeMenu(){
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions=new java.util.ArrayList<>();
        if(active>=0){labels.add("Aktif kaydı düzenle");actions.add(this::editActiveTask);
            labels.add("Aktif kaydı bitir");actions.add(this::stopActivity);}
        labels.add("Takvim");actions.add(()->{historyOffset=0;calendarJump=true;show("calendar");});
        labels.add("Yeni kayıt");actions.add(()->{historyOffset=0;newEntry();});
        labels.add("Odak");actions.add(()->show("focus"));
        labels.add("Bugünün raporu");actions.add(()->{statsDays=1;show("day");});
        labels.add("Favoriler");actions.add(this::favoriteSettings);
        labels.add("Eşitle");actions.add(this::startSync);
        labels.add("Ayarlar");actions.add(()->show("settings"));
        new AlertDialog.Builder(this).setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).show();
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
    void showVibrationSettings(){
        boolean enabled=WatchVibration.enabled(this);
        int minutes=WatchVibration.minutes(this);
        button(enabled?"Titreşim açık":"Titreşim kapalı",ACCENT,enabled,()->{
            if(WatchVibration.configure(this,!enabled,minutes))show("vibration");
            else toast("Titreşim ayarı kaydedilemedi.");
        });
        button("Aralık · "+minutes+" dk",ACCENT,false,()->openAdjust("Titreşim aralığı",minutes,
                WatchVibration.MAX_MINUTES,"vibration",value->{
                    if(!WatchVibration.configure(this,WatchVibration.enabled(this),value))
                        throw new IllegalArgumentException("Titreşim aralığı kaydedilemedi.");
                }));
        WatchVibration.Pattern pattern=WatchVibration.pattern(this);
        button("Desen · "+pattern.label,ACCENT,false,()->selectVibrationPattern(pattern));
        button("Titreşimi dene",ACCENT,false,()->{
            if(!WatchVibration.vibrate(this,pattern))toast("Saatte titreşim motoru bulunamadı.");
        });
        if(enabled){
            add(text("Güç tasarrufu kısa aralıkları geciktirebilir.",12,MUTED),-2,12);
            if(Build.VERSION.SDK_INT>=31&&!WatchVibration.canScheduleExactly(this))
                button("Zamanlama izni",ACCENT,false,this::openVibrationPermission);
        }
    }
    void selectVibrationPattern(WatchVibration.Pattern current){
        WatchVibration.Pattern[] patterns=WatchVibration.Pattern.values();
        String[] labels=new String[patterns.length];
        for(int i=0;i<patterns.length;i++)labels[i]=patterns[i].label;
        new AlertDialog.Builder(this).setTitle("Titreşim deseni")
                .setSingleChoiceItems(labels,current.ordinal(),(dialog,which)->{
                    WatchVibration.Pattern selected=patterns[which];
                    if(!WatchVibration.setPattern(this,selected)){
                        toast("Titreşim deseni kaydedilemedi.");
                        return;
                    }
                    dialog.dismiss();
                    show("vibration");
                    WatchVibration.vibrate(this,selected);
                }).setNegativeButton("İptal",null).show();
    }
    void openVibrationPermission(){
        if(Build.VERSION.SDK_INT<31)return;
        try{
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.fromParts("package",getPackageName(),null)));
        }catch(android.content.ActivityNotFoundException|SecurityException e){
            toast("Zamanlama izni ekranı bu saatte kullanılamıyor.");
        }
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] results){super.onRequestPermissionsResult(req,permissions,results);if(req==92){WatchAlerts.schedule(this);if(results.length==0||results[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED)toast("Bildirim izni kapalı; uyarılar gösterilemez.");}}
    void activePanel(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);panel.setPadding(dp(10),dp(10),dp(10),dp(10));
        panel.setBackground(ripple(SELECTED,0,22));
        subtitle=text(active>=0?name(active)+" · Aktif":"Aktif kayıt yok",13,active>=0?color(active):MUTED);subtitle.setMaxLines(2);panel.addView(subtitle,new LinearLayout.LayoutParams(-1,-2));
        live=text(active>=0?fmt(System.currentTimeMillis()-started):"00:00:00",29,WHITE);live.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));live.setFontFeatureSettings("'tnum'");if(active>=0){live.setClickable(true);live.setFocusable(true);live.setContentDescription("Başlangıç saatini ayarla");live.setOnClickListener(v->editElapsed());}LinearLayout.LayoutParams time=new LinearLayout.LayoutParams(-1,-2);time.topMargin=dp(4);panel.addView(live,time);if(active>=0&&!activeNote.isEmpty()){homeNote=text(activeNote,11,MUTED);homeNote.setMaxLines(1);homeNote.setEllipsize(android.text.TextUtils.TruncateAt.END);panel.addView(homeNote,new LinearLayout.LayoutParams(-1,-2));}
        panel.setClickable(true);panel.setFocusable(true);panel.setContentDescription(active>=0?name(active)+", aktif kaydı düzenle":"Aktivite seç");panel.setOnClickListener(v->{if(active>=0)editActiveTask();else show("cats");});panel.setOnLongClickListener(v->{if(active>=0){activeNoteDialog();return true;}return false;});add(panel,-2,2);
        if(active>=0){
            pair("Düzenle",ACCENT,false,this::editActiveTask,"Bitir",ACCENT,true,this::stopActivity);
        }
    }
    String entryDraftSignature(){return entryCat+"|"+entryStart+"|"+entryOpen+"|"+entryEnd+"|"+entryNote;}
    boolean draftDirty(){return !entryInitial.equals(entryDraftSignature());}
    void leaveEditor(String target,boolean includeEntry){
        boolean dirty=page.equals("adjust")&&adjustDraft!=adjustInitial||
                includeEntry&&(page.equals("entry")||page.equals("adjust")&&adjustReturn.equals("entry"))&&draftDirty();
        if(!dirty){show(target);return;}
        new AlertDialog.Builder(this).setTitle("Değişiklikler bırakılsın mı?")
                .setMessage("Kaydedilmemiş düzenlemeler kaybolacak.")
                .setNegativeButton("Kal",null).setPositiveButton("Vazgeç",(d,w)->show(target)).show();
    }
    void goHome(){if(isEditing())leaveEditor("home",true);else show("home");}
    void show(String target){
        if(scroll!=null&&!page.equals("calendar")&&!isEditing())pageScroll.put(page,scroll.getScrollY());
        if(target.equals("entry")&&!page.equals("entry")&&!page.equals("adjust"))entryInitial=entryDraftSignature();
        if(target.equals("adjust")&&!page.equals("adjust"))adjustInitial=adjustDraft;
        int previousScroll=scroll!=null&&page.equals(target)?scroll.getScrollY():page.equals("adjust")&&target.equals("entry")?entryScrollY:
                target.equals("entry")||target.equals("adjust")?0:pageScroll.getOrDefault(target,0);
        if(scroll!=null&&page.equals("entry")&&target.equals("adjust"))entryScrollY=scroll.getScrollY();
        boolean transition=scroll!=null&&!page.equals(target);
        if(page.equals("calendar")&&scroll!=null&&!calendarJump)calendarScrollY=scroll.getScrollY();
        page=target;calendarGrid=null;calendarHeader=null;live=null;subtitle=null;ring=null;adjustValue=null;adjustPreview=null;adjustError=null;
        syncStatusView=null;lastSyncView=null;rotaryRemainder=0;rotaryStreak=0;lastRotary=0;
        entryStartView=entryEndView=entryDurationView=entryProblemView=entryFitView=entryFinishView=entryClearView=entryDeleteView=null;undoView=null;
        ScrollView sc=new ScrollView(this);scroll=sc;sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);sc.setBackgroundColor(Color.BLACK);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);int width=getResources().getConfiguration().screenWidthDp;int pad=Math.max(16,Math.round(width*.12f));sc.addView(body,new ScrollView.LayoutParams(-1,-2));LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);
        LinearLayout fixed=new LinearLayout(this);fixed.setGravity(Gravity.CENTER_VERTICAL);fixed.setPadding(dp(Math.max(14,Math.round(width*.10f))),dp(getResources().getConfiguration().isScreenRound()?16:8),dp(Math.max(14,Math.round(width*.10f))),0);root.addView(fixed,new LinearLayout.LayoutParams(-1,-2));
        body.setPadding(dp(target.equals("calendar")?Math.max(12,Math.round(width*.09f)):pad),dp(3),dp(target.equals("calendar")?Math.max(12,Math.round(width*.09f)):pad),dp(32));root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        if(target.equals("calendar"))calendarHeader=fixed;
        else if(target.equals("home")){
            fixed.addView(calendarControl("▤",18,MUTED,"Günlük takvim",()->{historyOffset=0;calendarJump=true;show("calendar");}),new LinearLayout.LayoutParams(dp(40),-2));
            TextView brand=text("Aktiviteler",14,WHITE);brand.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));fixed.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
            fixed.addView(calendarControl("⋮",22,MUTED,"Diğer araçlar",this::homeMenu),new LinearLayout.LayoutParams(dp(40),-2));
        }else{
            boolean entryPage=target.equals("entry");
            fixed.addView(calendarControl(entryPage?"‹":"⌂",25,ACCENT,entryPage?"Geri":"Ana ekran",entryPage?this::onBackPressed:this::goHome),new LinearLayout.LayoutParams(dp(42),-2));
            String label=target.equals("adjust")?adjustLabel:target.equals("entry")?(isActiveEntry()?"Aktif görev":"Kayıt"):target.equals("focus")?"Odak":target.equals("day")?"Rapor":target.equals("history")?"Geçmiş":target.equals("cats")?"Aktiviteler":target.equals("vibration")?"Titreşim":"Ayarlar";
            TextView heading=text(label,14,WHITE);
            heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            fixed.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
            fixed.addView(calendarControl(entryPage?"✓":"‹",23,entryPage?ACCENT:MUTED,entryPage?"Kaydet":"Geri",entryPage?this::saveCurrentEntry:this::onBackPressed),new LinearLayout.LayoutParams(dp(42),-2));
        }
      if(target.equals("home")){
        if(undoLogs!=null&&active<0&&undoUntil>android.os.SystemClock.elapsedRealtime()){
            undoView=action("↶ Bitirmeyi geri al",ACCENT,true,this::undoStop);add(undoView,-2,3);
        }
        if(active>=0)activePanel();
        categoryGrid();
        
      }
      else if(target.equals("cats")){
        categoryGrid();
      }
      else if(target.equals("focus")){
        title(phaseName()+" · "+cycle+"/"+every);ring=new Ring();add(ring,Math.min(112,Math.round(width*.56f)),3);
        if(focusState==0){ring.setClickable(true);ring.setFocusable(true);ring.setContentDescription("Seans süresini ayarla");ring.setOnClickListener(v->openAdjust("Seans süresi",(int)Math.min(180,Math.max(1,duration/MIN)),180,"focus",n->{duration=remaining=n*MIN;}));add(text("Süreye dokun · ayarla",10,MUTED),-2,0);}
        pair(focusState==1?"Duraklat":focusState==2?"Devam":"Başlat",ACCENT,true,this::toggleFocus,"+1 dk",ACCENT,false,()->{
          long now=System.currentTimeMillis();if(advance(now,false)){show("focus");return;}if(duration<1440*MIN){duration+=MIN;if(focusState==1)deadline+=MIN;else remaining+=MIN;save();}refresh();});
        pair("Atla",ACCENT,false,()->{long now=System.currentTimeMillis();if(!advance(now,false))nextPhase(false,now);show("focus");},"Durdur",ACCENT,false,this::stopFocus);
        add(text(count+" tamamlanan seans",11,MUTED),-2,8);
      }
      else if(target.equals("calendar")){showCalendar();}
      else if(target.equals("day")){showStats(width);}
      else if(target.equals("history")){showHistory();}
      else if(target.equals("entry")){showEntry();}
      else if(target.equals("adjust")){
        adjustValue=text(adjustClock?adjustClockText():String.valueOf(adjustDraft),adjustClock?38:42,WHITE);add(adjustValue,-2,12);
        adjustPreview=text(adjustClock?adjustDateText():"Çerçeveyi döndür",11,MUTED);add(adjustPreview,-2,3);
        pair("−",ACCENT,false,()->changeDraft(-1),"+",ACCENT,false,()->changeDraft(1));
        if(adjustClock){
            if(adjustingStart)pair("Son",ACCENT,false,()->adjustClockShortcut(true),"Şimdi",ACCENT,false,()->adjustClockShortcut(false));
            else button("Şimdi",ACCENT,false,()->adjustClockShortcut(false));
            adjustError=text("",12,0xffffaaa8);add(adjustError,-2,5);adjustError.setVisibility(View.GONE);
        }
        if(adjustReturn.equals("entry")){
            add(primaryAction("Kaydet",this::saveAdjustedEntry),-2,9);
            pair("İptal",ACCENT,false,()->leaveEditor("entry",false),"Uygula",ACCENT,false,this::applyAdjustment);
        }else{
            add(primaryAction("Kaydet",this::applyAdjustment),-2,9);
            button("İptal",ACCENT,false,()->leaveEditor(adjustReturn,false));
        }
      }
      else if(target.equals("vibration")){showVibrationSettings();}
      else {showSettings();}
      refresh();
      if(previousScroll>0&&!target.equals("calendar")){
          sc.post(()->{if(scroll==sc)sc.scrollTo(0,previousScroll);});
      }
      if(transition&&android.animation.ValueAnimator.areAnimatorsEnabled()){
          body.setAlpha(0.65f);body.setTranslationY(dp(5));
          body.animate().alpha(1f).translationY(0).setDuration(160)
                  .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
      }
    }
    void showSettings(){
        boolean vibration=WatchVibration.enabled(this);
        button("Periyodik titreşim\n"+(vibration?WatchVibration.minutes(this)+" dk · "+WatchVibration.pattern(this).label:"Kapalı"),
                ACCENT,vibration,()->show("vibration"));
        button("Kayıtsız zaman · "+(reminderMinutes==0?"kapalı":reminderMinutes+" dk"),
                ACCENT,reminderMinutes>0,this::reminderSettings);
        button("Odak bildirimi "+(focusAlerts?"açık":"kapalı"),ACCENT,focusAlerts,()->{
            focusAlerts=!focusAlerts;save();if(focusAlerts)alertPermission();show("settings");
        });

        button("Favoriler · "+favorites.size()+"/4",ACCENT,false,this::favoriteSettings);
        add(text("Odak",12,MUTED),-2,16);
        button("Çalışma · "+work+" dk",ACCENT,false,()->number("Çalışma",work,180,v->{work=v;}));
        button("Kısa mola · "+rest+" dk",ACCENT,false,()->number("Kısa mola",rest,120,v->{rest=v;}));
        button("Uzun mola · "+longRest+" dk",ACCENT,false,()->number("Uzun mola",longRest,180,v->{longRest=v;}));
        button("Uzun mola "+(longOn?"açık":"kapalı"),ACCENT,longOn,()->{longOn=!longOn;save();show("settings");});
        button("Seans · "+every,ACCENT,false,()->number("Seans sayısı",every,12,v->{every=v;}));
        button("İş · "+name(workCat),ACCENT,false,()->categorySetting(true));
        button("Mola · "+name(restCat),ACCENT,false,()->categorySetting(false));

        add(text("Veri",12,MUTED),-2,16);
        button("Telefonla eşitle",ACCENT,false,this::startSync);
        syncStatusView=text("",12,MUTED);add(syncStatusView,-2,6);
        lastSyncView=text("",11,MUTED);add(lastSyncView,-2,3);
        updateSyncStatus(syncStatus);
        button("Otomatik eşitleme "+(autoSync?"açık":"kapalı"),ACCENT,autoSync,()->{
            autoSync=!autoSync;save();if(autoSync)WatchSync.kick(this,false,true);show("settings");
        });
        button("JSON dışa aktar",ACCENT,false,this::exportJson);
    }
    void updateSyncStatus(String status){
        syncStatus=status;
        if(syncStatusView!=null)syncStatusView.setText(status);
        if(lastSyncView!=null){
            lastSyncView.setVisibility(lastSyncAt>0?View.VISIBLE:View.GONE);
            if(lastSyncAt>0)lastSyncView.setText("Son eşitleme · "+stamp(lastSyncAt,"d MMM HH:mm"));
        }
    }
    void applyAdjustment(){
        try{
            adjustAction.set(adjustDraft);
            if(!adjustReturn.equals("entry")&&!adjustReturn.equals("vibration")){
                if(!save()){load();return;}
                requestQuickSync();
            }
            show(adjustReturn);
        }catch(IllegalArgumentException e){toast(e.getMessage());}
    }
    void saveAdjustedEntry(){
        long previousStart=entryStart,previousEnd=entryEnd;
        boolean wasOpen=entryOpen;
        adjustAction.set(adjustDraft);
        saveCurrentEntry();
        if(page.equals("adjust")){
            entryStart=previousStart;entryEnd=previousEnd;entryOpen=wasOpen;
        }
    }
    interface IntAction{void set(int value);}
    void openAdjust(String label,int initial,int max,String back,IntAction action){
        adjustClock=false;adjustExactTime=null;adjustMin=1;adjustLabel=label;adjustMax=max;adjustDraft=Math.max(adjustMin,Math.min(max,initial));adjustReturn=back;adjustAction=action;show("adjust");
    }
    void editElapsed(){
        entryScrollY=0;
        if(prepareActiveEntry()){entryInitial=entryDraftSignature();entryStartedFromTimer=true;editClock(true);}
    }
    void changeDraft(int step){
        int next=Math.max(adjustMin,Math.min(adjustMax,adjustDraft+step));
        if(next==adjustDraft)return;
        adjustDraft=next;
        updateAdjustment();
        if(adjustValue!=null)adjustValue.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
    void updateAdjustment(){
        if(adjustValue!=null)adjustValue.setText(adjustClock?adjustClockText():String.valueOf(adjustDraft));
        if(adjustClock&&adjustPreview!=null)adjustPreview.setText(adjustDateText());
        if(adjustError!=null)adjustError.setVisibility(View.GONE);
    }
    void adjustClockShortcut(boolean last){
        long now=System.currentTimeMillis();
        Long time=last?EntryTimes.previousEnd(entryOccupied(now),entryOpen?now:entryEnd,entryOpen):Long.valueOf(now);
        if(time==null){toast("Bu bitişten önce uygun kayıt yok.");return;}
        if(time<entryAnchor)entryAnchor=shiftDay(midnight(time),-1);
        adjustExactTime=time;
        adjustDraft=(int)((time-entryAnchor)/MIN);
        adjustMax=Math.max(adjustMax,adjustDraft+10080);
        updateAdjustment();
    }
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
        TextView v=text(label,size,tint);v.setMinHeight(dp(44));v.setContentDescription(desc);v.setClickable(true);v.setFocusable(true);v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),null,bg(Color.WHITE,0,16)));v.setOnClickListener(w->{w.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);run.run();});return v;
    }
    void calendarMenu(){
        String[] options={active>=0?"Aktif kayıt · "+name(active):"Aktivite başlat","Yeni kayıt","Bugüne dön","Yakınlaştır","Uzaklaştır","24 saat görünümü","Geçmiş / liste","Odak","Rapor","Eşitle","Ayarlar","Tarih seç","Ana ekran"};
        new AlertDialog.Builder(this).setItems(options,(d,i)->{switch(i){
            case 0:if(active>=0)editActiveTask();else show("home");break;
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
            case 11:calendarDatePicker();break;
            case 12:goHome();break;
        }}).show();
    }
    void showCalendar(){
        String date=historyOffset==0?"Bugün":stamp(historyStart(),"d MMM");
        calendarHeader.addView(calendarControl("‹",25,MUTED,"Önceki gün",()->calendarMove(-1)),new LinearLayout.LayoutParams(dp(44),-2));
        TextView dateButton=calendarControl(date+" ⋮",13,WHITE,"Takvim menüsü: "+date,this::calendarMenu);
        dateButton.setMaxLines(2);dateButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
        calendarHeader.addView(dateButton,new LinearLayout.LayoutParams(0,-2,1));
        calendarHeader.addView(calendarControl("›",25,MUTED,"Sonraki gün",()->calendarMove(1)),new LinearLayout.LayoutParams(dp(44),-2));
        calendarGrid=new CalendarGrid(calendarFirst(),1,calendarHourDp[calendarScale]);final CalendarGrid grid=calendarGrid;add(grid,24*calendarHourDp[calendarScale]+grid.headerDp+8,0);
        final ScrollView sc=scroll;final boolean jump=calendarJump;calendarJump=false;
        sc.post(()->{if(scroll!=sc||calendarGrid!=grid)return;if(jump){if(historyOffset==0&&calendarScale>0){long now=System.currentTimeMillis(),a=midnight(now),b=shiftDay(a,1);float y=grid.gridY(now,a,b);sc.scrollTo(0,Math.max(0,grid.getTop()+(int)y-sc.getHeight()/2));}else sc.scrollTo(0,0);}else sc.scrollTo(0,calendarScrollY);});
    }
    void zoomCalendar(int step){int next=Math.max(0,Math.min(calendarHourDp.length-1,calendarScale+step));if(next==calendarScale)return;calendarScale=next;calendarJump=true;save();show("calendar");}
    class CalendarGrid extends View{
        final long first;final int days,hourDp,headerDp;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float gutter;float downX,downY,clickX,clickY;boolean moved,coordinateClick;
        CalendarGrid(long first,int days,int hourDp){super(WatchActivity.this);this.first=first;this.days=days;this.hourDp=hourDp;headerDp=days==7?23:7;gutter=dp(35);setContentDescription("Saat eksenli takvim. Erişilebilir kayıt listesi için çift dokun.");setClickable(true);setFocusable(true);}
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
            if(bottom-y<dp(2))bottom=Math.min(gridY(b,a,b),y+dp(2));int tint=color(ci);p.setStyle(Paint.Style.FILL);p.setColor((future?0x14000000:0x2b000000)|(tint&0xffffff));c.drawRoundRect(x,y,right,bottom,dp(3),dp(3),p);
            p.setColor(tint);c.drawRoundRect(x,y,Math.min(right,x+dp(days==1?2:1)),bottom,dp(1),dp(1),p);
            if(running){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawRoundRect(x,y,right,bottom,dp(3),dp(3),p);p.setStyle(Paint.Style.FILL);}
            if(days==1&&bottom-y>=dp(12)){
                c.save();c.clipRect(x+dp(5),y,right-dp(2),bottom);p.setColor(tint);p.setTextAlign(Paint.Align.LEFT);p.setTextSize(dp(10));String label=name(ci)+(running?" · aktif":future?" · planlı":"");int n=p.breakText(label,true,Math.max(0,right-x-dp(8)),null);if(n>0)c.drawText(label.substring(0,n),x+dp(6),y+dp(11),p);
                if(bottom-y>=dp(25)){p.setColor(MUTED);p.setTextSize(dp(9));c.drawText(clockAt(Math.max(a,start))+"–"+clockAt(Math.min(b,end)),x+dp(6),y+dp(22),p);}c.restore();
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();moved=false;return true;
                case MotionEvent.ACTION_MOVE:if(Math.abs(e.getX()-downX)>ViewConfiguration.get(WatchActivity.this).getScaledTouchSlop()||Math.abs(e.getY()-downY)>ViewConfiguration.get(WatchActivity.this).getScaledTouchSlop())moved=true;return true;
                case MotionEvent.ACTION_CANCEL:moved=true;return true;
                case MotionEvent.ACTION_UP:if(!moved){clickX=e.getX();clickY=e.getY();coordinateClick=true;try{performClick();}finally{coordinateClick=false;}}return true;
            }return true;
        }
        @Override public boolean performClick(){super.performClick();if(coordinateClick)tap(clickX,clickY);else show("history");return true;}
        void tap(float x,float y){
            if(x<gutter||x>=getWidth())return;int col=Math.max(0,Math.min(days-1,(int)((x-gutter)/colWidth())));long a=shiftDay(first,col),b=shiftDay(a,1);
            
            if(y<dp(headerDp)||y>dp(headerDp+24*hourDp))return;long now=System.currentTimeMillis();long at=a+(long)((y-dp(headerDp))/(float)dp(24*hourDp)*(b-a));at=Math.min(b-1,Math.max(a,at));
            long tolerance=Math.min(15*MIN,Math.round((double)dp(15)*(b-a)/dp(24*hourDp)));
            long activeEnd=active>=0?Math.min(now,activeBoundary()):0;
            String hit=EntryTimes.calendarHit(logs,started,activeEnd,a,b,at,tolerance);
            if(hit!=null){
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if("@active".equals(hit))editActiveTask();else editExisting(hit);
                return;
            }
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
    void newEntry(){
        long now=System.currentTimeMillis();
        advance(now,false);
        entryOpen=false;entryStale=false;entryReturn=page.equals("calendar")?"calendar":page.equals("home")?"home":"history";
        long a=page.equals("home")?midnight(now):historyStart(),b=shiftDay(a,1);
        entryId=null;entryCat=catIds[recent().get(0)];entryNote="";
        entryEnd=a==midnight(now)?now:Math.min(b,a+12*60*MIN);
        entryStart=Math.max(a,entryEnd-15*MIN);
        EntryTimes.Gap gap=EntryTimes.latestGap(entryOccupied(now),a,entryEnd,15*MIN);
        if(gap!=null){entryStart=gap.start();entryEnd=gap.end();}
        else if(entryEnd<=entryStart)entryEnd=Math.min(b,entryStart+15*MIN);
        entryAnchor=midnight(entryStart);show("entry");
    }
    void editExisting(String id){entryOpen=false;entryReturn=page.equals("calendar")?"calendar":"history";JSONObject l=findEntry(id);if(l==null){toast("Kayıt bulunamadı");show("history");return;}entryId=id;entryOriginal=l.toString();entryCat=l.optString("cat");entryStart=l.optLong("start");entryEnd=l.optLong("end");entryAnchor=midnight(entryStart);entryNote=l.optString("note","");show("entry");}
    void editActiveTask(){if(prepareActiveEntry())show("entry");}
    boolean prepareActiveEntry(){
        long now=System.currentTimeMillis();
        if(advance(now,false)||active<0){toast("Aktif kayıt sona erdi.");show(page);return false;}
        entryReturn=page.equals("calendar")?"calendar":page.equals("history")?"history":"home";
        entryStale=false;entryStartedFromTimer=false;entryId="@active";entryExpectedCat=catIds[active];entryExpectedStart=started;entryExpectedNote=activeNote;
        entryCat=entryExpectedCat;entryStart=started;entryEnd=0;entryOpen=true;entryNote=activeNote;entryAnchor=midnight(entryStart);
        return true;
    }
    boolean isActiveEntry(){return "@active".equals(entryId);}
    boolean activeEntryMatches(){return active>=0&&started==entryExpectedStart&&catIds[active].equals(entryExpectedCat)&&activeNote.equals(entryExpectedNote);}
    boolean entryChanged(){
        if(isActiveEntry())return entryStale||!activeEntryMatches();
        if(entryId==null)return false;
        JSONObject current=findEntry(entryId);
        return current==null||!current.toString().equals(entryOriginal);
    }
    java.util.List<EntryTimes.Interval> entryOccupied(long now){
        return EntryTimes.occupied(logs,entryId,active>=0?catIds[active]:null,started,
                Math.min(now,activeBoundary()));
    }
    String entryProblem(long now,java.util.List<EntryTimes.Interval> occupied){
        if(entryChanged())return "Kayıt değişti. Takvimden yeniden aç.";
        if(entryOpen&&entryStart>now)return "Başlangıç gelecekte olamaz.";
        if(!entryOpen&&entryEnd<=entryStart)return "Bitiş başlangıçtan sonra olmalı.";
        EntryTimes.Interval conflict=EntryTimes.conflict(occupied,entryStart,entryOpen?now:entryEnd,entryOpen);
        if(conflict==null)return null;
        String label=conflict.active()?"Aktif · "+name(catIndex(conflict.category())):name(catIndex(conflict.category()));
        return label+" ile çakışıyor\n"+stamp(conflict.start(),"d MMM HH:mm:ss")+" – "+stamp(conflict.end(),"HH:mm:ss");
    }
    EntryTimes.Gap suggestedEntryGap(long now,java.util.List<EntryTimes.Interval> occupied){
        if(entryOpen){
            Long previous=EntryTimes.previousEnd(occupied,now,true);
            return previous!=null&&EntryTimes.conflict(occupied,previous,now,true)==null
                    ?new EntryTimes.Gap(previous,now):null;
        }
        long duration=Math.max(MIN,entryEnd-entryStart);
        EntryTimes.Gap gap=EntryTimes.latestGap(occupied,entryStart,entryEnd,duration);
        if(gap==null)gap=EntryTimes.latestGap(occupied,midnight(entryEnd),entryEnd,duration);
        return gap;
    }
    void updateEntry(){
        if(entryStartView==null)return;
        long now=System.currentTimeMillis();
        entryStartView.setText("Başlangıç\n"+stamp(entryStart,"d MMM HH:mm:ss"));
        entryEndView.setText(entryOpen?"+ Bitiş ekle":"Bitiş\n"+stamp(entryEnd,"d MMM HH:mm:ss"));
        if(entryFinishView!=null){
            entryFinishView.setText(entryOpen?"Bitir":"Kaydet");
            entryFinishView.setContentDescription(entryOpen?"Şimdi bitir":"Kaydet");
        }
        if(entryDeleteView!=null){
            boolean enabled=!entryChanged();
            entryDeleteView.setEnabled(enabled);entryDeleteView.setAlpha(enabled?1f:0.45f);
        }
        if(entryClearView!=null)entryClearView.setVisibility(entryOpen?View.GONE:View.VISIBLE);
        updateEntryDuration(now);
        java.util.List<EntryTimes.Interval> occupied=entryOccupied(now);
        String problem=entryProblem(now,occupied);
        entryProblemView.setText(problem==null?"":problem);
        entryProblemView.setVisibility(problem==null?View.GONE:View.VISIBLE);
        entryFit=problem!=null&&!entryChanged()
                ?suggestedEntryGap(now,occupied):null;
        entryFitView.setVisibility(entryFit==null?View.GONE:View.VISIBLE);
        if(entryFit!=null)entryFitView.setText(entryOpen?"Başlangıcı düzelt · "+stamp(entryFit.start(),"HH:mm:ss"):
                "Boş aralığa al\n"+stamp(entryFit.start(),"HH:mm:ss")+" – "+stamp(entryFit.end(),"HH:mm:ss"));
    }
    void updateEntryDuration(long now){
        if(entryDurationView==null)return;
        String value=entryOpen?"Devam ediyor · "+compactTime(now-entryStart):
                entryEnd>entryStart?compactTime(entryEnd-entryStart):"Geçersiz süre";
        if(!value.contentEquals(entryDurationView.getText()))entryDurationView.setText(value);
    }
    void fitEntry(){
        updateEntry();
        if(entryFit==null)return;
        entryStart=entryFit.start();
        if(!entryOpen)entryEnd=entryFit.end();
        updateEntry();
    }
    void taskQuick(boolean start,int delta){
        long now=System.currentTimeMillis(),at=start?entryStart:entryOpen?now:entryEnd;
        if(delta==Integer.MIN_VALUE){
            Long last=EntryTimes.previousEnd(entryOccupied(now),start?(entryOpen?now:entryEnd):now,entryOpen);
            if(last==null){toast("Bu bitişten önce uygun kayıt yok.");return;}at=last;
        }else if(delta==Integer.MAX_VALUE)at=now;else at+=delta*MIN;
        if(start)entryStart=at;else{entryEnd=at;entryOpen=false;}
        updateEntry();
    }
    void taskShortcuts(boolean start){
        pair("Son",ACCENT,false,()->taskQuick(start,Integer.MIN_VALUE),"Şimdi",ACCENT,false,()->taskQuick(start,Integer.MAX_VALUE));

    }
    void saveActiveEntry(){
        long now=System.currentTimeMillis();advance(now,false);
        if(!validateEntry(now))return;
        int ci=catIndex(entryCat);
        try{
            if(!entryOpen){java.util.ArrayList<JSONObject> next=new java.util.ArrayList<>();for(int k=0;k<logs.length();k++)if(logs.optJSONObject(k)!=null)next.add(logs.optJSONObject(k));
                next.add(new JSONObject().put("id",UUID.randomUUID().toString()).put("cat",entryCat).put("start",entryStart).put("end",entryEnd).put("note",entryNote));next.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));logs=new JSONArray(next);}
            if(focusState==1&&(!entryOpen||ci!=active||!entryStartedFromTimer&&entryStart!=started)){remaining=Math.max(0,deadline-now);focusState=2;deadline=0;}
            active=entryOpen?ci:-1;started=entryOpen?entryStart:0;activeNote=entryOpen?entryNote:"";
            if(!save()){load();return;}finishEntrySave();
        }catch(JSONException ex){load();toast("Kayıt oluşturulamadı.");}
    }
    void confirmEntryDelete(){
        if(entryId==null||entryChanged()){toast("Kayıt değişti. Yeniden aç.");updateEntry();return;}
        boolean running=isActiveEntry();
        JSONObject record=running?null:findEntry(entryId);
        String category=running?entryExpectedCat:record.optString("cat");
        long start=running?entryExpectedStart:record.optLong("start");
        String detail=name(catIndex(category))+" · "+stamp(start,"d MMM HH:mm");
        if(running)detail+="\nSüre kaydedilmeyecek."+(focusState==1?" Odak duraklatılacak.":"");
        else detail+=" – "+stamp(record.optLong("end"),"d MMM HH:mm");
        new AlertDialog.Builder(this).setTitle(running?"Aktif kayıt silinsin mi?":"Kayıt silinsin mi?")
                .setMessage(detail).setNegativeButton("Vazgeç",null)
                .setPositiveButton("Sil",(dialog,which)->deleteEntry()).show();
    }
    void deleteEntry(){
        long now=System.currentTimeMillis();
        advance(now,false);
        if(!page.equals("entry")||entryId==null||entryChanged()){
            toast("Kayıt değişti. Yeniden aç.");updateEntry();return;
        }
        if(isActiveEntry()){
            if(focusState==1){remaining=Math.max(0,deadline-now);focusState=2;deadline=0;}
            active=-1;started=0;activeNote="";
        }else{
            JSONArray next=new JSONArray();
            for(int i=0;i<logs.length();i++){
                JSONObject log=logs.optJSONObject(i);
                if(log!=null&&!entryId.equals(log.optString("id")))next.put(log);
            }
            logs=next;
        }
        if(!save()){load();updateEntry();return;}
        requestQuickSync();show(entryReturn);toast("Kayıt silindi");
    }
    TextView deleteAction(){
        entryDeleteView=action(isActiveEntry()?"Sil":"Kaydı sil",0xffffaaa8,true,this::confirmEntryDelete);
        entryDeleteView.setContentDescription("Görev girişini sil");
        entryDeleteView.setBackground(ripple(0xff301b20,0,24));
        return entryDeleteView;
    }
    void entryActions(){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        entryFinishView=action("Bitir",ACCENT,true,()->{
            if(entryOpen)taskQuick(false,Integer.MAX_VALUE);
            saveCurrentEntry();
        });
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1.15f);
        left.rightMargin=dp(5);
        row.addView(entryFinishView,left);
        row.addView(deleteAction(),new LinearLayout.LayoutParams(0,-2,1));
        add(row,-2,5);
    }
    void showEntry(){
        boolean activeDraft=isActiveEntry();
        
        if(activeDraft)entryActions();
        else if(entryId!=null)add(deleteAction(),-2,5);
        button(name(catIndex(entryCat)),color(catIndex(entryCat)),true,()->new AlertDialog.Builder(this).setTitle("Görev").setSingleChoiceItems(NAMES,catIndex(entryCat),(d,i)->{entryCat=catIds[i];d.dismiss();show("entry");}).setNegativeButton("İptal",null).show());
        entryStartView=action("",ACCENT,false,()->editClock(true));add(entryStartView,-2,5);taskShortcuts(true);
        entryEndView=action("",ACCENT,false,()->editClock(false));add(entryEndView,-2,5);
        if(activeDraft){
            entryClearView=action("Bitişi temizle",ACCENT,false,()->{entryOpen=true;entryEnd=0;updateEntry();});add(entryClearView,-2,5);
        }
        entryDurationView=text("",12,MUTED);add(entryDurationView,-2,6);
        entryProblemView=text("",12,0xffffaaa8);add(entryProblemView,-2,6);
        entryFitView=action("",ACCENT,false,this::fitEntry);add(entryFitView,-2,5);
        updateEntry();
        button(entryNote.isEmpty()?"Not ekle":"Not · "+(entryNote.length()>24?entryNote.substring(0,24)+"…":entryNote),ACCENT,false,this::editNote);
        add(primaryAction("Kaydet",this::saveCurrentEntry),-2,10);
        if(activeDraft){
            int prev=previousCategory();if(prev>=0)button("Önceki · "+name(prev),ACCENT,false,()->{if(!activeEntryMatches()){toast("Aktif kayıt değişti");return;}new AlertDialog.Builder(this).setMessage("Taslak değişiklikler kaydedilmeden önceki aktiviteye dönülsün mü?").setNegativeButton("İptal",null).setPositiveButton("Dön",(d,w)->{if(activeEntryMatches())choose(prev);else toast("Aktif kayıt değişti");}).show();});
        }
    }

    void editNote(){
        EditText note=new EditText(this);
        note.setText(entryNote);
        note.setHint("Not");
        note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(250)});
        new AlertDialog.Builder(this).setTitle("Not").setView(note)
                .setNegativeButton("İptal",null)
                .setNeutralButton("Sesle",(d,w)->voiceNote("entry"))
                .setPositiveButton("Uygula",(d,w)->{
                    entryNote=note.getText().toString();
                    show("entry");
                }).show();
    }
    long adjustedClockTime(){
        if(adjustExactTime!=null&&(adjustExactTime-entryAnchor)/MIN==adjustDraft)return adjustExactTime;
        return entryAnchor+adjustDraft*MIN;
    }
    String adjustClockText(){return clockAt(adjustedClockTime());}
    String adjustDateText(){return stamp(adjustedClockTime(),"d MMM · HH:mm:ss");}
    void editClock(boolean start){
        long value=start?entryStart:entryOpen?System.currentTimeMillis():entryEnd;
        entryAnchor=shiftDay(midnight(Math.min(entryStart,value)),-7);
        adjustClock=true;adjustingStart=start;adjustMin=0;adjustExactTime=value;
        adjustDraft=(int)Math.max(0,(value-entryAnchor)/MIN);
        adjustMax=Math.max(20160,adjustDraft+10080);
        adjustLabel=start?"Başlangıç":"Bitiş";adjustReturn="entry";
        adjustAction=m->{long chosen=adjustedClockTime();if(start)entryStart=chosen;else{entryEnd=chosen;entryOpen=false;}};
        show("adjust");
    }
    void saveCurrentEntry(){
        if(isActiveEntry())saveActiveEntry();
        else saveEntry();
    }
    boolean validateEntry(long now){
        String problem=entryProblem(now,entryOccupied(now));
        if(problem==null&&catIndex(entryCat)<0)problem="Kategori seç.";
        if(problem==null)return true;
        if(page.equals("entry"))updateEntry();
        else if(adjustError!=null){adjustError.setText(problem);adjustError.setVisibility(View.VISIBLE);}
        toast(problem);
        return false;
    }
    void finishEntrySave(){
        requestQuickSync();
        show(entryReturn);
        Toast.makeText(this,"Kaydedildi",Toast.LENGTH_SHORT).show();
    }
    void saveEntry(){
        long now=System.currentTimeMillis();advance(now,false);
        if(!validateEntry(now))return;
        java.util.ArrayList<JSONObject> next=new java.util.ArrayList<>();
        for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l==null||l.optString("id").equals(entryId))continue;next.add(l);}
        try{next.add(new JSONObject().put("id",entryId==null?UUID.randomUUID().toString():entryId).put("cat",entryCat).put("start",entryStart).put("end",entryEnd).put("note",entryNote));next.sort(java.util.Comparator.comparingLong(l->l.optLong("start")));JSONArray previous=logs;logs=new JSONArray(next);if(!save()){logs=previous;return;}finishEntrySave();}catch(JSONException e){toast("Kayıt oluşturulamadı.");}
    }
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
        if(statsDays==1)showGoals(values);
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
    long lastCalendarMinute=-1;
    void refresh(){
        long now=System.currentTimeMillis();
        if(undoView!=null&&android.os.SystemClock.elapsedRealtime()>=undoUntil){
            undoLogs=null;undoView.setVisibility(View.GONE);undoView=null;
        }
        if(live!=null){
            String value=active>=0?fmt(now-started):"00:00:00";
            if(!value.contentEquals(live.getText()))live.setText(value);
        }
        if(ring!=null)ring.invalidate();
        if(calendarGrid!=null&&lastCalendarMinute!=now/MIN){
            lastCalendarMinute=now/MIN;
            if(calendarGrid.first!=historyStart()){calendarJump=true;show("calendar");return;}
            calendarGrid.invalidate();
        }
        updateEntryDuration(now);
    }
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
    void startSync(){updateSyncStatus("Eşitleme kuyruğunda");WatchSync.catchUp(this);WatchSync.kick(this,true,true);toast("Eşitleme isteği gönderildi.");}
    boolean isEditing(){return page.equals("entry")||page.equals("adjust");}
    void syncChanged(){
        String before=trackingSignature();
        load();
        boolean changed=!before.equals(trackingSignature());
        if(undoLogs!=null&&undoUntil>0&&!undoExpected.equals(trackingSignature())){undoLogs=null;if(undoView!=null){undoView.setVisibility(View.GONE);undoView=null;}}
        if(isEditing()){
            if(page.equals("entry")&&changed)updateEntry();
        }else if(!page.equals("vibration")){
            if(changed)show(page);else updateSyncStatus(syncStatus);
        }
    }
    void exportJson(){try{export=snapshot().toString();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"weartracker-watch.json");startActivityForResult(i,90);}catch(Exception e){Toast.makeText(this,"Dosya seçici bulunamadı",Toast.LENGTH_LONG).show();}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==91){load();String target=voiceTarget;voiceTarget="";if(result==RESULT_OK&&data!=null){java.util.ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()){String n=words.get(0);if(n.length()>250)n=n.substring(0,250);if(target.equals("active")&&active==voiceCat&&started==voiceStart&&active>=0){activeNote=n;save();show("home");}else if(target.equals("entry")&&page.equals("entry")){entryNote=n;show("entry");}else toast("Kayıt değişti; not eklenmedi.");}}return;}if(req==90&&result==RESULT_OK&&data!=null&&export!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IllegalStateException();out.write(export.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"Yedek kaydedildi",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Yedek kaydedilemedi",Toast.LENGTH_LONG).show();}}}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){if(scroll!=null&&e.getAction()==MotionEvent.ACTION_SCROLL&&e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)){float delta=e.getAxisValue(MotionEvent.AXIS_SCROLL);if(delta!=0){if(page.equals("adjust")){rotaryRemainder-=delta;int steps=(int)rotaryRemainder;if(steps!=0){rotaryRemainder-=steps;long at=android.os.SystemClock.elapsedRealtime();rotaryStreak=at-lastRotary<140?Math.min(12,rotaryStreak+1):0;lastRotary=at;int multiplier=adjustClock?(rotaryStreak>=7?15:rotaryStreak>=3?5:1):1;changeDraft(Math.max(-5,Math.min(5,steps))*multiplier);}return true;}scroll.scrollBy(0,Math.round(-delta*ViewConfiguration.get(this).getScaledVerticalScrollFactor()));return true;}}return super.dispatchGenericMotionEvent(e);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(!page.equals("entry")&&!page.equals("adjust"))show("home");}
    @Override public void onBackPressed(){if(page.equals("adjust"))leaveEditor(adjustReturn,false);else if(page.equals("entry"))leaveEditor(entryReturn,true);else if(page.equals("vibration"))show("settings");else if(!page.equals("home"))show("home");else super.onBackPressed();}
}
