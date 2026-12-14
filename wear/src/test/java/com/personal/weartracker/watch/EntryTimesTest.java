package com.personal.weartracker.watch;

import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class EntryTimesTest {
    private JSONObject log(String id,long start,long end) throws Exception {
        return new JSONObject().put("id",id).put("cat","a").put("start",start).put("end",end);
    }

    @Test public void lastUsesEndAndKeepsMillisecondBoundary() throws Exception {
        JSONArray logs=new JSONArray().put(log("old",100,300)).put(log("recent",500,960));
        List<EntryTimes.Interval> occupied=EntryTimes.occupied(logs,null,null,0,0);
        assertEquals(Long.valueOf(960),EntryTimes.previousEnd(occupied,1000,false));
        assertNull(EntryTimes.conflict(occupied,960,1000,false));
        assertNotNull(EntryTimes.conflict(occupied,959,1000,false));
        assertNull(EntryTimes.previousEnd(occupied,960,false));
    }

    @Test public void editedRecordExcludedAndFutureRecordsNotUsedForOpenStart() throws Exception {
        JSONArray logs=new JSONArray().put(log("old",100,300)).put(log("edited",300,700))
                .put(log("future",1200,1400));
        List<EntryTimes.Interval> occupied=EntryTimes.occupied(logs,"edited",null,0,0);
        assertEquals(Long.valueOf(300),EntryTimes.previousEnd(occupied,1000,true));
        assertNull(EntryTimes.conflict(occupied,300,1000,true));
    }

    @Test public void newEntryFitsBeforeActiveAndWithinDay() throws Exception {
        JSONArray logs=new JSONArray().put(log("old",100,350)).put(log("middle",450,500));
        List<EntryTimes.Interval> occupied=EntryTimes.occupied(logs,null,"b",550,1000);
        assertEquals(new EntryTimes.Gap(500,550),EntryTimes.latestGap(occupied,100,1000,300));
        assertNull(EntryTimes.latestGap(occupied,550,1000,300));
        assertNotNull(EntryTimes.conflict(occupied,549,600,false));
        assertNull(EntryTimes.conflict(occupied,500,550,false));
        assertNull(EntryTimes.conflict(occupied,1000,1200,false));
    }

    @Test public void openDraftRejectsAPlannedRecordAtNowButAllowsExactPreviousEnd() throws Exception {
        JSONArray logs=new JSONArray().put(log("old",100,700)).put(log("plan",1000,1200));
        List<EntryTimes.Interval> occupied=EntryTimes.occupied(logs,"@active","b",700,1000);
        assertNull(EntryTimes.conflict(occupied,700,999,true));
        assertNotNull(EntryTimes.conflict(occupied,700,1000,true));
        assertNull(EntryTimes.conflict(occupied,700,1000,false));
    }

    @Test public void overlappingOccupiedRangesCannotProduceFalseGap() throws Exception {
        JSONArray logs=new JSONArray().put(log("outer",100,1000)).put(log("inner",200,400));
        List<EntryTimes.Interval> occupied=EntryTimes.occupied(logs,null,null,0,0);
        assertNull(EntryTimes.latestGap(occupied,100,900,200));
    }
}
