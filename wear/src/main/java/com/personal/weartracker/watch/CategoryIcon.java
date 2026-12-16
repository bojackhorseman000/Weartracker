package com.personal.weartracker.watch;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Native circular launcher glyphs, category IDs remain stable after sync. */
final class CategoryIcon extends View {
    final String id;final int tint;final boolean active,favorite;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private LinearGradient background;
    CategoryIcon(Context c,String id,int tint,boolean active,boolean favorite){super(c);this.id=id;this.tint=tint;this.active=active;this.favorite=favorite;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void line(Canvas c,float... pts){path.rewind();path.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);c.drawPath(path,p);}
    void circle(Canvas c,float x,float y,float r){c.drawCircle(x,y,r,p);}
    void rect(Canvas c,float x,float y,float r,float b,float rad){c.drawRoundRect(x,y,r,b,rad,rad,p);}
    @Override protected void onSizeChanged(int w,int h,int oldWidth,int oldHeight){
        float size=Math.min(w,h),cx=w/2f,cy=h/2f;
        if(size<=0)return;
        float[] hsv=new float[3];Color.colorToHSV(tint,hsv);hsv[1]=hsv[1]<.035f?.08f:Math.min(.82f,Math.max(.48f,hsv[1]*2+.2f));hsv[2]=Math.min(.77f,Math.max(.44f,hsv[2]*.86f));
        int base=Color.HSVToColor(hsv);hsv[2]=Math.min(1f,hsv[2]*1.23f);int top=Color.HSVToColor(hsv);
        background=new LinearGradient(cx,cy-size/2,cx,cy+size/2,top,base,Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas c){
        float size=Math.min(getWidth(),getHeight());if(size<=0)return;float cx=getWidth()/2f,cy=getHeight()/2f;
        p.setStyle(Paint.Style.FILL);p.setShader(background);c.drawCircle(cx,cy,size*.45f,p);p.setShader(null);
        if(active){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(size*.045f);p.setColor(tint);c.drawCircle(cx,cy,size*.48f,p);}
        c.save();c.translate(cx-size*.28f,cy-size*.28f);c.scale(size*.56f/24,size*.56f/24);
        p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        switch(id){
            case "c0":{Path moon=path;moon.rewind();moon.moveTo(17,3);moon.cubicTo(7,1,2,10,6,17);moon.cubicTo(10,24,20,20,21,13);moon.cubicTo(12,17,8,9,17,3);c.drawPath(moon,p);break;}
            case "c1":circle(c,12,5,3);line(c,5,21,5,16,8,12,16,12,19,16,19,21);break;
            case "c2":line(c,4,3,4,10,8,10,8,3);line(c,6,3,6,21);line(c,17,3,14,10,17,13,17,21);break;
            case "c3":line(c,3,11,12,3,21,11);line(c,6,10,6,21,18,21,18,10);rect(c,10,15,14,21,0);break;
            case "c4":rect(c,4,8,20,21,2);c.drawArc(8,3,16,13,180,180,false,p);break;
            case "c5":rect(c,3,9,21,17,3);line(c,6,9,8,4,16,4,18,9);circle(c,7,18,2);circle(c,17,18,2);break;
            case "c6":line(c,3,5,9,4,12,7,15,4,21,5,21,19,15,18,12,20,9,18,3,19,3,5);line(c,12,7,12,20);break;
            case "c7":line(c,9,18,9,16,5,12,5,8,8,4,16,4,19,8,19,12,15,16,15,18,9,18);line(c,10,21,14,21);break;
            case "c8":line(c,9,6,3,12,9,18);line(c,15,6,21,12,15,18);line(c,14,4,10,20);break;
            case "c9":line(c,5,8,5,16);line(c,2,10,2,14);line(c,5,12,19,12);line(c,19,8,19,16);line(c,22,10,22,14);break;
            case "c10":circle(c,8,6,3);circle(c,17,7,2.6f);c.drawArc(1,12,15,24,190,160,false,p);c.drawArc(13,12,23,23,205,135,false,p);break;
            case "c11":{Path play=path;play.rewind();play.moveTo(8,4);play.lineTo(20,12);play.lineTo(8,20);play.close();c.drawPath(play,p);break;}
            case "c12":rect(c,4,6,16,17,2);c.drawArc(13,7,22,15,-90,180,false,p);line(c,2,21,19,21);break;
            case "c13":circle(c,12,12,8);line(c,8,12,9,12);line(c,12,12,13,12);line(c,16,12,17,12);break;
            case "c14":line(c,5,3,19,3);line(c,5,21,19,21);line(c,7,3,7,8,17,16,17,21);line(c,17,3,17,8,7,16,7,21);break;
            default:circle(c,12,12,7);line(c,12,8,12,16);line(c,8,12,16,12);
        }
        c.restore();if(favorite){p.setStyle(Paint.Style.FILL);p.setColor(0xffffe6a0);c.drawCircle(cx+size*.33f,cy-size*.33f,size*.06f,p);}
    }
}