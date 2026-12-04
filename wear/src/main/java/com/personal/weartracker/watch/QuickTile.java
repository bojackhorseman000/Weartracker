package com.personal.weartracker.watch;
import androidx.wear.tiles.TileService;
import androidx.wear.tiles.RequestBuilders;
import androidx.wear.tiles.TileBuilders;
import androidx.wear.protolayout.*;
import androidx.concurrent.futures.CallbackToFutureAdapter;
import com.google.common.util.concurrent.ListenableFuture;
public class QuickTile extends TileService {
    private LayoutElementBuilders.Text label(String value,int size,int color){return new LayoutElementBuilders.Text.Builder().setText(value).setMaxLines(2).setFontStyle(new LayoutElementBuilders.FontStyle.Builder().setSize(DimensionBuilders.sp(size)).setColor(ColorBuilders.argb(color)).build()).build();}
    @Override protected ListenableFuture<TileBuilders.Tile> onTileRequest(RequestBuilders.TileRequest request){
        String active=WatchGlance.category(this);
        ActionBuilders.LaunchAction launch=new ActionBuilders.LaunchAction.Builder().setAndroidActivity(new ActionBuilders.AndroidActivity.Builder().setPackageName(getPackageName()).setClassName(WatchActivity.class.getName()).build()).build();
        ModifiersBuilders.Modifiers modifiers=new ModifiersBuilders.Modifiers.Builder().setClickable(new ModifiersBuilders.Clickable.Builder().setId("open").setOnClick(launch).build()).build();
        LayoutElementBuilders.Column content=new LayoutElementBuilders.Column.Builder().addContent(label("WearTracker",12,0xffaaaaaa)).addContent(label(active.isEmpty()?"Aktif kayıt yok":active,20,0xffb9d6cf)).addContent(label(active.isEmpty()?"Aktivite başlat ›":"Aktiviteyi değiştir ›",14,0xffeeeeee)).build();
        LayoutElementBuilders.Box box=new LayoutElementBuilders.Box.Builder().setWidth(DimensionBuilders.expand()).setHeight(DimensionBuilders.expand()).setModifiers(modifiers).addContent(content).build();
        TileBuilders.Tile tile=new TileBuilders.Tile.Builder().setResourcesVersion("1").setFreshnessIntervalMillis(300000).setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(box)).build();
        return CallbackToFutureAdapter.getFuture(c->{c.set(tile);return "WearTracker tile";});
    }
    @Override protected ListenableFuture<ResourceBuilders.Resources> onTileResourcesRequest(RequestBuilders.ResourcesRequest request){return CallbackToFutureAdapter.getFuture(c->{c.set(new ResourceBuilders.Resources.Builder().setVersion("1").build());return "WearTracker resources";});}
}