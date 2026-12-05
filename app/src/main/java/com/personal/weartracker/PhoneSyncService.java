package com.personal.weartracker;
import android.content.Context;
import android.util.Log;
import com.google.android.gms.wearable.*;
import com.personal.weartracker.sync.*;
import org.json.JSONObject;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class PhoneSyncService extends WearableListenerService {
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static synchronized void process(Context context,DataItem item){
        String path=item.getUri().getPath(),node=item.getUri().getHost();if(!SyncWire.V2_REQUEST.equals(path)||node==null)return;
        JSONObject req=null;try{
            req=SyncData.read(context,item);
            JSONObject response=PhoneStore.accept(context,node,req);
            if(response!=null)SyncData.put(context,SyncWire.V2_ACK+node,response);
        }catch(Exception ex){
            Log.w("WearTracker","Background sync",ex);
            if(req!=null)try{SyncData.put(context,SyncWire.V2_ACK+node,new JSONObject().put("token",req.optString("token")).put("ok",false).put("retry",true).put("error","Eşitleme bekliyor: "+ex.getMessage()));}catch(Exception ignored){}
        }
    }
    @Override public void onDataChanged(DataEventBuffer events){
        for(DataEvent event:events)if(event.getType()==DataEvent.TYPE_CHANGED){DataItem item=event.getDataItem().freeze();if(SyncWire.V2_REQUEST.equals(item.getUri().getPath()))process(getApplicationContext(),item);}
    }
    static void catchUp(Context context){
        Wearable.getDataClient(context).getDataItems().addOnSuccessListener(items->{try{for(DataItem item:items){DataItem copy=item.freeze();if(SyncWire.V2_REQUEST.equals(copy.getUri().getPath()))worker.execute(()->process(context,copy));}}finally{items.release();}});
    }
}