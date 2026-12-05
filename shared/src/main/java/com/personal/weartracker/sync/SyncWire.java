package com.personal.weartracker.sync;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.json.JSONObject;
public final class SyncWire {
 public static final String REQUEST="/weartracker/sync/v1/request", RESPONSE="/weartracker/sync/v1/response";
 public static final String V2_REQUEST="/weartracker/v2/request", V2_ACK="/weartracker/v2/ack/", V2_SIGNAL="/weartracker/v2/phone";
 private static final int MAX_WIRE=8_000_000, MAX_JSON=20_000_000;
 public static byte[] encode(JSONObject o)throws Exception{
  byte[] raw=o.toString().getBytes(StandardCharsets.UTF_8);
  if(raw.length>MAX_JSON)throw new IOException("Kayıt arşivi çok büyük; JSON yedeğini kullan.");
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  try(GZIPOutputStream zip=new GZIPOutputStream(out)){zip.write(raw);}
  byte[] bytes=out.toByteArray();
  if(bytes.length>MAX_WIRE)throw new IOException("Kayıt arşivi eşitleme sınırını aşıyor.");
  return bytes;
 }
 public static JSONObject decode(byte[] bytes)throws Exception{
  if(bytes==null||bytes.length>MAX_WIRE)throw new IOException("Geçersiz eşitleme verisi");
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  try(GZIPInputStream in=new GZIPInputStream(new ByteArrayInputStream(bytes))){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>MAX_JSON)throw new IOException("Veri çok büyük");out.write(buffer,0,n);}}
  return new JSONObject(out.toString("UTF-8"));
 }
 private SyncWire(){}
}