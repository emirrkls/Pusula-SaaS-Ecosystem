# Teklif kalemleri ve garanti takibi

**Kapsam:** masaüstü, iOS, Android ve ortak sunucu. Yeni kartlar ve alanlar şirket bazındadır. Bu değişiklik tek başına yayına alınmaz; eski mobil sürümlerin yeni fişleri kapatabilmesi varsayılmamalıdır.

## İşletmenin izleyeceği akış

1. Teklif kaleminde **Parça** veya **Cihaz** için katalog kaydı seçin; **İşçilik** için açıklama girin veya daha önce kullanılan hizmetlerden seçin. İsteğe bağlı garanti için ay ve sağlayıcı girin.
2. **İşe çevir** fiyatları ve koşulları fişe kopyalar. Eldeki *kullanılabilir* stok ayrılan miktar kadar azalır; bu aşama satış, tahsilat veya garanti başlangıcı değildir.
3. Fişte her kalem için gerçek miktarı (kullanılmadıysa 0) doğrulayın. Seri takibi yapılıyorsa her cihaz için bir seri girin. Belirli bir satırı garanti kapsamında ücretsiz yapmak diğer satırları ücretsiz yapmaz.
4. Tahsilatta onaylanan kalemler KDV dahil hesaplanır. Teklif iskontosu korunur; kısmi teslimde gerçekleşen kalemlerin toplamından fazla iskonto uygulanmaz. Fiş kapanınca kullanılmayan miktar iade edilir. Kapanmadan iptal edilirse tüm rezervasyon geri bırakılır.
5. Müşteri kartında **Cihaz ve parça garantileri** kaynak fişi, seri numarasını, kaydedilmiş adresi, sağlayıcıyı ve tarih aralığını gösterir. Aynı gün biten garanti o gün geçerlidir. Kaynak fiş yeniden açılıp kapandığında eski teslim süresi sıfırlanmaz.
6. Teklifsiz tamamlanmış bir fiş için yönetici, fişten **Teslim edilen ürün için garanti kaydet** seçebilir. Bu işlem stok veya finans kaydı üretmez; başlangıç tarihi fişin tamamlanma tarihidir. Tarihsel fişlerde bilinmeyen seri, adres veya süre otomatik doldurulmaz.
7. Aktif karttan **Garanti servisi aç** aynı ürünün kaynak fişine bağlı bekleyen servis açar; mevcut açık talep varsa aynı fiş gösterilir. Bu adım otomatik bir ödeme veya tüm fiş adına ücretsiz kapanış değildir.

## Geçiş ve kontrol

- V53 ek alanlar ve garanti talebi için benzersiz istek anahtarı ekler; mevcut teklifleri veya kapanmış fişleri kendiliğinden dönüştürmez. Hiçbir kaleminde tür seçilmemiş eski teklifler eski akışla işe çevrilir: açıklamalar not olarak kalır, yalnız envantere bağlı parçalar eski fişteki kullanılmış parçalara teklif fiyatıyla geçer. Bu fişler eski istemciden kapatılabilir ve serbest metin ücretli işçilik sayılmaz. Seçim cihaz sürümüne değil, saklanan satırlara dayanır; yeni akış için teklifi düzenleyip türleri seçin. Türlü ve türsüz satırlar karışmışsa belirsiz satırları eşleştirmeden dönüştürmeye izin verilmez. Yeni kalem onayını gerektiren fişler güncel istemciden kapatılmalıdır.
- Katalog alış maliyeti mali raporlarda kalır; teknisyenin kalem/garanti yanıtlarında gönderilmez. Tahsilat ve PDF, teklifteki işçiliği ikinci kez eklemez.
- Yerel PostgreSQL geçiş kontrolü: `scripts/test-warranty-migration.ps1` (ağ dinleyicisi açmadan geçici bir test veritabanı kullanır).
- Sunucu: `backend` dizininde `mvn verify`; masaüstü: `frontend-desktop` dizininde `mvn test`; Android: Gradle `:app:testDebugUnitTest :app:assembleDebug`; iOS: `frontend-appstore` içinde `swift test` ve Xcode ile iPhone/iPad derleme ve ekran testleri.
- Dağıtım öncesi: bir katalog cihazı, parça ve iki işçilikten teklif oluşturun; iki cihazdan yalnızca birini teslim edin; fişte yalnız bir seri numarası/garanti ve gerçek tahsilat bulunduğunu tüm istemcilerde kontrol edin. Kısmi garanti + ücretli satır, bağlantı kesilip tekrar deneme, fiş iptali, eski belgeler ve başka işletmenin verisine erişilememe senaryolarını doğrulayın.
