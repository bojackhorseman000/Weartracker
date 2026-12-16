package com.personal.weartracker.watch;

import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class WatchUiStateTest {
    @Test public void favoritesFirstAndKeepRemainingOrderWithoutDuplicates() {
        assertEquals(List.of(2, 0, 1, 3),
                WatchUiState.categoryOrder(new String[]{"a","b","c","d"},
                        List.of("c","removed","a","c")));
        assertEquals(List.of(0,1), WatchUiState.categoryOrder(
                new String[]{"a","b"}, List.of()));
    }

    @Test public void undoExpiresOrRejectsChangedTrackingState() {
        assertTrue(WatchUiState.undoStillValid(100, 101, "original", "original"));
        assertFalse(WatchUiState.undoStillValid(101, 101, "original", "original"));
        assertFalse(WatchUiState.undoStillValid(100, 101, "original", "remote"));
        assertFalse(WatchUiState.undoStillValid(100, 101, "", ""));
    }

    @Test public void undoMustNotResumeOverAPlanThatHasStarted() throws Exception {
        JSONArray logs = new JSONArray()
                .put(new JSONObject().put("id","previous").put("start",10).put("end",100))
                .put(new JSONObject().put("id","plan").put("start",200).put("end",300));
        assertTrue(WatchUiState.canResume(logs, 100, 199));
        assertFalse(WatchUiState.canResume(logs, 100, 200));
        assertFalse(WatchUiState.canResume(logs, 100, 301));
        assertFalse(WatchUiState.canResume(logs, 100, 99));
    }
}
