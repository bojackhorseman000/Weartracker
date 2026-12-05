package com.personal.weartracker.sync;
import android.content.Context;
import android.net.Uri;
import com.google.android.gms.wearable.*;
import com.google.android.gms.tasks.*;
import org.json.JSONObject;
import java.io.*;
import java.util.concurrent.TimeUnit;

/** Persistent Data Layer mailbox. Assets allow larger archives than MessageClient. */
public final class SyncData {
    public static Task<DataItem> put(Context c,String path,JSONObject payload)throws Exception{
        PutDataMapRequest req=PutDataMapRequest.create(path);
        if(payload!=null)req.getDataMap().putAsset("payload",Asset.createFromBytes(SyncWire.encode(payload)));
        req.getDataMap().putString("nonce",java.util.UUID.randomUUID().toString());
        return Wearable.getDataClient(c).putDataItem(req.asPutDataRequest().setUrgent());
    }
    public static JSONObject read(Context c,DataItem item)throws Exception{
        Asset asset=DataMapItem.fromDataItem(item).getDataMap().getAsset("payload");if(asset==null)throw new IOException("Eşitleme verisi eksik");
        DataClient.GetFdForAssetResponse fd=Tasks.await(Wearable.getDataClient(c).getFdForAsset(asset),25,TimeUnit.SECONDS);
        try(InputStream in=fd.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>8_000_000)throw new IOException("Arşiv çok büyük");out.write(buf,0,n);}return SyncWire.decode(out.toByteArray());
        }
    }
    private SyncData(){}
}