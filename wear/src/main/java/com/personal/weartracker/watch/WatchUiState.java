package com.personal.weartracker.watch;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.json.JSONArray;

/** Small UI-state rules kept independent of Android views for regression testing. */
final class WatchUiState {
    private WatchUiState() {}

    static List<Integer> categoryOrder(String[] ids, Iterable<String> favorites) {
        LinkedHashSet<Integer> order = new LinkedHashSet<>();
        for (String favorite : favorites) {
            for (int i = 0; i < ids.length; i++) {
                if (ids[i].equals(favorite)) {
                    order.add(i);
                    break;
                }
            }
        }
        for (int i = 0; i < ids.length; i++) order.add(i);
        return new ArrayList<>(order);
    }

    static boolean undoStillValid(long elapsedNow, long validUntil, String expected, String current) {
        return elapsedNow < validUntil && !expected.isEmpty() && expected.equals(current);
    }

    static boolean canResume(JSONArray priorLogs, long start, long now) {
        return start <= now && EntryTimes.conflict(
                EntryTimes.occupied(priorLogs, null, null, 0, 0), start, now, true) == null;
    }
}
