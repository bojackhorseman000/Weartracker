package com.personal.weartracker.watch;
import androidx.wear.watchface.complications.data.*;
import androidx.wear.watchface.complications.datasource.*;
public class ActivityComplication extends ComplicationDataSourceService {
    private ComplicationData data(ComplicationType type,String active){
        String title=active.isEmpty()?"Kayıt yok":active;
        PlainComplicationText desc=new PlainComplicationText.Builder(title).build();
        if(type==ComplicationType.SHORT_TEXT){String value=active.isEmpty()?"Boş":active;if(value.length()>7)value=value.substring(0,6)+"…";return new ShortTextComplicationData.Builder(new PlainComplicationText.Builder(value).build(),desc).setTapAction(WatchGlance.open(this)).build();}
        if(type==ComplicationType.LONG_TEXT)return new LongTextComplicationData.Builder(desc,desc).setTapAction(WatchGlance.open(this)).build();
        return null;
    }
    @Override public ComplicationData getPreviewData(ComplicationType type){return data(type,"Ders");}
    @Override public void onComplicationRequest(ComplicationRequest request,ComplicationRequestListener listener){try{listener.onComplicationData(data(request.getComplicationType(),WatchGlance.category(this)));}catch(android.os.RemoteException e){android.util.Log.w("WearTracker","Complication client disconnected",e);}}
}