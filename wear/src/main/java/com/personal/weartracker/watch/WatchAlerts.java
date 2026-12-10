package com.personal.weartracker.watch;

import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.*;

public final class WatchAlerts extends BroadcastReceiver {
    static final String IDLE="com.personal.weartracker.IDLE_ALERT", FOCUS="com.personal.weartracker.FOCUS_ALERT", RETRY="com.personal.weartracker.SYNC_RETRY";
    static final long MIN=60000L;
    static JSONObject state(Context c){try{return new JSONObject(c.getSharedPreferences("native_watch_v1",Context.MODE_PRIVATE).getString("state","{}"));}catch(Exception e){return new JSONObject();}}
    static PendingIntent alarm(Context c,String action,int code){return PendingIntent.getBroadcast(c,code,new Intent(c,WatchAlerts.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void schedule(Context c){
        try{
            AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(am==null)return;
            JSONObject s=state(c);long now=System.currentTimeMillis();int interval=s.optInt("reminderMinutes",0);int active=s.optInt("active",-1);
            PendingIntent idle=alarm(c,IDLE,31),focus=alarm(c,FOCUS,32);am.cancel(idle);am.cancel(focus);PendingIntent retry=alarm(c,RETRY,33);am.cancel(retry);if(s.optBoolean("autoSync",true)&&!WatchSync.queue(c).getString("request","").isEmpty())am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,now+5*MIN,retry);
            android.content.SharedPreferences prefs=c.getSharedPreferences("watch_alerts",Context.MODE_PRIVATE);
            if(interval>0&&active<0){long from=Math.max(s.optLong("idleSince",now),prefs.getLong("lastIdle",0));long when=Math.max(now+1000,from+interval*MIN);am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,idle);}
            long end=s.optLong("deadline",0);if(s.optBoolean("focusAlerts",false)&&s.optInt("focusState")==1&&end>0&&prefs.getLong("lastFocus",0)!=end)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(now+1000,end),focus);
        }catch(Exception ignored){}
    }
    @Override public void onReceive(Context c,Intent i){
        String action=i.getAction();
        if(WatchVibration.ACTION.equals(action)){
            if(!WatchVibration.deliverIfDue(c))WatchVibration.schedule(c);
            return;
        }
        if(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)){
            WatchVibration.schedule(c);
            return;
        }
        if(Intent.ACTION_BOOT_COMPLETED.equals(action))WatchVibration.restartAfterBoot(c);
        else if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))WatchVibration.schedule(c);
        if(RETRY.equals(i.getAction())){WatchSync.catchUp(c);WatchSync.kick(c,false,true);schedule(c);return;}
        JSONObject s=state(c);long now=System.currentTimeMillis();android.content.SharedPreferences prefs=c.getSharedPreferences("watch_alerts",Context.MODE_PRIVATE);
        if(IDLE.equals(i.getAction())&&s.optInt("reminderMinutes",0)>0&&s.optInt("active",-1)<0){
            long from=Math.max(s.optLong("idleSince",now),prefs.getLong("lastIdle",0));
            if(now>=from+s.optInt("reminderMinutes")*MIN){
                boolean planned=false;JSONArray logs=s.optJSONArray("logs");if(logs!=null)for(int k=0;k<logs.length();k++){JSONObject l=logs.optJSONObject(k);if(l!=null&&l.optLong("start")<=now&&now<l.optLong("end")){planned=true;break;}}
                if(!planned)notify(c,31,"Aktivite kaydı yok","Yeni aktivite başlatmak için dokun.");
                prefs.edit().putLong("lastIdle",now).apply();
            }
        }else if(FOCUS.equals(i.getAction())&&s.optBoolean("focusAlerts",false)&&s.optInt("focusState")==1){
            long end=s.optLong("deadline",0);if(end>0&&now>=end&&prefs.getLong("lastFocus",0)!=end){notify(c,32,"Odak süresi doldu","Bir sonraki seans için WearTracker'ı aç.");prefs.edit().putLong("lastFocus",end).apply();}
        }
        schedule(c);
    }
    static void notify(Context c,int id,String title,String content){
        try{
            if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
            NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm==null)return;
            NotificationChannel channel=new NotificationChannel("weartracker_alerts","WearTracker hatırlatıcıları",NotificationManager.IMPORTANCE_HIGH);channel.enableVibration(true);channel.setVibrationPattern(new long[]{0,160,100,160});nm.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(c,40,new Intent(c,WatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            nm.notify(id,new Notification.Builder(c,"weartracker_alerts").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(content).setContentIntent(open).setAutoCancel(true).setLocalOnly(true).build());
        }catch(Exception ignored){}
    }
}
