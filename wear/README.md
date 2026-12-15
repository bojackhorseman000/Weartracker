# WearTracker 3.5 · Wear OS

Android 11 ve üzeri için yerel saat uygulaması. Telefon ve saat aynı uygulama kimliğini ve imza anahtarını kullanır. Derleme, eşitleme ve yedekleme bilgileri [ana dizindeki kılavuzda](../README.md) bulunur.

- **Takvim** bölümünde kayda dokunarak düzenleyiciyi aç. Kısa bir aktif kayda ulaşmak için ⋮ → Aktif kayıt yolunu da kullanabilirsin.
- **Bitir** geçen süreyi kaydeder. **Sil** onaydan sonra kaydı kaldırır. Bağlı bir odak seansı varsa duraklar.
- **Başlangıç ve bitiş** alanlarında çerçeveyi çevirerek zamanı değiştir. Uygula ile taslağa dön, Kaydet ile değişikliği tamamla.
- **Ayarlar** bölümünde periyodik titreşimi, odak bildirimlerini ve otomatik eşitlemeyi yönetebilirsin. Güç tasarrufu zamanlamayı geciktirebilir.

Saat APK'sı için `gradle :wear:assembleDebug` çalıştır. Eşleştirilmiş bir cihaza yüklemek için `adb install -r wear/build/outputs/apk/debug/wear-debug.apk` kullanabilirsin. JSON dışa aktarma cihazın dosya seçicisine bağlıdır.
