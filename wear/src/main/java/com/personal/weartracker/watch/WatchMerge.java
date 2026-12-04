package com.personal.weartracker.watch;
import org.json.*;
import java.util.*;

/** Rebase watch changes made while a sync acknowledgement was in flight. */
final class WatchMerge {
    static int previousCategory(JSONArray logs,String[] ids,int active,long started){
        int best=-1;long last=Long.MIN_VALUE;
        for(int k=0;k<logs.length();k++){JSONObject v=logs.optJSONObject(k);if(v==null)continue;long end=v.optLong("end");if(end>started||end<=last)continue;
            for(int c=0;c<ids.length;c++)if(c!=active&&ids[c].equals(v.optString("cat"))){best=c;last=end;break;}}
        return best;
    }
    static Map<String,JSONObject> map(JSONObject s)throws JSONException{
        Map<String,JSONObject> m=new LinkedHashMap<>();JSONArray a=s.getJSONArray("logs");
        for(int i=0;i<a.length();i++){JSONObject l=a.getJSONObject(i);m.put(l.getString("id"),l);}return m;
    }
    static boolean eq(JSONObject a,JSONObject b){
        if(a==null||b==null)return a==b;
        return a.optString("id").equals(b.optString("id"))&&a.optString("cat").equals(b.optString("cat"))&&a.optLong("start")==b.optLong("start")&&a.optLong("end")==b.optLong("end")&&a.optString("note","").equals(b.optString("note",""));
    }
    static JSONObject pick(JSONObject base,JSONObject local,JSONObject remote)throws JSONException{
        if(eq(local,remote))return local;
        if(eq(local,base))return remote;
        if(eq(remote,base))return local;
        throw new JSONException("İki cihazda aynı kayıt değişti. Kayıtlar korunuyor.");
    }
    static JSONObject rebase(JSONObject sent,JSONObject local,JSONObject acknowledged,long now)throws JSONException{
        Map<String,JSONObject> b=map(sent),l=map(local),r=map(acknowledged);
        Set<String> ids=new LinkedHashSet<>();ids.addAll(b.keySet());ids.addAll(l.keySet());ids.addAll(r.keySet());
        ArrayList<JSONObject> all=new ArrayList<>();
        for(String id:ids){JSONObject v=pick(b.get(id),l.get(id),r.get(id));if(v!=null)all.add(v);}
        all.sort(Comparator.comparingLong(v->v.optLong("start")));long last=Long.MIN_VALUE;
        JSONArray cats=acknowledged.getJSONArray("cats");Set<String> known=new HashSet<>();for(int i=0;i<cats.length();i++)known.add(cats.getJSONObject(i).getString("id"));
        for(JSONObject v:all){long s=v.getLong("start"),e=v.getLong("end");if(s<last||e<=s||!known.contains(v.getString("cat")))throw new JSONException("Eşitlemede çakışan kayıt. Kayıtlar korunuyor.");last=e;}
        JSONObject active=pick(sent.optJSONObject("active"),local.optJSONObject("active"),acknowledged.optJSONObject("active"));
        if(active!=null){if(!known.contains(active.getString("cat")))throw new JSONException("Aktif kategori bulunamadı.");for(JSONObject v:all)if(v.optLong("start")<now&&v.optLong("end")>active.optLong("start"))throw new JSONException("Aktif kayıt çakışıyor. Kayıtlar korunuyor.");}
        return new JSONObject().put("version",1).put("cats",cats).put("logs",new JSONArray(all)).put("active",active==null?JSONObject.NULL:active);
    }
}