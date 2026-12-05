package com.personal.weartracker.watch;
import android.content.*;
import android.os.*;
import android.util.Log;
import com.personal.weartracker.sync.*;
import com.google.android.gms.wearable.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** All local state changes run on the main looper, even when the UI is closed. */
final class WatchSync {
    static final Handler main=new Handler(Looper.getMainLooper());
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static WatchActivity visible;
    static String lastPublished="";
    static boolean publishing=false,scanning=false;
    static long lastRetry=0,lastCheck=0;
    static SharedPreferences state(Context c){return c.getSharedPreferences("native_watch_v1",Context.MODE_PRIVATE);}
    static SharedPreferences queue(Context c){return c.getSharedPreferences("wear_sync_v2",Context.MODE_PRIVATE);}
    static JSONObject disk(Context c)throws JSONException{return new JSONObject(state(c).getString("state","{}"));}
    static void attach(WatchActivity a){visible=a;}
    static void detach(WatchActivity a){if(visible==a)visible=null;drain(a);}
    static JSONObject snapshot(JSONObject s)throws JSONException{
        JSONArray cats=s.getJSONArray("cats");int i=s.optInt("active",-1);
        JSONObject active=i>=0&&i<cats.length()?new JSONObject().put("cat",cats.getJSONObject(i).getString("id")).put("start",s.optLong("started")).put("note",s.optString("activeNote")):null;
        JSONObject out=new JSONObject().put("version",1).put("cats",cats).put("logs",s.getJSONArray("logs")).put("active",active==null?JSONObject.NULL:active);
        JSONArray archive=s.optJSONArray("conflicts");if(archive!=null&&archive.length()>0)out.put("conflicts",archive);
        return out;
    }
    static void status(Context c,String message){queue(c).edit().putString("status",message).apply();if(visible!=null){visible.syncStatus=message;if(visible.page.equals("settings"))visible.show("settings");}}
    static void kick(Context ctx,boolean manual,boolean force){
        Context c=ctx.getApplicationContext();if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->kick(c,manual,force));return;}
        try{
            JSONObject s=disk(c);if(!s.has("cats")||!manual&&!s.optBoolean("autoSync",true)||publishing)return;
            SharedPreferences q=queue(c);String raw=q.getString("request","");
            JSONObject req=raw.isEmpty()?null:new JSONObject(raw);
            if(req!=null&&req.optString("token").equals(s.optString("appliedSyncToken"))){q.edit().remove("request").remove("inbox").commit();req=null;}
            JSONObject local=snapshot(s),base=s.optJSONObject("syncBase");
            if(req==null){
                JSONArray conflicts=local.optJSONArray("conflicts");
                if(!force&&!q.getBoolean("pull",false)&&base!=null&&MergeEngine.equalTracking(local,base)&&(conflicts==null||conflicts.length()==0))return;
                String client=q.getString("client","");if(client.isEmpty())client=UUID.randomUUID().toString();long seq=q.getLong("seq",0)+1;
                req=new JSONObject().put("token",UUID.randomUUID().toString()).put("client",client).put("seq",seq).put("state",local).put("base",base==null?JSONObject.NULL:base);
                if(!q.edit().putString("request",req.toString()).putString("client",client).putLong("seq",seq).putBoolean("pull",false).commit())throw new IllegalStateException("Eşitleme kuyruğu saklanamadı");WatchAlerts.schedule(c);
            }
            String token=req.getString("token");
            if(!force&&token.equals(lastPublished))return;
            if(force&&!manual&&token.equals(lastPublished)&&System.currentTimeMillis()-lastRetry<5000)return;
            lastRetry=System.currentTimeMillis();publishing=true;
            JSONObject send=req;
            worker.execute(()->{
                try{SyncData.put(c,SyncWire.V2_REQUEST,send).addOnCompleteListener(task->{publishing=false;if(task.isSuccessful()){String still=queue(c).getString("request","");try{if(!still.isEmpty()&&token.equals(new JSONObject(still).optString("token"))){lastPublished=token;status(c,"Bağlantı bekleniyor / aktarım sırada");}else kick(c,false,false);}catch(Exception ignored){}}else{lastPublished="";status(c,"Aktarım bekliyor");}});}
                catch(Exception e){main.post(()->{publishing=false;lastPublished="";status(c,"Aktarım bekliyor: "+e.getMessage());});}
            });
        }catch(Exception e){status(c,"Eşitleme bekliyor: "+e.getMessage());}
    }
    static void receive(Context ctx,JSONObject ack){
        Context c=ctx.getApplicationContext();java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        main.post(()->{try{
            String pending=queue(c).getString("request","");if(pending.isEmpty()||!new JSONObject(pending).optString("token").equals(ack.optString("token")))return;
            if(!ack.optBoolean("ok")){status(c,ack.optString("error","Eşitleme bekliyor"));lastPublished="";WatchAlerts.schedule(c);return;}
            if(!queue(c).edit().putString("inbox",ack.toString()).commit())throw new IllegalStateException("Yanıt saklanamadı");
            drain(c);
        }catch(Exception e){status(c,"Yanıt bekliyor: "+e.getMessage());}finally{done.countDown();}});
        if(Looper.myLooper()!=Looper.getMainLooper())try{done.await(10,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
    static int index(JSONArray cats,String id){if(cats!=null)for(int i=0;i<cats.length();i++)if(id.equals(cats.optJSONObject(i).optString("id")))return i;return -1;}
    static String categoryId(JSONArray cats,int i){return cats!=null&&i>=0&&i<cats.length()?cats.optJSONObject(i).optString("id"):"";}
    static void drain(Context ctx){
        Context c=ctx.getApplicationContext();if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->drain(c));return;}
        if(visible!=null&&visible.isEditing())return;
        try{
            SharedPreferences q=queue(c);String inbox=q.getString("inbox",""),pending=q.getString("request","");if(inbox.isEmpty()||pending.isEmpty())return;
            JSONObject ack=new JSONObject(inbox),req=new JSONObject(pending),s=disk(c);String token=ack.getString("token");
            if(!token.equals(req.optString("token")))return;
            if(token.equals(s.optString("appliedSyncToken"))){q.edit().remove("inbox").remove("request").commit();return;}
            JSONObject sent=req.getJSONObject("state"),local=snapshot(s),remote=ack.getJSONObject("state");
            // Archives included in this request have already reached the phone.
            Set<String> delivered=new HashSet<>();JSONArray sa=sent.optJSONArray("conflicts");if(sa!=null)for(int i=0;i<sa.length();i++)delivered.add(sa.getJSONObject(i).getString("id"));
            JSONArray left=new JSONArray(),la=local.optJSONArray("conflicts");if(la!=null)for(int i=0;i<la.length();i++)if(!delivered.contains(la.getJSONObject(i).getString("id")))left.put(la.getJSONObject(i));
            local.put("conflicts",left);local.put("cats",remote.getJSONArray("cats"));
            JSONObject merged=MergeEngine.merge(local,remote,sent,System.currentTimeMillis());
            JSONArray cats=merged.getJSONArray("cats"),oldCats=s.getJSONArray("cats");
            JSONObject before=local.optJSONObject("active"),active=merged.optJSONObject("active");
            if(s.optInt("focusState")==1&&!MergeEngine.same(before,active)){s.put("remaining",Math.max(0,s.optLong("deadline")-System.currentTimeMillis())).put("focusState",2).put("deadline",0);}
            int work=index(cats,categoryId(oldCats,s.optInt("workCat",6))),rest=index(cats,categoryId(oldCats,s.optInt("restCat",12)));
            int ai=active==null?-1:index(cats,active.optString("cat"));
            long now=System.currentTimeMillis();s.put("cats",cats).put("logs",merged.getJSONArray("logs")).put("active",ai).put("started",active==null?0:active.getLong("start")).put("activeNote",active==null?"":active.optString("note")).put("idleSince",ai>=0?0:s.optLong("idleSince")>0?s.optLong("idleSince"):now);
            s.put("workCat",Math.max(0,work)).put("restCat",Math.max(0,rest)).put("syncBase",remote).put("appliedSyncToken",token).put("lastSyncAt",now).put("conflicts",merged.getJSONArray("conflicts")).put("syncStatus","Telefonla eşitlendi.");
            if(!state(c).edit().putString("state",s.toString()).commit())throw new IllegalStateException("Saat kaydı saklanamadı");
            q.edit().remove("request").remove("inbox").putString("status","Telefonla eşitlendi.").commit();lastPublished="";
            WatchAlerts.schedule(c);WatchGlance.refresh(c);
            if(visible!=null)visible.syncChanged();
            kick(c,false,false);
        }catch(Exception e){status(c,"Eşitleme bekliyor: "+e.getMessage());Log.w("WearTracker","Ack apply",e);}
    }
    static void maybeRetry(Context c){long now=System.currentTimeMillis();if(now-lastCheck<30000)return;lastCheck=now;if(!queue(c).getString("request","").isEmpty()){catchUp(c);kick(c,false,now-lastRetry>=120000||lastPublished.isEmpty());}}
    static void signal(Context c){main.post(()->{queue(c).edit().putBoolean("pull",true).commit();kick(c,false,true);});}
    static void handle(Context c,DataItem item,String own){
        String path=item.getUri().getPath();if(path==null)return;
        try{if(path.equals(SyncWire.V2_ACK+own))receive(c,SyncData.read(c,item));else if(path.equals(SyncWire.V2_SIGNAL))signal(c);}
        catch(Exception e){Log.w("WearTracker","Receive sync",e);}
    }
    static void catchUp(Context ctx){
        Context c=ctx.getApplicationContext();if(scanning)return;scanning=true;
        Wearable.getNodeClient(c).getLocalNode().addOnSuccessListener(node->Wearable.getDataClient(c).getDataItems().addOnCompleteListener(task->{
            scanning=false;if(!task.isSuccessful())return;DataItemBuffer items=task.getResult();
            try{for(DataItem item:items){DataItem copy=item.freeze();if((SyncWire.V2_ACK+node.getId()).equals(copy.getUri().getPath()))worker.execute(()->handle(c,copy,node.getId()));}}finally{items.release();}
        })).addOnFailureListener(e->scanning=false);
    }
}