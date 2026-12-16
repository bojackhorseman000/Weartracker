package com.personal.weartracker.watch;
import com.personal.weartracker.sync.MergeEngine;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MergeEngineTest {
    static final long NOW=1000000;
    JSONObject cat(String id)throws Exception{return new JSONObject().put("id",id).put("name",id).put("color","#abcdef");}
    JSONObject log(String id,String cat,long s,long e)throws Exception{return new JSONObject().put("id",id).put("cat",cat).put("start",s).put("end",e).put("note","");}
    JSONObject active(String cat,long s)throws Exception{return new JSONObject().put("cat",cat).put("start",s).put("note","");}
    JSONObject state(JSONArray logs,JSONObject active)throws Exception{return new JSONObject().put("version",1).put("cats",new JSONArray().put(cat("a")).put(cat("b"))).put("logs",logs).put("active",active==null?JSONObject.NULL:active);}
    @Test public void overlappingLogsKeepOriginalAndNonOverlappingTails()throws Exception{
        JSONObject p=state(new JSONArray().put(log("phone","a",200,300)),null),w=state(new JSONArray().put(log("watch","b",100,400)),null);
        JSONObject m=MergeEngine.merge(p,w,null,NOW);JSONArray l=m.getJSONArray("logs");
        assertEquals(3,l.length());assertEquals(200,l.getJSONObject(0).getLong("end"));assertEquals("phone",l.getJSONObject(1).getString("id"));assertEquals(300,l.getJSONObject(2).getLong("start"));
        assertEquals(1,m.getJSONArray("conflicts").length());assertEquals("watch",m.getJSONArray("conflicts").getJSONObject(0).getJSONObject("record").getString("id"));
        assertTrue(MergeEngine.equalTracking(m,MergeEngine.merge(m,m,m,NOW)));
    }
    @Test public void deletionAndSameIdConflictAreArchived()throws Exception{
        JSONObject base=state(new JSONArray().put(log("x","a",100,200)),null),p=state(new JSONArray(),null),w=state(new JSONArray().put(log("x","b",100,210)),null);
        JSONObject m=MergeEngine.merge(p,w,base,NOW);assertEquals(0,m.getJSONArray("logs").length());assertEquals(1,m.getJSONArray("conflicts").length());
    }
    @Test public void exactDuplicatesDoNotDoubleCount()throws Exception{
        JSONObject p=state(new JSONArray().put(log("p","a",100,200)),null),w=state(new JSONArray().put(log("w","a",100,200)),null);
        assertEquals(1,MergeEngine.merge(p,w,null,NOW).getJSONArray("logs").length());
    }
    @Test public void twoActiveRecordsBecomeTransition()throws Exception{
        JSONObject p=state(new JSONArray(),active("a",100)),w=state(new JSONArray(),active("b",200));
        JSONObject m=MergeEngine.merge(p,w,null,NOW);
        assertEquals("b",m.getJSONObject("active").getString("cat"));assertEquals(200,m.getJSONArray("logs").getJSONObject(0).getLong("end"));
    }
    @Test public void activeOverlappingHistoryDoesNotBlockOtherRecords()throws Exception{
        JSONObject p=state(new JSONArray().put(log("p","a",200,300)),null),w=state(new JSONArray().put(log("w","b",500,600)),active("b",100));
        JSONObject m=MergeEngine.merge(p,w,null,NOW);assertTrue(m.isNull("active"));assertEquals(3,m.getJSONArray("logs").length());assertEquals(1,m.getJSONArray("conflicts").length());
    }
    @Test public void localSwitchDuringAckIsRetained()throws Exception{
        JSONObject base=state(new JSONArray(),active("a",100)),local=state(new JSONArray().put(log("w","a",100,200)),active("b",200)),ack=state(new JSONArray().put(log("p","b",10,50)),active("a",100));
        JSONObject m=MergeEngine.merge(local,ack,base,NOW);assertEquals("b",m.getJSONObject("active").getString("cat"));assertEquals(2,m.getJSONArray("logs").length());
    }
    @Test public void discardOnEitherDeviceDoesNotCreateAnInterval()throws Exception{
        JSONObject base=state(new JSONArray(),active("a",100));
        JSONObject deleted=state(new JSONArray(),null);
        JSONObject unchanged=state(new JSONArray().put(log("prior","b",10,50)),active("a",100));
        for(JSONObject result:new JSONObject[]{
                MergeEngine.merge(deleted,unchanged,base,NOW),
                MergeEngine.merge(unchanged,deleted,base,NOW)}){
            assertTrue(result.isNull("active"));
            assertEquals(1,result.getJSONArray("logs").length());
            assertEquals("prior",result.getJSONArray("logs").getJSONObject(0).getString("id"));
            assertEquals(0,result.getJSONArray("conflicts").length());
        }
    }
    @Test public void archivePersistsWithoutChangingTimeline()throws Exception{
        JSONObject p=state(new JSONArray().put(log("p","a",100,300)),null),w=state(new JSONArray().put(log("w","b",150,200)),null);
        JSONObject m=MergeEngine.merge(p,w,null,NOW),next=MergeEngine.merge(m,MergeEngine.projection(m),MergeEngine.projection(m),NOW);
        assertEquals(1,next.getJSONArray("conflicts").length());assertTrue(MergeEngine.equalTracking(m,next));
    }
}
