# Sprint 4: Backup/restore planı ve izole prova (S4-14)

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 21 Aralık 2026, son güncelleme 26 Aralık (bölüm 10 ve 13)
**Durum:** Mert'in onayıyla izole prova yapıldı (bölüm 8), tekrar kullanılabilir araç denendi (bölüm 9), güvenilir manifest denetimi geri yüklemeye bağlandı (bölüm 9, son kısım), süreler ölçüldü (bölüm 10 ve 11). Operasyonel kabul değildir; gerçek hesapla giriş S4-04'ü bekliyor.
**İlgili Issue:** [TODO] (backup/restore için açık bir Issue bulamadım)

## 1. Hedefler

| Hedef | Değer | Bu planda nasıl ölçülür? |
| --- | --- | --- |
| RPO | ≤ 24 saat | Kesinti anı − son **doğrulanmış** yedeğin `pg_dump` başlangıcı |
| RTO | ≤ 4 saat | Kesinti anından, geri yüklenen veritabanıyla açılan API'nin doğrulanmasına kadar |

Nurefşan bu hedefleri ve **günlük** yedek sıklığını 22 Aralık'ta [#65'te onayladı](https://github.com/mert494/student-information-system/issues/65#issuecomment-7964012330). Karar yalnızca hedefleri kaydeder; uygulama veya test kabulü değildir. `docs/sprint2/NFR_Quality_Measures.md` içinde NFR-AVAIL-01 (OQ-10) hâlâ **Open** görünüyor.

**Tam 24 saatte bir yedek, RPO'yu tek başına garanti etmez.** Kesinti bir sonraki yedek bitmeden hemen önce olursa kayıp, 24 saat artı yedek süresi ve gecikme olur. Bu yüzden plan **12 saatte birdir**. Nurefşan bunu 24 Aralık'ta [hedefle uyumlu ve kabul edilebilir buldu](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822); bu, yedeklemenin çalıştığının kabulü değildir. Normal durumda kayıp en fazla yaklaşık 12 saat olur. Bir yedek başarısız olursa, sıradaki yedek saati gelmeden elle tekrarlanmalıdır; yoksa hedef yine aşılabilir.

## 2. 21 Aralık ön provasının değerlendirmesi

Mert'in ilettiği `OPERATIONAL_QA.zip` (SHA-256 `5d7bce4e…8cc061fa`) içindeki prova incelendi. Paketteki 39 dosyanın hash'i manifestle aynı. Betik okundu, yeniden çalıştırılmadı.

**Gösterdiği:** PostgreSQL 18.7'de custom-format dump alınıp ayrı bir container'a geri yüklenebiliyor. 12 + 120 sentetik satır ve kısıtlar aynı, yarım dump reddediliyor. Ağ kapalıydı ve önceki container'lar ile volume'lar değişmedi.

**Göstermediği:**

| No | Eksik | Neden önemli? | Bu plandaki karşılığı |
| --- | --- | --- | --- |
| B1 | SIS şeması kullanılmadı; iki deneme tablosu vardı | Flyway geçmişi ve 10 SIS tablosu denenmedi | Bölüm 5, adım 2 |
| B2 | `pg_dump -n qa_restore` tek şema alıyor | SIS verisi `public` ve `sis_technical` şemalarında. Aynı kalıp tek şemayla kullanılırsa diğeri yedeğe girmez | Tüm veritabanı yedeklenir |
| B3 | Tablolarda identity sütunu yoktu | SIS tablolarının çoğu kimliği otomatik üretiyor. Sayaç geri gelmezse ilk yeni kayıt çakışır | Bölüm 5, adım 6 |
| B4 | Backend, JWT anahtarı ve oturumlar yoktu | RTO, yalnızca veritabanının değil servisin geri gelmesidir | Bölüm 5, adım 7 |
| B5 | 0,30 sn ve 0,40 sn, hedeflerin tuttuğunu göstermez | Yedekle kesinti arasında zaman geçmedi, zamanlayıcı yoktu | Bölüm 1 ve 3 |
| B6 | Hazır olma kontrolü `pg_isready` ile soketten yapılıyor | PostgreSQL imajı ilk açılışta geçici bir sunucu başlatıp kapatıyor; kontrol ona denk gelirse sonraki komut kesilebilir | TCP üzerinden `SELECT 1` (PR #78'deki healthcheck) |

**Sonuç:** Teknik ön prova olarak yeterli, operasyonel kabul için yeterli değil. Paketin kendi raporu da aynı sınırı koyuyor.

## 3. Yedekleme

1. `pg_dump` sunucuyla aynı imajdan, container içinde çalışır: `pg_dump -Fc`. Sahiplik ve yetkiler dump'a dahildir (bölüm 9, V7 ve E6 uyumu). Şema filtresi (`-n`) kullanılmaz.
2. Çıktı önce `.partial` adıyla yazılır. `pg_dump` sıfır kodla biter **ve** `pg_restore --file=/dev/null` dosyanın tamamını okuyabilirse kalıcı adını alır, SHA-256 dosyası yazılır. `pg_restore --list` yetmez: provada %90'ında kesilmiş yedeği de hatasız listeledi, çünkü yalnızca baştaki içindekiler bölümünü okuyor.
3. Dosya PowerShell yönlendirmesiyle (`>`) yazılmaz; PowerShell 5.1 ikili dosyayı bozar.
4. Yedeğin yanına bir kayıt yazılır: başlangıç ve bitiş (UTC), boyut, SHA-256, PostgreSQL sürümü, son Flyway sürümü, kaynak commit.
5. Yedek, veritabanı volume'undan ayrı bir yerde durur. Aynı diskteki kopya, disk veya makine kaybına karşı korumaz (karar B-K2).

**Erişim:** Yedek, parola hash'leri, oturumlar ve öğrenci bilgileri içerir. Klasör 700, dosyalar 600 izinli olur; depoya, CI artifact'ine veya PR'a konmaz. JWT anahtarı ve veritabanı parolası yedekte yoktur; ayrı saklanır.

## 4. Geri yükleme kuralları

- Her zaman **yeni ve boş** bir veritabanına yüklenir. Mevcut veritabanının üzerine yazılmaz; `--clean` kullanılmaz.
- Önce SHA-256 doğrulanır, tutmazsa durulur.
- **Backend, geri yükleme bitmeden başlatılmaz.** Önce başlarsa Flyway boş veritabanında V1–V6'yı kurar ve geri yükleme var olan tablolarla çakışır.
- `pg_restore --exit-on-error --single-transaction` kullanılır: hata olursa hiçbir şey yüklenmiş sayılmaz.
- **JWT anahtarı değiştirilir.** Yedekten sonra çıkış yapmış bir oturum, eski yedekte hâlâ açık görünür; token'ı 15 dakikalık süresi dolana kadar yeniden geçerli olurdu. Yeni anahtar eski token'ların tümünü geçersiz kılar; herkes yeniden giriş yapar.
- Eski veritabanı ve volume, doğrulama kabul edilene kadar silinmez.

## 5. İzole prova

### Sınırlar

| Konu | Sınır |
| --- | --- |
| Kaynaklar | Yalnızca yeni `sis-s4-14-src` ve `sis-s4-14-dst` projeleri, kendi volume ve ağlarıyla |
| Mevcut kaynaklar | 21 Aralık'ta makinede bulunan 13 container ve 12 volume başlatılmaz, bağlanmaz, değiştirilmez |
| İmajlar | Makinedeki `postgres:18.7` (`64c8b0d3…`) ve backend `57b6dcce…` (`56fd54a`). Build ve pull yok. V1–V6 bu commit'te `develop` (`2df1fa1`) ile aynı |
| Portlar | Host'a port açılmaz; kontroller container ağından yapılır |
| Veri | Yalnızca sentetik. Parola ve JWT anahtarı prova için rastgele üretilir, ekrana ve loglara yazılmaz |
| Host | Ayar değişmez. `prune`, `down -v` ve volume silme yok |
| Bitiş | Container'lar durdurulur, volume'lar inceleme için kalır |

### Adımlar

1. Container, volume ve ağ listesi kaydedilir. `sis-s4-14-*` adında bir şey varsa durulur.
2. Kaynak PostgreSQL ve backend açılır; Flyway V1–V6'yı kurar. Backend durdurulur ve bütün SIS tablolarına sentetik kayıt eklenir.
3. Kaynağın özeti alınır: tablo başına satır sayısı ve içerik hash'i, `flyway_schema_history`, kısıtlar, indeksler, identity sayaçları.
4. Bölüm 3'e göre yedek alınır.
5. Yedekten **sonra** kaynağa birkaç kayıt daha eklenir. Bunlar geri yüklemede **olmamalıdır**; böylece veri kaybı penceresi gerçekten gösterilir. Ardından kaynak durdurulur ve RTO süresi başlar.
6. Boş hedef PostgreSQL açılır, yedek yüklenir ve özet 3. adımdakiyle karşılaştırılır. Her identity tablosuna geri alınan bir transaction içinde yeni kayıt eklenerek sayaçlar denenir.
7. Backend yeni JWT anahtarıyla hedefe bağlanır. Beklenen: 6 migration doğrulanır, yeni migration çalışmaz, `/health` 200 ve kimliksiz `/api/v1/students` 401 döner. RTO süresi burada durur.
8. Olumsuz kontroller: bir baytı değişmiş yedek SHA-256'da, yarım yedek tam okumada ve yüklemede, dolu hedefe yükleme de hatayla durmalı.
9. 1. adımdaki liste yeniden alınır; önceki kaynaklar aynı olmalıdır.

### Kabul ölçütleri

- 6. adımdaki özetler birebir aynı, 5. adımdaki sonraki kayıtlar yok.
- 7. adımdaki dört kontrol geçiyor, 8. adımdaki üç olumsuz kontrol hatayla duruyor.
- Ölçülen süre 4 saatin altında ve hangi adımları kapsadığı yazılı.
- Loglarda ve kanıtlarda parola veya anahtar yok; her kanıt dosyasının SHA-256'sı var.

### Provanın kapsamadıkları

- **Gerçek hesapla giriş, rol kontrolü ve API'den kayıt okuma:** S4-04 onayını bekliyor. Bu yapılmadan operasyonel kabul istenmez.
- **RPO'nun sürekli sağlandığı:** Zamanlanmış yedeklerin bir süre izlenmesi gerekir.
- **Makine kaybı:** Yedek başka bir yere kopyalanıp oradan yüklenmeden gösterilmiş olmaz.
- **Gerçekçi veri boyutu:** Süre, küçük sentetik veriyle ölçülür. 25 Aralık'ta daha büyük veriyle tekrarlandı (bölüm 10).

## 6. Bekleyen kararlar

| No | Karar | Kim | Önerim |
| --- | --- | --- | --- |
| B-K1 | İzole prova bölüm 5'teki sınırlarla başlayabilir mi? | Mert | **Onaylandı ve yapıldı** (22 Aralık) |
| B-K2 | Yedeğin ikinci kopyası nerede duracak? | Mert, Arda | Makine dışında, erişimi kısıtlı ve şifreli bir yer |
| B-K3 | Yedek aralığı ve saklama süresi | Nurefşan, Arda | Aralık: 12 saat, PO'ya [uygun](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822). Saklama süresi açık; önerim 7 gün |
| B-K4 | Zamanlayıcı ders kapsamında gerekli mi, yoksa belgelenmiş elle yedek yeter mi? | Nurefşan, Mert | Elle çalışan tek komut ve belge. Zamanlayıcı istenirse WSL içinde kurulmamalı (bölüm 8) |
| B-K5 | Geri yüklemeden sonra JWT anahtarının değişmesi kabul mü? | Arda | Evet |
| B-K6 | RPO/RTO onayının GitHub'a kaydı | Nurefşan | **Yapıldı** ([#65](https://github.com/mert494/student-information-system/issues/65#issuecomment-7964012330), 22 Aralık) |

## 7. Tahmini süre

| İş | Tahmin | Önkoşul |
| --- | --- | --- |
| Yedekleme ve geri yükleme aracı | Hazır ve denendi (bölüm 9) | |
| İzole prova ve kanıt paketi | Yapıldı | |
| Gerçek hesap ve API ile son doğrulama | 1–2 saat | S4-04 |

## 8. Prova sonucu, 22 Aralık 2026

Bölüm 5'teki sınırlarla `sis-s4-14-src` ve `sis-s4-14-dst` üzerinde yapıldı: V1–V6 şeması, `56fd54a` backend imajı, 2.000 öğrenci ve 10.000 ders kaydı dahil 11 tabloda sentetik veri. Plandan bir fark var: yedek alınırken backend durdurulmadı, yani yedek çalışan sistemden alındı.

| Konu | Sonuç |
| --- | --- |
| İçerik | 11 tablonun satır sayısı ve içerik hash'i aynı |
| İlişkiler | 9 yabancı anahtarın hiçbirinde sahipsiz kayıt yok |
| Yapı | İndeksler, sütunlar ve identity sayaçları aynı; 91 kısıttan 86'sının metni aynı (aşağıya bakın) |
| Yeni kayıt | 9 identity tablosunda yeni kimlik, geri yüklenen en büyük değerin üstünde |
| Backend | Flyway 6 migration'ı doğruladı, yenisini uygulamadı. `/health` 200, kimliksiz `/api/v1/students` 401 |
| Anahtar değişimi | Eski anahtarla imzalı token 401, aynı oturum yeni anahtarla 200 |
| Anahtar değişmezse | Yedekten sonra çıkış yapılmış oturumun token'ı yeniden **200** aldı. Bölüm 4'teki kuralın gerekçesi böylece doğrulandı |
| Veri kaybı penceresi | Yedekten sonra eklenen 3 öğrenci ve 1 çıkış geri gelmedi (beklenen) |
| Olumsuz kontroller | Bozuk yedek SHA-256'da, yarım yedek tam okumada ve yüklemede, dolu hedefe yükleme hatayla durdu; geride kısmi veri kalmadı |
| Süre | Yedek 0,9 sn; kesintiden doğrulanmış servise 18,5 sn |

**Karşılanmayan ölçüt:** 29 kontrolün 28'i geçti. "Özetler birebir aynı" ölçütü harfiyen sağlanmadı: beş `CHECK` kısıtını PostgreSQL dump sonrası farklı yazıyor. Kaynakta ve hedefte 50 değer denemesinin 50'si aynı sonucu verdi, yani işlevsel fark bulunmadı.

**QA değerlendirmesi:** Ahmet farkı PostgreSQL 18'de bağımsız olarak yeniden üretti ve [PR #91 incelemesinde](https://github.com/mert494/student-information-system/pull/91) işlevsel olmayan, bilinen bir fark olarak kabul etti. İsteği üzerine beş kısıtın önceki ve sonraki tam metni [known_check_rewrites.tsv](tools/known_check_rewrites.tsv) dosyasına yazıldı. Bu kural provanın kayıtlı verisine uygulandığında 91 kısıtın tamamı eşleşiyor. Sonuç bu yüzden **belgelenmiş bir istisnayla 29/29** olarak okunabilir; `result.json` içindeki ilk sonuç 28/29 olarak duruyor.

**Kararlar, 23 Aralık:** Ahmet `81dcf04` üzerinde araçları ve prova kanıtını [onayladı](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6481227810); farkı kendi PostgreSQL 18.7 kurulumunda aynı metinlerle yeniden üretti. Arda beş dönüşümü belgelenmiş, kesin ve kararlı, işlevsel olmayan bir istisna olarak [kabul etti](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800). Başka her kısıt farkı geri yüklemeyi durdurmaya devam eder. Bu kararlar zamanlanmış yedeği, makine dışı kopyayı veya ölçülmüş RPO/RTO'yu kapsamaz.

**Sürelerin anlamı:** 18,5 saniye küçük veriyle ve betikle ölçüldü. Kesintinin fark edilmesi, yedeğin başka yerden getirilmesi ve insan kararları dahil değil. RPO için ölçüm yok; bunu yalnızca düzenli yedekler gösterebilir.

**Yeni bulgu:** Bu makinede WSL boşta kalınca kapanıyor ve Docker da duruyor. WSL içindeki bir zamanlayıcı bu yüzden yedek saatini kaçırabilir. Zamanlayıcı istenirse Windows Görev Zamanlayıcı veya sürekli açık bir sunucu gerekir (B-K4).

**Kanıt:** Barış'ın makinesinde `sis-s414-evidence/s4-14-restore-rehearsal-20261222.zip` (depoda değil).

## 9. Tekrarlanabilir araç, 22 Aralık 2026

Provadaki adımlar tek komutluk bir araca dönüştürüldü: [sis_backup.sh](tools/sis_backup.sh). Kullanımı [Docker runbook](S4_Docker_Runbook.md) bölüm 5 ve 6'da. Aynı izole projelerde iki kez çalıştırıldı; her koşuda 16 kontrolün 16'sı geçti. Bunların 9'u yedek aracına, 7'si [S4-04 hedef kontrolüne](S4-04_Resource_Inventory.md) ait.

| Kontrol | Sonuç |
| --- | --- |
| Backend çalışırken ve o sırada kayıt eklenirken yedek | Alındı. Dump ve özet aynı veritabanı anından; geri yüklenen içerik özetle aynı |
| Yedeğin doğrulanması ve yaşı | Geçti |
| Yeni veritabanına geri yükleme | Geçti; satırlar, içerik hash'leri, kimlik sayaçları ve kısıt doğrulaması kontrol edildi |
| Var olan veritabanına yükleme | Reddedildi |
| `sis_candidate` adına yükleme | Reddedildi |
| Bozuk yedek | SHA-256 kontrolünde reddedildi |
| Hash'i yeniden hesaplanmış yarım yedek | Tam okumada reddedildi |
| 25 saatlik yedek | RPO aşıldı uyarısı ve hata kodu |
| Geri yüklenen veritabanıyla backend | 6 migration doğrulandı, yenisi yok; `/health` 200, kimliksiz istek 401 |

Son satır 16 kontrolün dışında ayrıca okundu. Yedek 0,6–0,7 saniye sürdü. Araç yedek zamanlamaz, eski yedekleri silmez ve makine dışına kopyalamaz. Önceki 13 container, 12 volume, imajlar ve kaydedilen host ayarları iki koşuda da değişmedi.

**Satır sonu:** `.gitattributes`, `docs/sprint4/tools` altındaki dosyaları LF olarak sabitler; CRLF'e dönen betik WSL'de çalışmaz.

### QA sonrası düzeltmeler, 23 Aralık 2026

- **F91-1:** `restore`, çalıştırma izni olmayan temiz bir checkout'ta "Permission denied" (exit 126) ile duruyordu. Hata yeniden üretildi ve düzeltildi. İlk iki koşu bunu göstermemişti, çünkü betikler izinlerin farklı göründüğü Windows klasöründen çalıştırılmıştı.
- **Kısıt karşılaştırması:** Yedek artık kısıtların tam metnini `constraints.txt` dosyasında saklıyor. Geri yüklemede yalnızca beş bilinen dönüşüm kabul edilir; başka her fark hatadır. 23 Aralık'tan önce alınmış yedeklerde bu dosya yoktur ve araç onları yüklemez (yalnızca deneme yedekleri vardı).
- **F91-3, F91-4:** Satır sonu kuralı eklendi; boşluk içeren yedek yolları çalışıyor.
- Yedek sırasında oluşan veritabanı hatası artık ekrana yazılıyor.

Linux'ta temiz bir clone'dan yapılan yeni koşuda **14/14** kontrol geçti. Ek olarak: ham metinde tam 5 kısıt farklıydı; geri yüklenen veritabanı ikinci kez yedeklenip yüklendiğinde metin değişmedi; beşten birinin değeri değiştiğinde, bir kısıt eksik olduğunda ve başka bir kısıt değiştiğinde araç durdu. `sis_target_check.sh` değişmedi. Backend bu koşuda yeniden açılmadı.

**Kanıt:** Barış'ın makinesinde `sis-s414-evidence/s4-ops-tools-20261222.zip` (depoda değil). QA için dump içermeyen birleşik paket: `s4-14-qa-evidence-20261223.zip`.

### Grade şeması (V7) uyumu, 23 Aralık 2026

**Durum:** Aday. PR #94 (o gün `0103785`) henüz `develop`'ta değil; teknik onay ve QA bekliyor.

Önceki araç V7 yedeğini yüklemiyordu: 5 yerine 15 `CHECK` metni değişiyor. Ayrıca yetkileri yedeklemediği için `sis_grade_runtime` geri yüklenen veritabanında `grade` tablosunu okuyamıyordu.

- Yetkiler artık dump'a dahil. Yedekteki `access.txt`; yetkileri, rol özelliklerini, trigger'ları ve satır güvenliği ayarlarını saklar. Geri yüklemede her fark hatadır.
- 10 yeni `CHECK` dönüşümü [listeye](tools/known_check_rewrites.tsv) eklendi. Bunları Arda ve Ahmet onaylamalı. Ayrıntılı inceleme aşağıda, "15 `CHECK` farkının incelemesi" bölümündedir.
- Araç rol oluşturmaz. Rol yoksa veritabanını açmadan durur.
- `access.txt` içermeyen eski yedekler yüklenmez.

| Kontrol | Sonuç |
| --- | --- |
| V7 yedeği ve geri yükleme (19 not, 35 audit kaydı, sentetik) | Geçti |
| V6 yedeği ve geri yükleme | Geçti |
| Geri yüklenen veritabanının ikinci kez yedeklenmesi ve yüklenmesi | Geçti; metin yeniden değişmedi |
| `sis_grade_runtime`: `grade` okuma, `grade_audit` ekleme | Çalıştı |
| `sis_grade_runtime`: `grade_audit` üzerinde `UPDATE`, `DELETE`, `TRUNCATE`, trigger kapatma | Reddedildi |
| Tablo sahibi: `grade_audit` üzerinde `UPDATE`, `DELETE`, `TRUNCATE` | Trigger reddetti |
| Yetki, trigger, `CHECK` sınırı veya rol özelliği farklı | Araç durdu |
| Rolün olmadığı ayrı sunucu | Araç durdu, veritabanı oluşmadı; rol oluşturulunca yükleme geçti |

**Yapılmadı:** Bağımsız QA tekrarı yok. Backend'in açılması bir sonraki bölümde denendi.

**Kanıt:** Barış'ın makinesinde `sis-s414-evidence/v7-20261223` (depoda değil, dump içermez).

### E6 ve güvenlik metadata'sı uyumu, 24 Aralık 2026

**Durum:** Aday. [Arda'nın kararındaki](https://github.com/mert494/student-information-system/pull/101#issuecomment-8009235995) 5. bölüme göre hazırlandı. Güncel inceleme durumu aşağıda, "Arda'nın kararı ve #110 ile iş bölümü" bölümündedir. İlk deneme PR #103 (`0742d27`) ve PR #101 (`a776d96`) ile yapıldı. Aşağıdaki tablo, 24 Aralık'ta güncel sürümlerle tekrarlanan provadır.

| Kullanılan sürüm | Commit |
| --- | --- |
| Araç, temiz clone | `2f9845d37f866805ceb4614ad224f5fafc8b1d8e` |
| Roller, yetkiler ve fingerprint kodu (#101) | `815928867bb6cd2d6785f48f4fe1a7d440fee207` |
| Uygulama, Grade verisi ve DDL koruması (#103) | `49f4f494b01ca8ee79e896ea2f78b87e4628ddb7` |

Araç artık şunları da yedekler ve geri yüklemede karşılaştırır. Her fark veya eksik kayıt geri yüklemeyi başarısız sayar:

- veritabanı, şema, tablo, sequence, fonksiyon, tip, extension ve event trigger sahipleri
- event trigger'ın olayı, fonksiyonu ve açık olup olmadığı; fonksiyonların içeriği
- veritabanı yetkileri, varsayılan yetkiler, sistem fonksiyonlarına verilen ek yetkiler
- rol üyeliklerindeki `ADMIN`, `INHERIT`, `SET` seçenekleri ve rol ayarları
- rollerin ve veritabanının bağlantı sınırı, rolün son geçerlilik tarihi (24 Aralık'ta eklendi)

**Sonuç: 67 kontrolün 67'si geçti.** Veri sentetiktir: 20 not, 36 audit kaydı, 48 öğrenci.

| Konu | Denenen | Sonuç |
| --- | --- | --- |
| Yedek ve geri yükleme | Tek sahipli şema; ayrı sahip, runtime ve coordinator rolleri; ikinci tur; V6 şeması | Geçti |
| Sahip, yetki, rol, üyelik, trigger | 137 satırlık `access.txt` kaynakta ve iki turda | Birebir aynı |
| DDL koruması | Kilitsiz DDL (sahip ve superuser), yalnızca shared kilit, sahibin korumayı kapatması | Hepsi reddedildi; exclusive kilitle DDL çalıştı |
| Audit | `UPDATE`, `DELETE`, `TRUNCATE`: runtime, coordinator ve superuser | 9 denemenin 9'u reddedildi (superuser'ı trigger durdurdu) |
| Runtime | `grade` okuma, `grade_audit` ekleme | Çalıştı |
| Coordinator | 12 tabloda sıralı `SHARE ROW EXCLUSIVE` kilidi; audit'e ekleme | Kilit alındı; ekleme reddedildi |
| Bağlantı hesabı | `SET ROLE` olmadan okuma; sahip rolüne geçme | Reddedildi |
| Yedek kaydında 10 fark | Event trigger yok veya kapalı; koruma fonksiyonunun sahibi, içeriği, yetkisi; tablo sahibi; audit yetkisi; audit trigger'ı kapalı; üyelik seçeneği; sahipsiz eski kayıt | Araç 10'unda da durdu |
| Sunucudaki rol farkı | Login izni, bağlantı sınırı, `ADMIN` seçeneği, rol ayarı | Araç 4'ünde de durdu; düzeltilince geçti |
| `CHECK` listesi | 15 satırın her biri tek tek çıkarıldı; bir satırın sınırı 101 yapıldı | Araç 16 denemede de durdu |
| Rollerin olmadığı ayrı sunucu | Roller yokken, sonra oluşturulunca | Önce durdu, veritabanı oluşmadı; sonra geçti |
| Yedek kullanıcısının adı farklı sunucu | Ayrı sahipli yedek | Geri alındı, tablo kalmadı |
| Veritabanının bağlantı sınırı farklı | Sınırı 7 olan kaynak | Araç durdu |
| Uygulama, geri yüklenen veritabanıyla | Açılış ve yeni migration | `/health` 200, anonim istek 401, 7 migration doğrulandı; ikinci kopyada yeni migration uygulandı |

### 15 `CHECK` farkının incelemesi, 24 Aralık 2026

Mert, #101'in v2 fingerprint'inin geri yüklemeden sonra değiştiğini bildirdi. Bunu kendi ortamımda, #101'in değiştirilmemiş koduyla ve bu aracın kendi yedeğiyle yeniden ürettim.

| | v2 fingerprint (SHA-256) |
| --- | --- |
| Kaynak (#101'deki sabit değerle aynı) | `239b176df3be595babc02042f6df137515c524c6ae08b309b61843a2af9b8e5b` |
| Birinci geri yükleme | `64de63a6d2cd6340f295d4c5b4ce009fff69ddb6edea8cfa0bf56d618c82b992` |
| İkinci geri yükleme | Birinciyle aynı |

İki metin arasında tam 15 satır farklı ve hepsi `CHECK` kısıtı. Diğer 107 kısıt ve `access.txt` satırlarının tamamı aynı.

| No | Kısıt | Tür | Durum |
| --- | --- | --- | --- |
| 1 | `account.ck_account_role` | Liste | Kabul edildi (23 Aralık) |
| 2 | `account.ck_account_status` | Liste | Kabul edildi |
| 3 | `course.ck_course_status` | Liste | Kabul edildi |
| 4 | `course_offering.ck_offering_status` | Liste | Kabul edildi |
| 5 | `student.ck_student_status` | Liste | Kabul edildi |
| 6 | `grade.grade_status_check` | Liste | **Onay bekliyor** |
| 7 | `grade.grade_draft_value_check` | Sayı aralığı | **Onay bekliyor** |
| 8 | `grade.grade_published_value_check` | Sayı aralığı | **Onay bekliyor** |
| 9 | `grade_audit.grade_audit_action_check` | Liste | **Onay bekliyor** |
| 10 | `grade_audit.grade_audit_old_status_check` | Liste | **Onay bekliyor** |
| 11 | `grade_audit.grade_audit_new_status_check` | Liste | **Onay bekliyor** |
| 12 | `grade_audit.grade_audit_old_draft_value_check` | Sayı aralığı | **Onay bekliyor** |
| 13 | `grade_audit.grade_audit_new_draft_value_check` | Sayı aralığı | **Onay bekliyor** |
| 14 | `grade_audit.grade_audit_old_published_value_check` | Sayı aralığı | **Onay bekliyor** |
| 15 | `grade_audit.grade_audit_new_published_value_check` | Sayı aralığı | **Onay bekliyor** |

Yalnızca iki tür dönüşüm var. Tam metinler [known_check_rewrites.tsv](tools/known_check_rewrites.tsv) dosyasında.

- **Liste (9 kısıt):** Tür dönüşümü dizinin tamamı yerine her elemana yazılıyor. Örnek: `(ARRAY['ACTIVE'::character varying, …])::text[]` yerine `ARRAY[('ACTIVE'::character varying)::text, …]`. Değerler aynı.
- **Sayı aralığı (6 kısıt):** İç içe `AND` parantezi düzleşiyor: `((a AND b) AND c)` yerine `(a AND b AND c)`. Sınırlar aynı.

**Davranış:** Her kısıtın eski ve yeni metni aynı değerlerle denendi: izin verilen değerler, `NULL`, `NaN`, sonsuz, sınırın hemen altı ve üstü, fazla ondalık, büyük-küçük harf, boşluk ve Türkçe `İ`. **390 denemenin 390'ı aynı sonucu verdi** (286 ret, 104 kabul). İşlevsel fark bulunmadı.

### Arda'nın kararı ve #110 ile iş bölümü, 25 Aralık 2026

[Arda 24 Aralık'ta karar verdi](https://github.com/mert494/student-information-system/pull/101#issuecomment-8041443197): provisioning fingerprint'i değişmeyecek ve geri yüklenen veritabanını reddetmeye devam edecek. Geri yükleme için ayrı bir denetim gerekiyor: her `CHECK`, güvenilir kaynakla ve metin yerine anlam olarak karşılaştırılmalı. Bu denetimi [#110](https://github.com/mert494/student-information-system/pull/110) hazırladı; burada ikinci kez yazılmadı.

| Konu | Bu araç (#106) | #110 |
| --- | --- | --- |
| Görev | Gerçek yedek ve geri yükleme | 15 `CHECK` dönüşümünün aynı anlama geldiğini gösterme |
| Neyle karşılaştırır | Yedeğin kendi kaydıyla | Depodaki sabit v2 manifestiyle |
| `CHECK` yöntemi | 15 satırlık listeyle birebir metin | PostgreSQL'in ifade ağacı |
| Veri, sayaçlar, roller, üyelikler, bağlantı sınırları | Denetler | Kapsamı dışında veya yalnızca test verisinde |
| Nerede çalışır | Compose projesindeki veritabanında | Yalnızca kendi oluşturduğu test veritabanında |

İki PR'da ortak dosya yok. #110'un değiştirilmemiş kontrol kodu (`9d8658b`), bu aracın (`597b641`) yedekleyip geri yüklediği veritabanlarında denendi:

| Deneme | Bu araç | #110 |
| --- | --- | --- |
| Normal yedek ve geri yükleme | Geçti | 25 `CHECK`'in 25'i eşdeğer; 15'inin metni farklı |
| Listedeki 15 önceki ve sonraki metin | — | 15/15 birebir aynı; önceki metinlerin hepsi sabit manifestte de var |
| Geri yüklemeden sonra bir sınır 101 yapıldı | Bu aşamada çalışmaz | Reddetti |
| Yedekten **önce** kaynakta bir `CHECK` gevşetildi | **Geçti**, çünkü yedek de aynı kaydı taşıyor | Reddetti: kaynak, sabit manifestle aynı değil |

Son satır iki aracın neden birlikte gerektiğini gösteriyor. Bu açık, denetim geri yüklemeye bağlanınca kapandı; aşağıda "Güvenilir manifest denetiminin bağlanması" bölümünde.

**İnceleme durumu, 25 Aralık 2026:**

- **Ahmet** bu aracı `597b641` için [onayladı](https://github.com/mert494/student-information-system/pull/106#pullrequestreview-6501463634). Windows PostgreSQL 18.7'de yedekleyip geri yükledi; 15 metin çifti kendi ölçümüyle aynı çıktı. 25 Aralık'ta `2b4022b` için [yeniden onayladı](https://github.com/mert494/student-information-system/pull/106#pullrequestreview-6510253691) ve F106-1'i kapattı. Zamanlanmış yedek, makine dışı kopya, RPO/RTO ve sonradan bağlanan manifest denetimi onayın dışında.
- **Arda** #110'un yöntemini doğru buldu ama [değişiklik istedi](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275): kontrol, sabit manifestin özetini manifestle aynı kopyadan okuyor. Düzeltmeyi [#113](https://github.com/mert494/student-information-system/pull/113)'te (`5d9f7dd`) aynı gün [onayladı](https://github.com/mert494/student-information-system/pull/113#issuecomment-8073589307); Ahmet de gerçek bir Windows PostgreSQL 18.7 geri yüklemesiyle [onayladı](https://github.com/mert494/student-information-system/pull/113#pullrequestreview-6510253020).
- Ahmet'in bu araç için iki küçük önerisi vardı. **F106-1** (`bc` yoksa süre boş kalıyor) düzeltildi ve kapandı, aşağıda. Kimlik sayacı hatasının, sorunun kaynakta da olduğunu söylemesi önerisi açık.

**Arda'nın #106 için kabul şartları** ([25 Aralık](https://github.com/mert494/student-information-system/pull/106#issuecomment-8048393871)). Görev ayrımını doğru buldu; araç tek başına uçtan uca kabul sayılmıyor.

| No | Şart | Durum | Kim |
| --- | --- | --- | --- |
| 1 | #110'daki F110-1 düzelir: beklenen özet manifestten bağımsız sabitlenir, ikisi birlikte değiştirilince reddedilir | Tamam: [#113](https://github.com/mert494/student-information-system/pull/113) (`5d9f7dd`), Arda ve Ahmet onayladı | — |
| 2 | #110'un denetimi, geri yüklemeden sonra **gerçek hedefte** çalışır. Yalnızca okur; başarısızsa geri yükleme başarısız sayılır | **Bağlandı** ve denendi (aşağıda). Yeni HEAD'in incelemesi bekleniyor | Arda, Ahmet |
| 3 | 15 `CHECK` onaylı manifestle eşdeğer, diğer bütün metadata birebir aynı | Her geri yüklemede denetleniyor; 2. şarttaki incelemeye bağlı | Arda, Ahmet |
| 4 | Nihai birleşik kaynakta Windows PostgreSQL 18.7 ile QA tekrarı | Ahmet #113'ü ve [#117](https://github.com/mert494/student-information-system/pull/117)'yi Windows'ta ayrı ayrı denedi. Denetim bağlı araçla yapılmadı | Ahmet |

Ahmet'in `2b4022b` onayı denetimin bağlanmasını kapsamaz; yeni HEAD ayrıca incelenmelidir.

### F106-1 düzeltmesi, 25 Aralık 2026

**Sorun:** Araç süreyi `bc` ile hesaplıyordu. `bc` yoksa `seconds=` boş kalıyor, komut yine başarılı bitiyordu. **Düzeltme:** Süre artık milisaniye olarak ve yalnızca kabuk aritmetiğiyle hesaplanıyor. Yedek süresi artık container'ı bulma adımını da içeriyor; başka bir davranış değişmedi.

| Deneme (V1–V7 şeması, 50.000 sentetik öğrenci) | Önceki araç | Düzeltilmiş araç |
| --- | --- | --- |
| `bc` olmadan yedek | `seconds=` boş | 0,715 sn (dış saat 0,728) |
| `bc` olmadan geri yükleme, 3 tur | `seconds=` boş | 1,360 / 1,459 / 1,413 sn (dış saat 1,375 / 1,474 / 1,428) |
| `date` nanosaniye vermiyor | — | İş başlamadan durur; klasör ve veritabanı oluşmaz |
| Koşu sırasında saat geri alındı | — | Geri yükleme geçer, süre `invalid(clock moved back)` yazılır |
| Var olan hedef, bozuk yedek | — | İkisi de reddedildi |

Süre hesabı Git Bash'te (`bc` yok) ve Türkçe yerel ayarla da doğru çıktı. Bölüm 10'daki süreler aracın dışındaki bir saatle ölçüldüğü için bu hatadan etkilenmedi.

### Güvenilir manifest denetiminin bağlanması, 25 Aralık 2026

`restore` artık son adım olarak [sis_restore_check.py](tools/sis_restore_check.py) dosyasını çalıştırır. Aracın önceki kontrolleri değişmedi ve bu adımdan önce çalışır.

- **Neyle karşılaştırır:** Depodaki sabit v2 manifestiyle. Yedekten yalnızca kaynak veritabanının yerel ayarı (locale) okunur.
- **Kanıt kodu #113'ündür, kopyalanmadı.** Denetleyici ve sorguları bir checkout'tan okunur; dört dosyanın SHA-256 özeti sabittir. Manifestin özetini #113'ün kendisi sabitler.
- **`CHECK` tanımları:** PostgreSQL, manifestteki metinleri `postgres` veritabanında geçici tablolara yazar ve işlem geri alınır. Oluşan ifade ağaçları, geri yüklenen veritabanındakilerle karşılaştırılır. Geri kalan bütün metadata manifestle birebir aynı olmalıdır.
- **Salt okunur:** Geri yüklenen veritabanı yalnızca okunur.
- **Fail-closed:** Denetim çalışamayacaksa veritabanı hiç oluşturulmaz. Denetim başarısızsa komut hata koduyla biter ve `OK restore` yazmaz. Atlama seçeneği yoktur.
- **Provisioning:** Değişmedi. Geçen bir veritabanı da provisioning hedefi değildir.

#113 bu dosyalarla aynı branch'te olmadığı sürece checkout'un yeri `SIS_RESTORE_CHECK_ROOT` ile verilir ([runbook](S4_Docker_Runbook.md), bölüm 6).

**Prova:** Tek kullanımlık iki PostgreSQL 18.7 sunucusu, 20.000 sentetik öğrenci, [#117](https://github.com/mert494/student-information-system/pull/117) kaynağının (`84f42c6`) test şeması, #113 `5d9f7dd`. **30 kontrolün 30'u beklendiği gibi.** Önceki araç `2b4022b`.

| Deneme | Önceki araç | Yeni araç |
| --- | --- | --- |
| Normal geri yükleme ve ikinci tur | Geçti | Geçti: 25 `CHECK` eşdeğer, 15 metin farklı |
| Yedekten **önce** 4 `CHECK` bozuldu: iki sınır gevşetildi, biri silindi, biri `COALESCE` ile sarıldı | 4'ünü de **kabul etti** | 4'ünü de reddetti |
| Yedekten önce audit trigger'ı veya DDL koruması kapatıldı, `PUBLIC`'e not okuma yetkisi verildi, sütun eklendi, yabancı anahtar silindi | 5'ini de **kabul etti** | 5'ini de reddetti |
| Geri yüklemeden sonra bir sınır 101 yapıldı | — | Denetim reddetti |
| Yerel ayarı farklı sunucu | **Kabul etti** | Reddetti |
| Denetleyici değiştirilmiş veya yok; manifest ve checksum'ı birlikte değiştirilmiş; `python3` yok | — | 4'ünde de veritabanı oluşturulmadan durdu |
| Var olan hedef, yanlış ad, bozuk yedek, geride kalmış kimlik sayacı | — | Önceki kontroller 4'ünde de durdurdu |

- **Salt okunurluk:** Sunucu logunda bu veritabanına giden 45 komutun hepsi `begin`, `set`, `select` veya `rollback`; hiçbiri yazma işlemi başlatmadı. Kataloglar ve satırlar önce ve sonra aynı.
- **Manifest metni ile migration'ların oluşturduğu kısıtlar:** 25'inin 25'i eşdeğer.
- **Süre:** Denetim tek başına 0,70–0,74 sn sürdü.

**Sonuçları:**

- **Güvenilir manifestten farklı hiçbir şema artık `OK restore` vermez.** V6 veritabanı, Compose'un varsayılan `sis_local` kullanıcısıyla kurulan V7 veritabanı ve sunucudaki fazladan bir rol ayrıca denendi; üçü de reddedildi, önceki araç üçünü de kabul etmişti. Veri yüklenmiş ve yedekle aynı olabilir, ama kabul edilmez.
- **Arda'nın onayladığı ayrı uygulama hesabı manifestte yok.** Bu hesap eklenince yeni araç yedeği reddetti; fark yalnızca üç satır: rol, `CONNECT` yetkisi ve üyelik. Gerçek hedef kurulmadan önce manifest güncellenmeli, sonra #113'teki ve bu araçtaki sabit özetler yeni bir incelemeyle yenilenmelidir.

**Kanıt:** Barış'ın makinesinde `sis-closeout-evidence-20261225/restore-check-5d9f7dd` (depoda değil; dump, parola veya token içermez).

**Sınırlar:**

- Denetim şemayı ve yetkileri kapsar, verinin doğruluğunu değil. Satırlar yalnızca yedeğin kendi kaydıyla karşılaştırılır; dump ve kayıtlar birlikte, tutarlı biçimde değiştirilmişse veri farkı yakalanmaz. Bunun için makine dışı kopya veya imzalı özet gerekir. Kabul için E3/E5 kimlik kanıtı ayrıca gerekir.
- Windows'ta (Git Bash) yalnızca kaynak dosyalarının denetimi denendi; geri yükleme denenmedi.
- v2 fingerprint geri yüklenen veritabanını reddeder; Arda'nın kararına göre bu değişmeyecek.
- Araç migration kilidini almaz. Event trigger dump'ın son maddesi olduğu için yükleme kilitsiz tamamlanır. Bu yüzden backend, yükleme bitmeden bu veritabanına bağlanmamalıdır (bölüm 4).
- Nesnelerin birden çok sahibi varsa yeni sunucudaki yedek kullanıcısının adı aynı olmalıdır. Değilse yükleme geri alınır.
- `ALTER DATABASE … SET` ayarları taşınmaz. Varsa araç farkı gösterir ve durur.

**Yapılmadı:** Gerçek kaynak ve gerçek hesapla deneme.

**Kanıt:** Barış'ın makinesinde `sis-s414-evidence/v7-20261224` (depoda değil, dump içermez).

## 10. RTO kanıtı, 25 Aralık 2026

**Hedef:** 4 saat. **Sonuç:** Teknik adımlar 13–33 saniye sürdü. Operasyonel RTO **henüz kanıtlanmadı**.

**26 Aralık düzeltmesi:** Bu bölümdeki ve bölüm 9 ile 11'deki süreler WSL saatiyle ölçüldü. Bu makinede WSL saati Windows'a göre yaklaşık %8 yavaş ilerliyor ve ara sıra 2–3 saniye atlayarak düzeliyor; süreler birkaç saniye sapmış olabilir. Hedefe göre sonuç değişmez. Güncel araç ve [#117](https://github.com/mert494/student-information-system/pull/117) kaynağıyla, Windows saatiyle yapılan ölçüm ayrı belgede: [backup/restore kanıtı](S4-14_Restore_Evidence.md).

Teknik ölçüm ile operasyonel kabul ayrı tutulur; biri diğerinin yerine geçmez:

| Hedef | Teknik ölçüm (izole, sentetik veri) | Operasyonel kabul |
| --- | --- | --- |
| RTO ≤ 4 saat | Geri yükleme aracı 3,5–20,8 sn; boş sunucudan doğrulanmış servise 13,4–33,1 sn | **Yok.** Gerçek ortamda, fark etme ve karar süresini de içeren bir tatbikat gerekir |
| RPO ≤ 24 saat (bölüm 11) | Kısaltılmış aralıkta kayıp 16,0 sn; bir yedek eksikken 28,3 sn | **Yok.** Zamanlanmış yedeğin en az 7 günlük kaydı gerekir |

Aracın yazdığı `seconds=` yalnızca o komutun süresidir, RTO değildir.

Ölçümler `597b641` sürümündeki araçla, yani manifest denetimi eklenmeden önce yapıldı; denetim küçük veriyle yaklaşık 0,7 sn ekliyor, büyük veriyle yeniden ölçülmedi. Uygulama, [hosted Playwright belgesinin](S4-06_Hosted_Runner_Evaluation.md) 8. bölümündeki birleşik kaynaktan derlendi. Veri sentetik, V1–V7 şeması. Her turda **yeni ve boş bir PostgreSQL sunucusu** açıldı, roller kuruldu, yedek yüklendi, uygulama yeni JWT anahtarıyla başlatıldı ve kontroller yapıldı.

| Veri | Veritabanı | Yedek dosyası | Yedek alma | Geri yükleme aracı | Boş sunucudan doğrulanmış servise |
| --- | --- | --- | --- | --- | --- |
| 200 öğrenci, 1.000 not (3 tur) | 11 MB | 0,13 MB | 1,3–1,5 sn | 3,5–3,8 sn | 13,4–14,0 sn |
| 10.000 öğrenci, 100.000 not (3 tur) | 103 MB | 6,6 MB | 3,9–6,8 sn | 7,1–8,0 sn | 17,3–21,0 sn |
| 50.000 öğrenci, 500.000 not, 1,5 milyon audit kaydı (2 tur) | 477 MB | 35 MB | 14,8–15,0 sn | 20,7–20,8 sn | 31,0–33,1 sn |

**Süreye dahil olmayanlar:** kesintinin fark edilmesi, karar, yedeğin makine dışından getirilmesi, yeni makine ve imajların hazırlanması. 4 saatin büyük bölümü bu adımlara kalıyor; süreleri ancak gerçek ortamdaki bir tatbikatla ölçülebilir.

### Tutarlılık

Karşılaştırma, araçtan bağımsız ayrı bir sorguyla yapıldı. Sekiz turda da aynı sonuç çıktı:

| Konu | Kaynak | Geri yüklenen |
| --- | --- | --- |
| Tablo içeriği (satır sayısı ve hash) | 13 tablo | Aynı¹ |
| Sahipsiz kayıt (yabancı anahtarlar) | 12 kontrol | Hepsi 0 |
| Kısıtlar | 122 | 107'si aynı, 15'i bilinen `CHECK` metni (bölüm 9) |
| Sütun ve indeks | 76 ve 25 | Aynı |
| Trigger, event trigger, fonksiyon | 1, 1, 2 | Aynı |
| Sahipler ve yetkiler (ACL) | 27 ve 264 | Aynı |
| Roller ve üyelikler | 6 ve 3 | Aynı |
| Kimlik sayaçları | 11 | Aynı¹ |
| Servis | — | `/health` 200, kimliksiz istek 401, eski token 401, giriş 200, öğrencinin yayımlanmış notları öncekiyle aynı |

¹ Tek fark, kontrol için yapılan girişin eklediği oturum kaydıdır.

100 MB'lık turun veritabanı #110'un değiştirilmemiş koduyla (`9d8658b`) da denetlendi: 25 `CHECK`'in 25'i eşdeğer, 15'inin metni farklı. Bu deneme elle yapıldı; denetim o günden sonra araca bağlandı (bölüm 9).

**Bulunan sınır:** Araç bir tablonun içerik hash'ini tek parça metin üzerinden hesaplıyor. Bir tablonun metni 1 GiB'ı geçerse yedek hata koduyla durur ve geçerli bir yedek oluşmaz. En büyük denememizde en büyük tablo yaklaşık 150 MB'tı (1,5 milyon audit kaydı). Bugün için engel değil; veri çok büyürse araç değiştirilmelidir.

## 11. RPO kanıtı, 25 Aralık 2026

**Hedef:** 24 saat. **Sonuç:** Yöntem doğru çalışıyor. Operasyonel RPO **kanıtlanmadı**, çünkü zamanlanmış yedek hiç çalıştırılmadı.

Aralık kısaltılarak denendi: saniyede yaklaşık 17 kayıt eklenirken 15 saniyede bir yedek alındı, sonra veritabanı aniden öldürüldü.

| Durum | Ölçülen kayıp | Üst sınır |
| --- | --- | --- |
| Son yedek kullanıldı | 16,0 sn | 16,4 sn (bir aralık ve yedek süresi) |
| Son yedek yok, bir önceki kullanıldı | 28,3 sn | 31,9 sn (iki aralık ve yedek süresi) |

**12 saatlik plana uygulanışı:**

- Her yedek zamanında alınırsa kayıp en fazla 12 saat ve yedek süresidir. Hedef tutar.
- **Bir yedek kaçarsa** kayıp 24 saati yedek süresi kadar aşabilir. Kaçan yedek bu yüzden sıradaki saat beklenmeden elle alınmalıdır.

`age` komutu bu kuralı destekliyor:

| Son yedek | Komutun sonucu |
| --- | --- |
| 11,9 saatlik | Geçti |
| 12,1 ve 23,9 saatlik | Uyarı: hemen yedek al |
| 24,1 saatlik | Hata: RPO aşıldı |
| En yenisi bozuk, önceki 13 saatlik | Bozuk olanı atladı, uyarı verdi |
| En yenisi bozuk, önceki 25 saatlik | Hata |

## 12. 12 saatlik işletme planı

**Durum: plan. Başlatılmadı.** Gerçek bir hedef ve B-K2, B-K4 kararları gerekiyor.

| Konu | Öneri | Durum |
| --- | --- | --- |
| Aralık | 12 saat | PO'ya uygun |
| Saatler | Her gün 02:00 ve 14:00 (Türkiye saati) | Öneri |
| Sorumlu | Barış; yedek kişi [TODO] | Öneri |
| Yöntem | `backup`, `verify`, ikinci kopya, `age` (runbook bölüm 5) | Komutlar denendi; ikinci kopya denenmedi |
| Zamanlayıcı | WSL içinde kurulmaz; WSL boşta kapanınca saat kaçar | B-K4 açık |
| Kaçan veya başarısız yedek | 2 saat içinde elle tekrar; olmazsa Mert'e haber | Öneri |
| İkinci kopya | Makine dışında, şifreli | B-K2 açık |
| Saklama | 7 gün, 14 yedek. Araç yedek silmez; silme elle ve onayla | Öneri |
| Tatbikat | Ayda bir ve her yeni migration'dan önce geri yükleme | Öneri |

**Planlanan ve kanıtlanan:**

| Konu | Plan | Kanıt |
| --- | --- | --- |
| Yedek alma ve doğrulama | Var | Var (izole) |
| Geri yükleme ve tutarlılık | Var | Var (izole) |
| 12 saatte bir düzenli yedek | Var | **Yok** |
| Makine dışı kopyadan geri dönüş | Var | **Yok** |
| Gerçek kesintide RTO | Var | **Yok** |

RPO'nun işletmede sağlandığını göstermek için en az 7 gün kesintisiz kayıt öneriyorum. Kayıt, her yedekten sonra doldurulur:

| Planlanan saat | Başlangıç (UTC) | Bitiş (UTC) | Yedek klasörü | `verify` | İkinci kopya | `age` | Not |
| --- | --- | --- | --- | --- | --- | --- | --- |
| | | | | | | | |

## 13. PO'nun istediği kanıtlar

Zaman damgaları, geri yükleme süresi, veri bütünlüğü, okunabilirlik, ortam ve commit tek belgede: [backup/restore kanıtı](S4-14_Restore_Evidence.md), 26 Aralık 2026. Düzenli yedek kaydı, makine dışı kopya ve gerçek kesinti tatbikatı **yok**.

**Kanıt, bölüm 10 ve 11:** Barış'ın makinesinde `sis-ops-evidence-20261225` (depoda değil; dump, parola ve token içermez).
