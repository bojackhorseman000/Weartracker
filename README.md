# WearTracker

Türkçe, çevrimdışı zaman takibi. **Telefon 1.9** ve **Wear OS 3.6** ayrı APK'lardır. İki cihazda da kayıt başlatabilir, geçmişe giriş ekleyebilir ve kayıtları düzenleyebilirsin.

## Günlük kullanım

- **Başlatmak için** bir kategoriye dokun. Başka bir kategori seçtiğinde önceki süre kaydedilir.
- **Durdurmak için** her iki cihazda Bitir'e dokun. Telefonda kısa girişleri kaldırma ayarı açıksa bir dakikadan kısa otomatik kayıtlar atlanır.
- **Düzenlemek için** aktif kategoriye yeniden dokun; bu işlem sayacı durdurmaz. Telefonun aktif kayıt çubuğu diğer ekranlarda ve sayaç görünmezken erişilebilir kalır.
- Telefonda bitirme, aktivite değiştirme ve silme işlemlerinden sonra kısa süreli **Geri al** kullanılabilir; arada başka bir kayıt değişirse geri alma uygulanmaz. Saatte normal aktivite bitirmeyi sekiz saniye içinde geri alabilirsin (bağlı bir Odak seansı hariç).
- **Favoriler:** telefonda Ayarlar → Kategoriler bölümünden yıldızla; saatte kategoriye uzun bas veya menüden Favoriler'i aç. Favoriler cihaza özeldir.
- **Silmek için** Takvim'de kayda dokun, Sil'i seç ve onayla. Aktif kaydı silmek sayacı durdurur ve geçen süreyi geçmişe eklemez. Kategori korunur. Birden fazla güne taşan kaydın tamamı silinir.
- **Kısa bir kaydı açmak için** telefonda Devam ediyor kartına veya Geçmiş'teki satıra dokun. Saatte takvim başlığındaki tarih menüsünden Aktif kayıt'ı seçebilirsin.
- **Eksik bir süreyi eklemek için** takvimde boş bir saate dokun. Uygulama 15 dakikalık bir aralık önerir ve öneriyi komşu kayıtların sınırında keser. Kaydetmeden önce saatleri değiştirebilirsin.
- **Planlı kayıtlar** takvimde görünür. Raporlara yalnızca geçen süre eklenir. Gün sınırını aşan süreler ilgili günlere bölünür.

Telefonun Odak sayacı varsayılan olarak bağımsız çalışır. Odak ayarlarından otomatik kaydı açabilirsin. Bağlı bir aktif kaydı silersen telefonda odak sayacı bağımsız devam eder, saatte bağlı seans duraklar.

## Eşitleme ve yedek

Telefonu ve saati eşleştir, aynı anahtarla imzalanmış iki uygulamayı da bir kez aç. Kayıtlar Wear OS Data Layer üzerinden eşitlenir. Bağlantı kesildiğinde saat bekleyen değişiklikleri saklar. Durumu telefonun Ayarlar ekranından veya saatin Ayarlar → Veri bölümünden izleyebilirsin. Çakışan özgün kayıtlar telefonda Ayarlar → Çakışma arşivi altında görünür.

Uygulamayı kaldırmadan önce JSON yedeği al. İçe aktarma telefonun mevcut kategorilerini ve zaman kayıtlarını değiştirir. CSV dışa aktarma raporlama içindir.

## Derleme ve kontrol

GitHub Actions → Android APK iş akışı, main ve master dallarına gönderimlerde veya elle çalıştırıldığında iki çıktı üretir. Telefon için `WearTracker-APK`, saat için `WearTracker-Watch-APK` kullanılır. İş akışı deponun kalıcı imzalama ayarını gerektirir. Farklı bir anahtarla imzalanan yerel APK kurulu sürümün üzerine yüklenemez.

Yerel derleme için JDK 17, Gradle 8.9 ve Android SDK 35 gerekir. Projede Gradle wrapper bulunmuyor.

```sh
node tests/time-and-theme.cjs
gradle :wear:testDebugUnitTest :app:assembleDebug :wear:assembleDebug
gradle :app:lintDebug :wear:lintDebug
```

Telefonun web arayüzünü önizlemek için `python -m http.server 8000 --directory app/src/main/assets` komutunu çalıştır. Tarayıcı sürümü verileri localStorage içinde tutar. Saat eşitlemesi Android uygulamasında çalışır.

İsteğe bağlı dokunma testleri için Playwright ve Chromium kurulu bir ortamda `node tests/calendar-ui.cjs` ve `node tests/ux-ui.cjs` çalıştır. Yerel Chromium yolu `CHROMIUM_PATH` ile belirtilebilir.
