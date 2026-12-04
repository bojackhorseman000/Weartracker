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
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import java.util.UUID;

public class WatchActivity extends Activity {
    static final long MIN=60000L;
    static final int WHITE=0xfff4f4f5, MUTED=0xffa8a8ab, ACCENT=0xffb9d6cf;
    static final String[] NAMES={"Uyku","Kişisel Bakım","Yeme-İçme","Ev İşleri","Dış İşler","Ulaşım","Ders / Okul","Öğrenme","Üretken","Fiziksel Aktivite","Sosyal","Eğlence","Dinlenme","Amaçsız","Bekleme"};
    static final String[] COLORS={"#cfd9e2","#e2f4db","#faf3d8","#e4dbd0","#fbe4d8","#e9e9e9","#d1e5d0","#cdeae6","#d6d4ea","#e2d1ea","#d9ecf9","#f8d3df","#f0eeec","#f8d5d3","#d6d6d6"};
    final Handler handler=new Handler(Looper.getMainLooper());
    SharedPreferences store; JSONArray logs=new JSONArray(); int active=-1, phase=0, focusState=0, count=0, cycle=0, work=25, rest=5, longRest=30, workCat=6, restCat=12, every=4;
    long started=0, deadline=0, remaining=25*MIN, duration=25*MIN; boolean longOn=true; String page="home";
    LinearLayout body; ScrollView scroll; TextView live,subtitle,adjustValue; Ring ring; String export;
    int statsDays=1,adjustDraft=1,adjustMin=1,adjustMax=180; String adjustLabel="",adjustReturn="settings"; boolean adjustElapsed=false; IntAction adjustAction; float rotaryRemainder=0;
    final Runnable ticker=new Runnable(){public void run(){boolean changed=advance(System.currentTimeMillis(),true);if(changed)show(page.equals("adjust")&&adjustElapsed?"home":page);else refresh();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);store=getSharedPreferences("native_watch_v1",MODE_PRIVATE);load();advance(System.currentTimeMillis(),false);show("home");}
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int color(int i){return i>=0&&i<COLORS.length?Color.parseColor(COLORS[i]):ACCENT;}
    String name(int i){return i>=0&&i<NAMES.length?NAMES[i]:"Aktivite seç";}
    int safeCat(int i,int fallback){return i>=0&&i<NAMES.length?i:fallback;}
    void load(){try{JSONObject o=new JSONObject(store.getString("state","{}"));logs=o.optJSONArray("logs");if(logs==null)logs=new JSONArray();active=safeCat(o.optInt("active",-1),-1);started=o.optLong("started",0);if(started<=0||started>System.currentTimeMillis())active=-1;phase=Math.max(0,Math.min(2,o.optInt("phase")));focusState=Math.max(0,Math.min(2,o.optInt("focusState")));deadline=o.optLong("deadline");work=Math.max(1,Math.min(180,o.optInt("work",25)));rest=Math.max(1,Math.min(120,o.optInt("rest",5)));longRest=Math.max(1,Math.min(180,o.optInt("longRest",30)));every=Math.max(1,Math.min(12,o.optInt("every",4)));longOn=o.optBoolean("longOn",true);duration=Math.max(MIN,o.optLong("duration",phaseMinutes()*MIN));remaining=Math.max(0,Math.min(duration,o.optLong("remaining",duration)));count=Math.max(0,o.optInt("count"));cycle=Math.max(0,Math.min(every,o.optInt("cycle")));workCat=safeCat(o.optInt("workCat",6),6);restCat=safeCat(o.optInt("restCat",12),12);if(focusState==1&&deadline<=0){focusState=0;deadline=0;remaining=duration;}}catch(Exception e){Toast.makeText(this,"Kayıt okunamadı",Toast.LENGTH_LONG).show();}}
    void save(){try{JSONObject o=new JSONObject();o.put("logs",logs);o.put("active",active);o.put("started",started);o.put("phase",phase);o.put("focusState",focusState);o.put("deadline",deadline);o.put("remaining",remaining);o.put("duration",duration);o.put("count",count);o.put("cycle",cycle);o.put("work",work);o.put("rest",rest);o.put("longRest",longRest);o.put("every",every);o.put("longOn",longOn);o.put("workCat",workCat);o.put("restCat",restCat);if(!store.edit().putString("state",o.toString()).commit())Toast.makeText(this,"Kayıt saklanamadı",Toast.LENGTH_LONG).show();}catch(JSONException e){Toast.makeText(this,"Kayıt hatası",Toast.LENGTH_LONG).show();}}
    void closeActive(long end){if(active>=0&&end>started){try{JSONObject l=new JSONObject();l.put("id",UUID.randomUUID().toString());l.put("cat","c"+active);l.put("start",started);l.put("end",end);l.put("note","");logs.put(l);}catch(JSONException e){throw new IllegalStateException(e);}}active=-1;started=0;}
    void switchTo(int i,long now){if(active==i)return;closeActive(now);active=i;started=i>=0?now:0;}
    void stopActivity(){choose(-1);}
    void selectCategory(int i){if(active==i){show("home");return;}choose(i);}
    void choose(int i){long now=System.currentTimeMillis();advance(now,false);int next=i;if(focusState==1){remaining=Math.max(0,deadline-now);focusState=2;deadline=0;closeActive(now);}switchTo(next,now);save();show("home");}
    int phaseMinutes(){return phase==0?work:phase==1?rest:longRest;}
    String phaseName(){return phase==0?"Çalışma":phase==1?"Kısa mola":"Uzun mola";}
    void ready(int p){phase=p;focusState=0;deadline=0;duration=remaining=phaseMinutes()*MIN;}
    void nextPhase(boolean completed,long at){if(focusState==1)closeActive(at);if(phase==0){if(completed){count++;cycle++;}if(longOn&&cycle>=every)ready(2);else {if(!longOn&&cycle>=every)cycle=0;ready(1);}}else{if(phase==2)cycle=0;ready(0);}save();}
    boolean advance(long now,boolean sound){if(focusState!=1||now<deadline)return false;long end=deadline;nextPhase(true,end);if(sound){try{android.media.ToneGenerator tone=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,65);tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,300);handler.postDelayed(tone::release,500);}catch(Exception ignored){}}return true;}
    void toggleFocus(){long now=System.currentTimeMillis();if(advance(now,false)){show("focus");return;}if(focusState==1){remaining=Math.max(0,deadline-now);closeActive(now);focusState=2;deadline=0;}else{switchTo(phase==0?workCat:restCat,now);deadline=now+remaining;focusState=1;}save();show("focus");}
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
        if(active>=0)items.add(active);
        for(int i=logs.length()-1;i>=0&&items.size()<4;i--){JSONObject l=logs.optJSONObject(i);if(l==null)continue;try{int c=Integer.parseInt(l.optString("cat").substring(1));if(safeCat(c,-1)>=0)items.add(c);}catch(Exception ignored){}}
        for(int c:new int[]{6,12,2,0})if(items.size()<4)items.add(c);
        return new java.util.ArrayList<>(items);
    }
    void categoryRow(int index){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(13),dp(5),dp(10),dp(5));row.setMinimumHeight(dp(44));boolean selected=active==index;
        row.setBackground(bg(selected?0xff15201b:0xff141416,selected?color(index):0,24));
        View dot=new View(this);dot.setBackground(bg(color(index),0,8));LinearLayout.LayoutParams dotParams=new LinearLayout.LayoutParams(dp(8),dp(8));dotParams.rightMargin=dp(9);row.addView(dot,dotParams);
        TextView label=text(name(index),13,WHITE);label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setMaxLines(2);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if(selected){TextView mark=text("✓",14,color(index));row.addView(mark,new LinearLayout.LayoutParams(dp(16),-2));}
        row.setClickable(true);row.setFocusable(true);row.setContentDescription(name(index)+(selected?", aktif":""));row.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);selectCategory(index);});add(row,-2,5);
    }
    void activePanel(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);panel.setPadding(dp(5),dp(8),dp(5),dp(9));
        if(active>=0)panel.setBackground(bg(0xff0b0d0c,color(active),22));
        subtitle=text(active>=0?name(active):"Aktif kayıt yok",13,active>=0?color(active):MUTED);subtitle.setMaxLines(2);panel.addView(subtitle,new LinearLayout.LayoutParams(-1,-2));
        live=text(active>=0?fmt(System.currentTimeMillis()-started):"00:00:00",26,WHITE);live.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));LinearLayout.LayoutParams time=new LinearLayout.LayoutParams(-1,-2);time.topMargin=dp(4);panel.addView(live,time);if(active>=0){TextView hint=text("Süreye dokun · düzenle",10,MUTED);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(3);panel.addView(hint,hp);}
        panel.setClickable(true);panel.setFocusable(true);panel.setContentDescription(active>=0?"Geçen süreyi düzenle":"Aktivite seç");panel.setOnClickListener(v->{if(active>=0)editElapsed();else show("cats");});add(panel,-2,5);
    }
    void show(String target){page=target;live=null;subtitle=null;ring=null;adjustValue=null;rotaryRemainder=0;ScrollView sc=new ScrollView(this);scroll=sc;sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);sc.setBackgroundColor(Color.BLACK);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER_HORIZONTAL);int width=getResources().getConfiguration().screenWidthDp;int pad=Math.max(16,Math.round(width*.12f));body.setPadding(dp(pad),dp(15),dp(pad),dp(27));sc.addView(body,new ScrollView.LayoutParams(-1,-2));setContentView(sc);
      if(target.equals("home")){
        title("WearTracker");activePanel();
        if(active>=0)pair("Değiştir",ACCENT,false,()->show("cats"),"Durdur",color(active),true,this::stopActivity);
        else button("Aktivite seç",ACCENT,true,()->show("cats"));
        pair("Odak",ACCENT,focusState==1,()->show("focus"),"Rapor",ACCENT,false,()->show("day"));
        TextView label=text("Hızlı seçim",11,MUTED);add(label,-2,11);for(int i:recent())categoryRow(i);
        button("Tüm kategoriler",ACCENT,false,()->show("cats"));button("Ayarlar",ACCENT,false,()->show("settings"));
      }
      else if(target.equals("cats")){
        title("Aktivite seç");java.util.ArrayList<Integer> recent=recent();for(int i:recent)categoryRow(i);
        TextView label=text("Tüm kategoriler",11,MUTED);add(label,-2,11);for(int i=0;i<NAMES.length;i++)if(!recent.contains(i))categoryRow(i);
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
      else if(target.equals("day")){showStats(width);}
      else if(target.equals("adjust")){
        title(adjustLabel);
        adjustValue=text(String.valueOf(adjustDraft),42,WHITE);add(adjustValue,-2,12);
        add(text(adjustElapsed?"Dakika önce · çerçeveyi döndür":"Çerçeveyi döndür",11,MUTED),-2,3);
        pair("−",ACCENT,false,()->changeDraft(-1),"+",ACCENT,false,()->changeDraft(1));
        pair("İptal",ACCENT,false,()->show(adjustReturn),"Kaydet",ACCENT,true,()->{try{if(adjustAction!=null){adjustAction.set(adjustDraft);save();}show(adjustReturn);}catch(IllegalArgumentException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}});
      }
      else {title("Ayarlar");button("Çalışma · "+work+" dk",ACCENT,false,()->number("Çalışma",work,180,v->{work=v;}));button("Kısa mola · "+rest+" dk",ACCENT,false,()->number("Kısa mola",rest,120,v->{rest=v;}));button("Uzun mola · "+longRest+" dk",ACCENT,false,()->number("Uzun mola",longRest,180,v->{longRest=v;}));button("Uzun mola "+(longOn?"açık":"kapalı"),ACCENT,false,()->{longOn=!longOn;save();show("settings");});button("Seans · "+every,ACCENT,false,()->number("Seans sayısı",every,12,v->{every=v;}));button("İş · "+name(workCat),ACCENT,false,()->categorySetting(true));button("Mola · "+name(restCat),ACCENT,false,()->categorySetting(false));button("JSON dışa aktar",ACCENT,false,this::exportJson);button("Geri",ACCENT,false,()->show("home"));}
      refresh();
    }
    interface IntAction{void set(int value);}
    void openAdjust(String label,int initial,int max,String back,IntAction action){
        adjustElapsed=false;adjustMin=1;adjustLabel=label;adjustMax=max;adjustDraft=Math.max(adjustMin,Math.min(max,initial));adjustReturn=back;adjustAction=action;show("adjust");
    }
    void editElapsed(){
        long now=System.currentTimeMillis();if(advance(now,false)||active<0){show("home");return;}
        final int expectedCat=active;final long expectedStart=started;
        adjustElapsed=true;adjustMin=0;
        int elapsed=(int)Math.min(Integer.MAX_VALUE/2,Math.max(0,(now-started)/MIN));
        adjustMax=Math.max(10080,elapsed);adjustDraft=elapsed;adjustLabel="Kaç dakikadır?";adjustReturn="home";
        adjustAction=minutes->{
            long savedAt=System.currentTimeMillis();
            if(focusState==1&&savedAt>=deadline||active!=expectedCat||started!=expectedStart)throw new IllegalArgumentException("Kayıt değişti. Yeniden aç.");
            long candidate=savedAt-minutes*MIN;
            for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&overlap(candidate,savedAt,l.optLong("start"),l.optLong("end"))>0)throw new IllegalArgumentException("Önceki kayıtla çakışıyor. Süreyi azalt.");}
            started=candidate;
        };
        show("adjust");
    }
    void changeDraft(int step){int next=Math.max(adjustMin,Math.min(adjustMax,adjustDraft+step));if(next==adjustDraft)return;adjustDraft=next;if(adjustValue!=null){adjustValue.setText(String.valueOf(adjustDraft));adjustValue.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}}
    void number(String label,int initial,int max,IntAction action){
        if(focusState!=0){Toast.makeText(this,"Önce odak seansını durdur",Toast.LENGTH_SHORT).show();return;}
        openAdjust(label,initial,max,"settings",v->{action.set(v);cycle=Math.min(cycle,every);ready(phase);});
    }
    String compactTime(long ms){long minutes=Math.max(0,ms)/MIN;return minutes>=60?(minutes/60)+"sa "+(minutes%60)+"dk":minutes>0?minutes+" dk":(Math.max(0,ms)/1000)+" sn";}
    long periodStart(int days,long now){Calendar cal=Calendar.getInstance();cal.setTimeInMillis(now);cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);cal.add(Calendar.DAY_OF_YEAR,1-days);return cal.getTimeInMillis();}
    static long overlap(long start,long end,long from,long to){return Math.max(0,Math.min(end,to)-Math.max(start,from));}
    long[] stats(long from,long now){long[] values=new long[NAMES.length];for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l==null)continue;try{int c=Integer.parseInt(l.optString("cat").substring(1));if(c>=0&&c<values.length)values[c]+=overlap(l.optLong("start"),l.optLong("end"),from,now);}catch(Exception ignored){}}if(active>=0)values[active]+=overlap(started,now,from,now);return values;}
    void showStats(int width){
        title("İstatistik");
        LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);
        for(int days:new int[]{1,7,30}){TextView tab=action(days==1?"Gün":days+"g",ACCENT,statsDays==days,()->{statsDays=days;show("day");});tab.setTextSize(11);tab.setPadding(dp(2),dp(5),dp(2),dp(5));LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-2,1);tp.leftMargin=dp(2);tp.rightMargin=dp(2);tabs.addView(tab,tp);}add(tabs,-2,7);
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
            TextView label=text(name(index),12,color(index));label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setMaxLines(2);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            TextView value=text(compactTime(values[index]),11,WHITE);row.addView(value,new LinearLayout.LayoutParams(-2,-2));add(row,-2,12);
            final float share=sum>0?(float)values[index]/sum:0;
            View bar=new View(this){final Paint paint=new Paint(3);@Override protected void onDraw(Canvas canvas){paint.setColor(0xff242426);canvas.drawRoundRect(0,0,getWidth(),getHeight(),dp(2),dp(2),paint);paint.setColor(color(index));canvas.drawRoundRect(0,0,getWidth()*share,getHeight(),dp(2),dp(2),paint);}};add(bar,4,5);
        }
        button("Geri",ACCENT,false,()->show("home"));
    }
    class StatsRing extends View{
        final long[] values;final long total,budget;final Paint p=new Paint(3);
        StatsRing(long[] values,long total,long budget){super(WatchActivity.this);this.values=values;this.total=total;this.budget=budget;setContentDescription("Kayıtlı süre "+compactTime(total));}
        @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(8);if(r<=0)return;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(8));p.setStrokeCap(Paint.Cap.BUTT);p.setColor(0xff252528);c.drawCircle(x,y,r,p);
            float angle=-90;long denominator=Math.max(1,Math.max(total,budget));for(int i=0;i<values.length;i++){float sweep=360f*values[i]/denominator;if(sweep<=0)continue;p.setColor(color(i));c.drawArc(x-r,y-r,x+r,y+r,angle,sweep,false,p);angle+=sweep;}
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setColor(WHITE);p.setTextSize(dp(18));p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));c.drawText(compactTime(total),x,y+dp(2),p);p.setColor(MUTED);p.setTextSize(dp(10));p.setTypeface(Typeface.DEFAULT);c.drawText("Kayıtlı",x,y+dp(17),p);
        }
    }
    void categorySetting(boolean isWork){if(focusState!=0){Toast.makeText(this,"Önce seansı durdur",Toast.LENGTH_SHORT).show();return;}new AlertDialog.Builder(this).setTitle(isWork?"Çalışma kategorisi":"Mola kategorisi").setSingleChoiceItems(NAMES,isWork?workCat:restCat,(dialog,which)->{if(isWork)workCat=which;else restCat=which;save();dialog.dismiss();show("settings");}).setNegativeButton("İptal",null).show();}
    void refresh(){if(live!=null)live.setText(active>=0?fmt(System.currentTimeMillis()-started):"00:00:00");if(ring!=null)ring.invalidate();}
    class Ring extends View{final Paint p=new Paint(3);Ring(){super(WatchActivity.this);}protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(6);long left=focusState==1?Math.max(0,deadline-System.currentTimeMillis()):remaining;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(6));p.setColor(0xff252528);c.drawCircle(x,y,r,p);p.setColor(WHITE);p.setStrokeCap(Paint.Cap.ROUND);c.drawArc(x-r,y-r,x+r,y+r,-90,360f*Math.min(1f,(float)left/Math.max(1,duration)),false,p);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(26));c.drawText(countdown(left),x,y-(p.ascent()+p.descent())/2,p);}}
    void exportJson(){try{JSONObject o=new JSONObject();o.put("version",1);JSONArray cats=new JSONArray();for(int i=0;i<NAMES.length;i++){JSONObject cat=new JSONObject();cat.put("id","c"+i);cat.put("name",NAMES[i]);cat.put("desc","");cat.put("color",COLORS[i]);cat.put("goal",0);cat.put("goalType","min");cats.put(cat);}o.put("cats",cats);o.put("logs",logs);if(active>=0){JSONObject a=new JSONObject();a.put("cat","c"+active);a.put("start",started);a.put("note","");o.put("active",a);}else o.put("active",JSONObject.NULL);export=o.toString();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"weartracker-watch.json");startActivityForResult(i,90);}catch(Exception e){Toast.makeText(this,"Dosya seçici bulunamadı",Toast.LENGTH_LONG).show();}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==90&&result==RESULT_OK&&data!=null&&export!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IllegalStateException();out.write(export.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"Yedek kaydedildi",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Yedek kaydedilemedi",Toast.LENGTH_LONG).show();}}}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){if(scroll!=null&&e.getAction()==MotionEvent.ACTION_SCROLL&&e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)){float delta=e.getAxisValue(MotionEvent.AXIS_SCROLL);if(delta!=0){if(page.equals("adjust")){rotaryRemainder-=delta;int steps=(int)rotaryRemainder;if(steps!=0){rotaryRemainder-=steps;changeDraft(Math.max(-5,Math.min(5,steps)));}return true;}scroll.scrollBy(0,Math.round(-delta*ViewConfiguration.get(this).getScaledVerticalScrollFactor()));return true;}}return super.dispatchGenericMotionEvent(e);}
    @Override public void onBackPressed(){if(page.equals("adjust"))show(adjustReturn);else if(!page.equals("home"))show("home");else super.onBackPressed();}
}