package com.personal.weartracker.watch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** The editor and the save path use the same half-open time intervals. */
final class EntryTimes {
    record Interval(long start, long end, String category, boolean active) {}
    record Gap(long start, long end) {}

    // Exact hits always win. Expand short blocks into nearby gaps only within this day.
    static String calendarHit(JSONArray logs, long activeStart, long activeEnd,
                              long from, long to, long at, long tolerance) {
        String closest = null;
        long distance = Long.MAX_VALUE;
        for (int i = 0; i <= logs.length(); i++) {
            boolean running = i == logs.length();
            JSONObject log = logs.optJSONObject(i);
            if (!running && log == null) continue;
            long start = Math.max(from, running ? activeStart : log.optLong("start"));
            long end = Math.min(to, running ? activeEnd : log.optLong("end"));
            if (end <= start) continue;
            String id = running ? "@active" : log.optString("id");
            if (start <= at && at < end) return id;
            long gap = Math.max(start - at, at - end);
            if ((running || end - start < 2 * tolerance) && gap <= tolerance && gap < distance) {
                distance = gap;
                closest = id;
            }
        }
        return closest;
    }

    static List<Interval> occupied(JSONArray logs, String excludedId,
                                   String activeCategory, long activeStart, long activeEnd) {
        List<Interval> result = new ArrayList<>();
        for (int i = 0; i < logs.length(); i++) {
            JSONObject log = logs.optJSONObject(i);
            if (log == null || log.optString("id").equals(excludedId)) continue;
            long start = log.optLong("start"), end = log.optLong("end");
            if (end > start) result.add(new Interval(start, end, log.optString("cat"), false));
        }
        if (activeCategory != null && activeEnd > activeStart && !"@active".equals(excludedId)) {
            result.add(new Interval(activeStart, activeEnd, activeCategory, true));
        }
        result.sort(Comparator.comparingLong(Interval::start));
        return result;
    }

    static Interval conflict(List<Interval> occupied, long start, long end, boolean open) {
        for (Interval record : occupied) {
            if (start < end && start < record.end && record.start < end
                    || open && record.start <= end && end < record.end) return record;
        }
        return null;
    }

    // Use the intended end, since the draft start can itself be inside a record.
    static Long previousEnd(List<Interval> occupied, long end, boolean open) {
        Long previous = null;
        for (Interval record : occupied) {
            if (record.active || record.end > end) continue;
            if (previous == null || record.end > previous) previous = record.end;
        }
        return !open && previous != null && previous == end ? null : previous;
    }

    // Return the most recent available portion within the selected bounds.
    static Gap latestGap(List<Interval> occupied, long from, long to, long duration) {
        if (from >= to || duration <= 0) return null;
        long cursor = from;
        Gap result = null;
        for (Interval record : occupied) {
            if (record.end <= cursor) continue;
            if (record.start >= to) break;
            if (record.start > cursor) {
                long end = Math.min(record.start, to);
                result = new Gap(Math.max(cursor, end - duration), end);
            }
            cursor = Math.max(cursor, record.end);
            if (cursor >= to) return result;
        }
        if (cursor < to) result = new Gap(Math.max(cursor, to - duration), to);
        return result;
    }
}
