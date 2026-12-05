package com.personal.weartracker.sync;

import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Deterministic three-way merge. Never silently discard a conflicting original. */
public final class MergeEngine {
    private MergeEngine(){}
    public static JSONObject copy(JSONObject o)throws JSONException{return new JSONObject(o.toString());}
    public static boolean same(JSONObject a,JSONObject b){
        if(a==null||b==null)return a==b;
        return a.optString("id").equals(b.optString("id"))&&a.optString("cat").equals(b.optString("cat"))&&a.optLong("start")==b.optLong("start")&&a.optLong("end")==b.optLong("end")&&a.optString("note").equals(b.optString("note"));
    }
    static String key(String text){return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)).toString();}
    static String signature(JSONObject a){return a==null?"null":a.optString("id")+"|"+a.optString("cat")+"|"+a.optLong("start")+"|"+a.optLong("end")+"|"+a.optString("note");}
    static Map<String,JSONObject> byId(JSONArray a)throws JSONException{
        Map<String,JSONObject> out=new LinkedHashMap<>();if(a!=null)for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);String id=v.getString("id");if(id.isEmpty()||out.containsKey(id))throw new JSONException("Geçersiz kayıt kimliği");out.put(id,v);}return out;
    }
    static final class Archive {
        final Map<String,JSONObject> entries=new LinkedHashMap<>();
        void addAll(JSONArray a)throws JSONException{if(a!=null)for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);entries.put(v.getString("id"),v);}}
        void add(String reason,JSONObject record,JSONObject other)throws JSONException{
            if(record==null)return;String id=key(reason+"|"+signature(record)+"|"+signature(other));
            entries.putIfAbsent(id,new JSONObject().put("id",id).put("reason",reason).put("record",copy(record)).put("other",other==null?JSONObject.NULL:copy(other)));
        }
        JSONArray array(){return new JSONArray(entries.values());}
    }
    static final class Candidate {
        final JSONObject v;final int priority;
        Candidate(JSONObject v,int p){this.v=v;this.priority=p;}
    }
    static JSONObject pick(JSONObject l,JSONObject r,JSONObject b,Archive ar)throws JSONException{
        if(same(l,r))return l;
        if(same(l,b))return r;
        if(same(r,b))return l;
        ar.add("Aynı kayıt iki cihazda değişti",r,l);
        if(r==null)ar.add("Diğer cihaz kaydı silmişti",l,null);
        return l;
    }
    public static JSONObject projection(JSONObject s)throws JSONException{
        return new JSONObject().put("version",1).put("cats",s.getJSONArray("cats")).put("logs",s.getJSONArray("logs")).put("active",s.optJSONObject("active")==null?JSONObject.NULL:s.getJSONObject("active"));
    }
    public static boolean equalTracking(JSONObject a,JSONObject b)throws JSONException{
        if(a==null||b==null)return a==b;
        if(!same(a.optJSONObject("active"),b.optJSONObject("active")))return false;
        if(!a.getJSONArray("cats").toString().equals(b.getJSONArray("cats").toString()))return false;
        Map<String,JSONObject> l=byId(a.getJSONArray("logs")),r=byId(b.getJSONArray("logs"));if(!l.keySet().equals(r.keySet()))return false;
        for(String id:l.keySet())if(!same(l.get(id),r.get(id)))return false;return true;
    }
    static JSONObject interval(JSONObject a,long start,long end,String id)throws JSONException{
        return new JSONObject().put("id",id).put("cat",a.getString("cat")).put("start",start).put("end",end).put("note",a.optString("note"));
    }
    static boolean identicalInterval(JSONObject a,JSONObject b){return a.optString("cat").equals(b.optString("cat"))&&a.optLong("start")==b.optLong("start")&&a.optLong("end")==b.optLong("end")&&a.optString("note").equals(b.optString("note"));}
    public static JSONObject merge(JSONObject local,JSONObject remote,JSONObject base,long now)throws JSONException{
        if(local.optInt("version")!=1||remote.optInt("version")!=1)throw new JSONException("Veri sürümü desteklenmiyor");
        Archive ar=new Archive();ar.addAll(local.optJSONArray("conflicts"));ar.addAll(remote.optJSONArray("conflicts"));
        Map<String,JSONObject> cats=byId(local.getJSONArray("cats"));for(Map.Entry<String,JSONObject> e:byId(remote.getJSONArray("cats")).entrySet())cats.putIfAbsent(e.getKey(),e.getValue());
        for(JSONObject c:cats.values())if(c.optString("name").trim().isEmpty()||!c.optString("color").matches("#[0-9a-fA-F]{6}"))throw new JSONException("Geçersiz kategori");
        if(cats.isEmpty())throw new JSONException("Kategori bulunamadı");
        Map<String,JSONObject> l=byId(local.getJSONArray("logs")),r=byId(remote.getJSONArray("logs")),b=byId(base==null?null:base.optJSONArray("logs"));
        Set<String> ids=new LinkedHashSet<>();ids.addAll(l.keySet());ids.addAll(r.keySet());ids.addAll(b.keySet());
        List<Candidate> candidates=new ArrayList<>();
        for(String id:ids){
            JSONObject lv=l.get(id),rv=r.get(id),bv=b.get(id),v=pick(lv,rv,bv,ar);
            if(v!=null)candidates.add(new Candidate(v,!same(v,bv)?(same(v,lv)?3:2):1));
        }
        JSONObject la=local.optJSONObject("active"),ra=remote.optJSONObject("active"),ba=base==null?null:base.optJSONObject("active"),active;
        if(la!=null&&ra!=null&&!same(la,ra)&&!same(la,ba)&&!same(ra,ba)&&la.optLong("start")!=ra.optLong("start")){
            JSONObject first=la.optLong("start")<ra.optLong("start")?la:ra,second=first==la?ra:la;
            if(first.optString("cat").equals(second.optString("cat"))&&first.optString("note").equals(second.optString("note"))){active=first;ar.add("Aktif başlangıç saati iki cihazda farklı",second,first);}
            else{long start=first.getLong("start"),end=second.getLong("start");candidates.add(new Candidate(interval(first,start,end,"transition-"+key(signature(first)+"|"+end)),2));active=second;}
        }else active=pick(la,ra,ba,ar);
        candidates.sort(Comparator.comparingInt((Candidate x)->-x.priority).thenComparingLong(x->x.v.optLong("start")).thenComparing(x->x.v.optString("id")));
        List<JSONObject> accepted=new ArrayList<>();Set<String> used=new HashSet<>();
        for(Candidate candidate:candidates){
            JSONObject v=candidate.v;long s=v.getLong("start"),e=v.getLong("end");if(e<=s||!cats.containsKey(v.getString("cat")))throw new JSONException("Geçersiz süre veya kategori");
            if(accepted.stream().anyMatch(x->identicalInterval(x,v)))continue;
            List<long[]> pieces=new ArrayList<>();pieces.add(new long[]{s,e});
            for(JSONObject winner:accepted){
                long ws=winner.getLong("start"),we=winner.getLong("end");if(ws>=e||we<=s)continue;
                ar.add("Zaman çakışması; özgün kayıt korundu",v,winner);
                List<long[]> rest=new ArrayList<>();for(long[] p:pieces){if(we<=p[0]||ws>=p[1])rest.add(p);else{if(p[0]<ws)rest.add(new long[]{p[0],ws});if(we<p[1])rest.add(new long[]{we,p[1]});}}pieces=rest;
                if(pieces.isEmpty())break;
            }
            for(long[] p:pieces){String id=p[0]==s&&p[1]==e?v.getString("id"):"slice-"+key(v.getString("id")+"|"+p[0]+"|"+p[1]);if(!used.add(id))throw new JSONException("Kayıt kimliği çakışması");accepted.add(interval(v,p[0],p[1],id));}
        }
        accepted.sort(Comparator.comparingLong(x->x.optLong("start")));
        if(active!=null){
            long start=active.getLong("start");if(start<=0||start>now+1000||!cats.containsKey(active.getString("cat")))throw new JSONException("Geçersiz aktif kayıt");
            for(JSONObject v:accepted){
                if(v.optLong("end")<=start||v.optLong("start")>now)continue;
                long end=Math.max(start,v.optLong("start"));
                ar.add("Aktif kayıt geçmiş kayıtla çakıştı",active,v);
                if(end>start){String id="active-part-"+key(signature(active)+"|"+end);if(used.add(id))accepted.add(interval(active,start,end,id));}
                active=null;break;
            }
            accepted.sort(Comparator.comparingLong(x->x.optLong("start")));
        }
        JSONObject out=copy(local);out.put("cats",new JSONArray(cats.values())).put("logs",new JSONArray(accepted)).put("active",active==null?JSONObject.NULL:active).put("conflicts",ar.array());
        return out;
    }
}