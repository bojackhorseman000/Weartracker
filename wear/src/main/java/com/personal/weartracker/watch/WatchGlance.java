package com.personal.weartracker.watch;
import android.content.*;
import android.app.PendingIntent;
import org.json.*;
import androidx.wear.tiles.TileService;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester;
final class WatchGlance {
    static String category(Context c){JSONObject s=WatchAlerts.state(c);int active=s.optInt("active",-1);JSONArray cats=s.optJSONArray("cats");if(active<0||cats==null)return "";JSONObject cat=cats.optJSONObject(active);return cat==null?"":cat.optString("name");}
    static PendingIntent open(Context c){return PendingIntent.getActivity(c,55,new Intent(c,WatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void refresh(Context c){try{TileService.getUpdater(c).requestUpdate(QuickTile.class);}catch(Exception ignored){}try{ComplicationDataSourceUpdateRequester.create(c,new ComponentName(c,ActivityComplication.class)).requestUpdateAll();}catch(Exception ignored){}}
}