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

## Teklifsiz fişler ve müşteriye doğrudan satış (yerel geliştirme)

- Tamamlanmış bir fişte yönetici **Parça, cihaz veya işçilik garantisi kaydet** seçeneğini açar. Parça fişteki gerçek kullanım satırından seçilir; işçilik için yapılan işlem yazılır. Süreler birbirinden bağımsızdır. İşçilikte sağlayıcı servistir ve seri numarası istenmez. Garanti kaydı eklemek stok, tahsilat veya cari bakiyeyi değiştirmez. Bağlantısı olmayan eski garanti kayıtları okunmaya devam eder.
- Masaüstü, iOS ve Android'de **Müşteriler → müşteri kartı → Cihaz ve parça satışı** yolundan aynı sepete cihaz ve parça eklenir. Seri takipli ürünler birer adetlik satırlar halinde girilir; seri girmek zorunlu değildir. Ödeme nakit, kart veya caridir. Ürün garantisi varsa süre ve sağlayıcı satış satırında saklanır. Satış ve garanti geçmişi bu ekrandadır. Özellik ticari cihaz modülünü kullanabilen yöneticilere açıktır.
- **Ayrıca montaj fişi aç** varsayılan olarak kapalıdır. Açılırsa ürün bedelini ve stok hareketini tekrarlamayan, satışı referanslayan bir fiş oluşur. Montaj için ayrıca hizmet bedeli alınacaksa yalnız o hizmet fiş kapanışında girilir. Eski masaüstü tek cihaz kısayolu, yeni istemcide anlaşılmış fiyatı ve satış tarihini koruyarak aynı güvenli satış yolunu kullanır.
- Satış fiyatı katalogdan alınır ve gösterilen fiyatla karşılaştırılır. Yetersiz stok, değişmiş fiyat, geçersiz miktar veya başka bir işletmenin ürününde **tüm sepet** geri alınır. Aynı işlem anahtarıyla aynı satış tekrarlandığında mevcut fiş döner; başka bir sipariş aynı anahtara yazılamaz. Sonuç belirsizse satış geçmişini yenileyin. İki ayrı cihazdan iki farklı anahtarla bilinçli olarak açılan satışlar bağımsız işlemlerdir.
- Satış garantisi satış tarihinden, teklifsiz servis garantisi fişin tamamlanma tarihinden başlar. Satış kalemindeki **Garanti servisi aç** ürün stoklarını ve ödemeyi değiştirmez; aynı kalemde açık fiş varsa o fişi getirir. Garanti süresi olmayan geçmiş satışlara geriye dönük süre atanmaz. Bu geliştirme otomatik iade, değişim veya e-fatura oluşturmaz.
- V54 yeni satış ve kalem tablolarını ekler. Eski cihaz satışı yolu eski istemciler için korunur; eski istemcinin işlem kimliği göndermediği satışlara yeni tekrar koruması geriye dönük uygulanmaz.
- Yerel PostgreSQL deneyi: PowerShell 7'de `./scripts/test-retail-postgres.ps1`. Üretime bağlanmadan yeni bir geçici veritabanında V54, eşzamanlı satış tekrarı, cari borç, montaj kapanışı, garanti ve başarısız sepette geri alma testleri yapılır.

## Servis formundaki garanti metni

PDF yeniden oluşturulduğunda **Garanti ve Bilgilendirme** bölümünde her kayıtlı kalemin adı, süresi, sağlayıcısı ve varsa tarihleri/seri numarası gösterilir. Tekliften gelen kalemde yalnız doğrulanmış kullanım yazılır; teslim henüz tamamlanmadıysa başlangıç tarihi uydurulmaz. Satıştan açılan montaj fişinde, o satışın ürün garantisi satış tarihini korur.

Süre girilmeyen her değişen yedek parça PDF’te kendi adıyla **6 ay (varsayılan)** olarak gösterilir. İşçilik için ayrıca süre yoksa 1 yıl bilgisi korunur. Kayıt eşleşmesi ürün adına değil kullanılan parça satırına dayanır. Seri numaralarıyla yalnız bir kısmı kapsanan satırda kalan miktar ayrı gösterilir. Cihaz için varsayılan süre atanmaz. PDF oluşturma ve takip ekranı stok, tahsilat veya garanti kaydı yaratmaz; önceden indirilen belgeler değişmez.

### Müşteri bazında garanti takibi ve iPhone satış girişi

Yönetici, müşteri kartındaki **Garanti takibi** ekranında servis fişlerini ve yetkili olduğu satışları birlikte görür. Kalem, seri veya fiş/satış numarasıyla arama ve durum filtresi vardır. Açıkça kaydedilen süreler ile varsayılan süreler ayırt edilir. Vade gününün kendisi dahildir; yaklaşan vade aralığı 30 gündür (Türkiye saati). Teslim tarihi bilinmiyorsa süre dolmuş veya aktif gösterilmez. Satış garantisi montaj üzerinden iki kez sayılmaz. Yeni bir talep açmak ayrı bir işlemdir.

iPhone’da **Diğer → Cihaz ve parça satışı** üzerinden ürün veya müşteri seçilerek aynı sepete geçilir. Katalog fiyatı değişiklik kontrolü için korunur; farklı anlaşılan fiyat ve satış tarihi ayrı alanlarda gönderilir. Ödeme ve isteğe bağlı montaj aynı satış işlemine bağlıdır. **Diğer → Garanti takibi** de müşteri seçerek takip ekranına açılır.

## Geçiş ve kontrol

- V53 ek alanlar ve garanti talebi için benzersiz istek anahtarı ekler; mevcut teklifleri veya kapanmış fişleri kendiliğinden dönüştürmez. Hiçbir kaleminde tür seçilmemiş eski teklifler eski akışla işe çevrilir: açıklamalar not olarak kalır, yalnız envantere bağlı parçalar eski fişteki kullanılmış parçalara teklif fiyatıyla geçer. Bu fişler eski istemciden kapatılabilir ve serbest metin ücretli işçilik sayılmaz. Seçim cihaz sürümüne değil, saklanan satırlara dayanır; yeni akış için teklifi düzenleyip türleri seçin. Türlü ve türsüz satırlar karışmışsa belirsiz satırları eşleştirmeden dönüştürmeye izin verilmez. Yeni kalem onayını gerektiren fişler güncel istemciden kapatılmalıdır.
- Katalog alış maliyeti mali raporlarda kalır; teknisyenin kalem/garanti yanıtlarında gönderilmez. Tahsilat ve PDF, teklifteki işçiliği ikinci kez eklemez.
- Yerel PostgreSQL geçiş kontrolü: `scripts/test-warranty-migration.ps1` (ağ dinleyicisi açmadan geçici bir test veritabanı kullanır).
- Sunucu: `backend` dizininde `mvn verify`; masaüstü: `frontend-desktop` dizininde `mvn test`; Android: Gradle `:app:testDebugUnitTest :app:assembleDebug`; iOS: `frontend-appstore` içinde `swift test` ve Xcode ile iPhone/iPad derleme ve ekran testleri.
- Dağıtım öncesi: bir katalog cihazı, parça ve iki işçilikten teklif oluşturun; iki cihazdan yalnızca birini teslim edin; fişte yalnız bir seri numarası/garanti ve gerçek tahsilat bulunduğunu tüm istemcilerde kontrol edin. Kısmi garanti + ücretli satır, bağlantı kesilip tekrar deneme, fiş iptali, eski belgeler ve başka işletmenin verisine erişilememe senaryolarını doğrulayın.
