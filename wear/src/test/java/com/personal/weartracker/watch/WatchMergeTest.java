package com.personal.weartracker.watch;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class WatchMergeTest {
    JSONObject log(String id,String cat,long s,long e)throws Exception{return new JSONObject().put("id",id).put("cat",cat).put("start",s).put("end",e).put("note","");}
    JSONObject active(String cat,long s)throws Exception{return new JSONObject().put("cat",cat).put("start",s).put("note","");}
    JSONObject state(JSONArray logs,JSONObject active)throws Exception{return new JSONObject().put("version",1).put("cats",new JSONArray().put(new JSONObject().put("id","a")).put(new JSONObject().put("id","b"))).put("logs",logs).put("active",active==null?JSONObject.NULL:active);}
    @Test public void choosesPreviousDistinctCategoryByTime()throws Exception{
        JSONArray logs=new JSONArray().put(log("future","b",50,60)).put(log("prev","b",10,20)).put(log("same","a",20,30)).put(log("old","b",1,5));
        assertEquals(1,WatchMerge.previousCategory(logs,new String[]{"a","b"},0,30));
        assertEquals(-1,WatchMerge.previousCategory(new JSONArray(),new String[]{"a","b"},0,30));
    }
    @Test public void preservesWatchSwitchDuringAcknowledgment()throws Exception{
        JSONObject base=state(new JSONArray(),active("a",100));
        JSONObject local=state(new JSONArray().put(log("local","a",100,200)),active("b",200));
        JSONObject ack=state(new JSONArray().put(log("phone","b",1,50)),active("a",100));
        JSONObject merged=WatchMerge.rebase(base,local,ack,300);
        assertEquals(2,merged.getJSONArray("logs").length());
        assertEquals("b",merged.getJSONObject("active").getString("cat"));
        assertEquals("phone",merged.getJSONArray("logs").getJSONObject(0).getString("id"));
    }
    @Test public void preservesDeletion()throws Exception{
        JSONObject base=state(new JSONArray().put(log("old","a",1,20)),null);
        JSONObject local=state(new JSONArray(),null);
        JSONObject ack=state(new JSONArray().put(log("old","a",1,20)).put(log("new","b",30,40)),null);
        JSONObject merged=WatchMerge.rebase(base,local,ack,100);
        assertEquals(1,merged.getJSONArray("logs").length());
        assertEquals("new",merged.getJSONArray("logs").getJSONObject(0).getString("id"));
    }
    @Test(expected=JSONException.class) public void refusesOverlap()throws Exception{
        JSONObject base=state(new JSONArray(),null);
        JSONObject local=state(new JSONArray().put(log("watch","a",10,50)),null);
        JSONObject ack=state(new JSONArray().put(log("phone","b",30,60)),null);
        WatchMerge.rebase(base,local,ack,100);
    }
    @Test(expected=JSONException.class) public void refusesDifferentEdits()throws Exception{
        JSONObject base=state(new JSONArray().put(log("x","a",10,20)),null);
        JSONObject local=state(new JSONArray().put(log("x","a",10,25)),null);
        JSONObject ack=state(new JSONArray().put(log("x","b",10,20)),null);
        WatchMerge.rebase(base,local,ack,100);
    }
}