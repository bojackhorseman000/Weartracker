# WearTracker 1.0
ATracker tarzı, Türkçe, çevrimdışı kişisel zaman takibi. 15 pastel kategori; gün/hafta takvimi, geçmiş ekleme/düzenleme/silme, pasta ve yığılmış sütun grafikleri, hedefler, CSV dışa aktarma, JSON yedekleme. Aktif süre başlangıç zamanından hesaplanır; arka planda sürekli çalışan servis gerekmez. Bir anda yalnızca bir aktivite; manuel çakışmalar engellenir. Gece yarısı aşan kayıtların rapor payları günlere ayrılır.

## APK (GitHub Actions)
1. GitHub'da yeni, tercihen özel depo oluştur. ZIP'i aç, içindeki tüm dosyaları (gizli `.github` dahil) deponun köküne yükle; Android kaynaklarını değil sadece ZIP'i yüklemek yeterli değildir. Alternatif: bilgisayarda klasörü `git init`, `git add .`, `git commit -m "WearTracker 1.0"` ve GitHub'ın verdiği `git remote add origin ...`, `git push -u origin main` komutlarıyla gönder (`git branch -M main` gerekebilir).
2. Actions → Android APK → Run workflow. Başarılı çalışmanın altındaki Artifacts → WearTracker-APK dosyasını indir, ZIP'i aç, `app-debug.apk` dosyasını Android telefonda kur. APK debug imzalıdır; güvenilen kendi deponun çıktısını kur.
3. Bilgisayar alternatifi: Android Studio'da bu klasörü aç, JDK 17, SDK 35 ve Gradle 8.9 ile `gradle :app:assembleDebug` çalıştır. Gradle wrapper ekli değil; Android Studio'da yerel Gradle kullan veya `gradle wrapper --gradle-version 8.9` oluştur.

## Web önizleme
`app/src/main/assets/index.html` bağımsız çalışır. Chrome'da yerel dosya açmak yerine statik HTTP sunucusu kullanılması daha güvenilirdir. Örn. `python -m http.server 8000 --directory app/src/main/assets`. Aynı ağdaki telefondan bilgisayarın IP adresiyle `http://IP:8000` açılabilir. Web sürümü tek cihaz/tarayıcıda localStorage kullanır.

## Saat
Aynı APK bir Android WebView sunan Wear OS cihazında kompakt arayüz seçer; tarayıcıda `?watch=1` ekleyerek tasarım önizlenebilir. Saat üzerinde WebView bulunması ve çalışması gerekir; yerel Wear OS uygulaması veya Tiles/complication değildir. ADB ile `adb install app-debug.apk` denenebilir. Dosya seçici Wear OS'ta bulunmayabilir.

## Sınırlar
Telefon-saat otomatik senkronizasyonu, biyometrik veri, bildirim ve Tiles yok. ATracker CSV içe aktarma şeması bilinmediği için yalnızca kendi JSON yedeği içe alınır. Veriler cihazda tutulur; uygulama silinmeden önce JSON yedeği alın. Gelecek süreler kapsamaya dahil edilmez. Takvim yerel saat diliminde 24 saat ölçeği kullanır (DST günlerinde görünüm oransal). Android SDK/Gradle bu ortamda yok; Android APK ve fiziksel saat test edilmedi.
