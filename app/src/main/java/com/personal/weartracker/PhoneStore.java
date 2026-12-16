package com.personal.weartracker;
import android.content.*;
import android.util.Log;
import org.json.*;
import com.personal.weartracker.sync.*;
import java.util.*;

final class PhoneStore {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("weartracker_native_v2",Context.MODE_PRIVATE);}
    static synchronized String read(Context c){return prefs(c).getString("state","");}
    static void signal(Context c){try{SyncData.put(c,SyncWire.V2_SIGNAL,null).addOnFailureListener(e->Log.w("WearTracker","Sync signal queued locally",e));}catch(Exception e){Log.w("WearTracker","Sync signal",e);}}
    static void unlinkFocus(JSONObject before,JSONObject after)throws JSONException{
        JSONObject focus=after.optJSONObject("focus");if(focus==null)return;
        JSONObject link=focus.optJSONObject("link"),active=after.optJSONObject("active");
        if(link!=null&&(active==null||!link.optString("cat").equals(active.optString("cat"))||link.optLong("start")!=active.optLong("start")))focus.put("link",JSONObject.NULL);
    }
    // Keep the edit check and write under the same lock as incoming watch changes.
    static synchronized String saveEntry(Context c,String raw,String baseRaw)throws Exception{
        if(!read(c).equals(baseRaw))return "stale";
        return saveUi(c,raw,baseRaw);
    }
    static synchronized String saveUi(Context c,String raw,String baseRaw)throws Exception{
        JSONObject ui=new JSONObject(raw);MergeEngine.projection(ui);
        String current=read(c);JSONObject existing=current.isEmpty()?null:new JSONObject(current);
        JSONObject merged=ui;
        if(existing!=null&&!current.equals(baseRaw)){
            if(baseRaw==null||baseRaw.isEmpty())return current;
            merged=MergeEngine.merge(ui,existing,new JSONObject(baseRaw),System.currentTimeMillis());
            if(ui.optJSONObject("focus")==null)merged.put("focus",existing.optJSONObject("focus"));
        }
        if(existing!=null){
            // Keep unresolved originals even after a backup import or local edit.
            LinkedHashMap<String,JSONObject> conflicts=new LinkedHashMap<>();
            for(JSONArray arr:new JSONArray[]{existing.optJSONArray("conflicts"),merged.optJSONArray("conflicts")})if(arr!=null)for(int i=0;i<arr.length();i++){JSONObject v=arr.getJSONObject(i);conflicts.put(v.getString("id"),v);}
            merged.put("conflicts",new JSONArray(conflicts.values()));
        }
        if(existing!=null)merged.put("_lastSyncAt",Math.max(existing.optLong("_lastSyncAt"),merged.optLong("_lastSyncAt")));
        unlinkFocus(existing,merged);
        boolean changed=existing==null||!MergeEngine.equalTracking(existing,merged);
        String out=merged.toString();
        if(!prefs(c).edit().putString("state",out).commit())throw new IllegalStateException("Telefon kaydı saklanamadı");
        if(changed)signal(c);if(existing==null)PhoneSyncService.catchUp(c.getApplicationContext());
        return out;
    }
    static synchronized JSONObject accept(Context c,String node,JSONObject request)throws Exception{
        String token=request.getString("token"),raw=read(c);
        if(raw.isEmpty())return new JSONObject().put("token",token).put("ok",false).put("retry",true).put("error","Telefonu ilk kez aç; mevcut kayıtlar taşınacak.");
        String client=request.optString("client","legacy");long seq=request.optLong("seq",0);String receiptKey="receipt_"+node+"_"+client,old=prefs(c).getString(receiptKey,"");
        if(!old.isEmpty()){JSONObject cached=new JSONObject(old);if(token.equals(cached.optString("token")))return cached;if(seq>0&&seq<=cached.optLong("seq"))return null;}
        JSONObject current=new JSONObject(raw);
        JSONObject merged=MergeEngine.merge(current,request.getJSONObject("state"),request.optJSONObject("base"),System.currentTimeMillis());
        unlinkFocus(current,merged);
        merged.put("_lastSyncAt",System.currentTimeMillis());merged.remove("_wearReceipt");
        JSONArray conflicts=merged.optJSONArray("conflicts");
        JSONObject receipt=new JSONObject().put("token",token).put("seq",seq).put("ok",true).put("state",MergeEngine.projection(merged)).put("conflictCount",conflicts==null?0:conflicts.length()).put("at",merged.optLong("_lastSyncAt"));
        // The canonical state and exact acknowledgement are one durable transaction.
        if(!prefs(c).edit().putString("state",merged.toString()).putString(receiptKey,receipt.toString()).commit())throw new IllegalStateException("Telefon kaydı saklanamadı");
        return receipt;
    }
}
