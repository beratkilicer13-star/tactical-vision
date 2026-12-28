# Namaz Asistanı — Beta 1

Bu, herkese açık ilk test sürümüdür.

## Özellikler
- Fajr, Öğle, İkindi, Akşam ve Yatsı vakitlerini cihaz üzerinde hesaplar.
- Konum izni veya elle girilen koordinatları kullanır.
- Birden fazla hesaplama yöntemi ve Hanefi/Şafii ikindi seçeneği sunar.
- Her vakit için ayrı hatırlatma, sesli Türkçe duyuru ve 5/10/15 dakika öncesi uyarı içerir.
- Telefon yeniden başladığında ve saat dilimi değiştiğinde alarmları yeniler.
- Hesap, reklam, analiz SDK'sı veya uygulama sunucusu kullanmaz.

## Kurulum
1. APK dosyasını Android telefonuna indir ve aç.
2. Android'in bu kaynaktan yükleme iznini istediği durumda izin ver.
3. Konum izni ver veya koordinatları elle gir.
4. Bildirim ve **Alarmlar ve hatırlatıcılar** izinlerini etkinleştir.
5. Xiaomi/Redmi cihazlarda pil ayarlarından uygulamayı kısıtlamasız yap ve varsa otomatik başlatmayı aç.
6. **Sesi dene** ile TTS sesini kontrol et.

## Beta ve imza uyarısı
Bu APK test amaçlı Android debug imzasıyla oluşturulmuştur; Google Play üretim sürümü değildir. Debug imzası kalıcı dağıtım anahtarı değildir. Gelecekte farklı imzayla yayımlanan bir sürümü yüklerken Android güncellemeye izin vermezse önce mevcut beta uygulamasını kaldırıp yeni sürümü kurman gerekebilir. Bu, uygulama verilerini silebilir.

Google Play yayını için geliştirici hesabı, kalıcı ve güvenli üretim imzası, imzalı Android App Bundle ve mağaza incelemesi gerekir.

## Vakit doğruluğu
Vakitler seçilen hesaplama yöntemine göre farklılık gösterebilir. Türkiye seçeneği açı değerlerine dayalı yaklaşık hesaptır; Diyanet'in resmî vakit servisi değildir. Önemli vakitleri yerel caminin veya resmî takviminle karşılaştır.

## Gizlilik
Konum ve tercihler cihazın özel uygulama alanında saklanır. Uygulama Android Internet iznini istemez ve konum verisini bir sunucuya göndermez. Ayrıntılar: [Gizlilik Politikası](PRIVACY.md).
