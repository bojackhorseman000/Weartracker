package com.personal.weartracker.watch;
import com.google.android.gms.wearable.*;
import com.google.android.gms.tasks.Tasks;
import java.util.concurrent.TimeUnit;

public final class WatchSyncService extends WearableListenerService {
    @Override public void onDataChanged(DataEventBuffer events){
        try{String own=Tasks.await(Wearable.getNodeClient(this).getLocalNode(),10,TimeUnit.SECONDS).getId();
            for(DataEvent event:events)if(event.getType()==DataEvent.TYPE_CHANGED)WatchSync.handle(getApplicationContext(),event.getDataItem(),own);
        }catch(Exception e){android.util.Log.w("WearTracker","Background receive",e);}
    }
}