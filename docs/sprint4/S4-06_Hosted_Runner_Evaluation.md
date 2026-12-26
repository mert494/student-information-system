# Sprint 4: Hosted Playwright hazırlığı

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026, 26 Aralık'ta güncellendi
**Durum:** Workflow Draft [#118](https://github.com/mert494/student-information-system/pull/118)'de (`43e89ef`), kaynağı [#117](https://github.com/mert494/student-information-system/pull/117) (`84f42c6`). Tam altı Grade ve iki anonim senaryo zorunlu; yerel provada 6/6 ve 2/2 geçti. **Hosted koşu: NOT RUN.** `ci.yml` değiştirilmedi. Arda 26 Aralık'ta bu HEAD için [değişiklik istedi](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099818406) (bölüm 6)
**Kaynak:** [#95](https://github.com/mert494/student-information-system/pull/95) (#81'in yerine geçti), [#98](https://github.com/mert494/student-information-system/pull/98), [#105](https://github.com/mert494/student-information-system/pull/105), [#109](https://github.com/mert494/student-information-system/pull/109), [#115](https://github.com/mert494/student-information-system/pull/115), [#116](https://github.com/mert494/student-information-system/pull/116) ve [#117](https://github.com/mert494/student-information-system/pull/117)
**İlgili Issue:** [#64](https://github.com/mert494/student-information-system/issues/64)

Arda #95'i (yalnızca sentetik araç) ve #98'i (iki anonim senaryo) kendi SHA'larında onayladı. 25 Aralık'ta workflow'un güvenlik yapısını `b7ed97e` için [şartlı onayladı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) (bölüm 6). Çalıştırmayı ve nihai ürün koşusunu onaylamadı. O günden beri değişenler bölüm 6'da.

## 1. Sonuç

GitHub'ın `ubuntu-24.04` runner'ı uygun görünüyor; bilinen bir engel bulmadım. Tarayıcı her koşuda kurulur, cache kullanılmaz ve koşu `ci.yml`'den **ayrı** bir workflow'dadır. Uygunluk ancak hosted koşuyla kanıtlanır.

## 2. Runner uyumluluğu

| Konu | Gereken | Hosted runner'da | Değerlendirme |
| --- | --- | --- | --- |
| İşletim sistemi | Playwright 1.66.0'ın desteklediği bir Linux | `ubuntu-24.04`, mevcut CI'daki tüm job'lar bunu kullanıyor | Uygun; Playwright'ın bağımlılık listesinde `ubuntu24.04-x64` var |
| Node.js | `>=24.13.1 <25` | `develop` koşusunda `node-version: '24'` → 24.22.3 | Uygun |
| Tarayıcı | Chromium headless shell 1259 (160.0.8195.19) | Hazır Chrome ve Chromium 158 | Hazır tarayıcı **kullanılmaz**; sürümü farklı. Playwright kendi sürümünü kurar |
| Sistem kütüphaneleri | 21 paket | `sudo apt-get` kullanılabiliyor (PostgreSQL job'ları kullanıyor) | `--with-deps` ile kurulur |
| Süre sınırı | Playwright `globalTimeout` 90 sn | Job sınırı ayrıca verilir | Job sınırı daha uzun olmalı; yoksa rapor yazılmadan kesilir |

## 3. Tarayıcı kurulumu ve cache

`frontend` klasöründe, `npm ci` sonrasında:

```bash
npx --no-install playwright install --with-deps --only-shell chromium
```

`--no-install`, `package-lock.json`'daki sürümden başka bir Playwright'ın indirilmesini engeller.

**Tarayıcı cache'i önermiyorum.** Playwright'ın kendi belgesi de önermiyor: cache'i geri yüklemek yaklaşık indirme kadar sürüyor ve Linux sistem paketleri cache'lenemiyor. npm cache'i mevcut yöntemle kalır. Pilotta kurulum beklenenden uzun sürerse karar yeniden ele alınır; o durumda anahtar işletim sistemi ve Playwright sürümünü içermelidir.

**Dikkat:** #95 belgesindeki Windows komutları tarayıcıyı `_local/s4-06/browsers` altına kuruyor. CI'da `PLAYWRIGHT_BROWSERS_PATH` ayarlanmamalı; yoksa tarayıcı dosyaları da artifact'e girer.

## 4. Tekrarlanabilirlik

| Sabit | Sabit değil |
| --- | --- |
| Playwright 1.66.0 ve bağımlılıkları (`package-lock.json`) | Runner imajı; GitHub düzenli güncelliyor (son `develop` koşusunda `20261129.29.1`) |
| Tarayıcı revizyonu (Playwright sürümüne bağlı) | apt paketlerinin sürümü |
| Action'lar (tam commit SHA) | Node 24'ün yama sürümü |
| 1 worker, 0 retry, `forbidOnly` | |

Bu düzey pilot için yeterli. Sabit olmayan değerler loga yazılır. Daha sıkısı gerekirse resmî `mcr.microsoft.com/playwright:v1.66.0-noble` imajı digest ile kullanılabilir; içindeki Node sürümü #95'in aralığına uyuyor mu doğrulanmadı.

**Run ID:** Test araçları var olan kanıt klasörünü reddeder. `github.run_id` ile `github.run_attempt` birlikte kullanılırsa "Re-run" da yeni bir klasör alır.

## 5. Artifact

| Konu | Uygulanan |
| --- | --- |
| İçerik | Senaryo sonuçları (`junit.xml`, `execution.json`), INACTIVE kanıtı (`inactive-proof.json`), kaynak dosya hash'leri (`source.json`), koşudan seçilmiş alanlar (`run-facts.json`: SHA, JAR özeti, imaj digest'i, kayıt sayıları) ve `SHA256SUMS` |
| İçermediği | Backend ve frontend logları, `run.json`, `results.json`, ekran görüntüsü, video, trace ve hata sayfası içeriği. Yani JDBC adresi, port, container ID ve sunucu yolları yayımlanmaz |
| Ad ve süre | `product-e2e-<run_id>-<run_attempt>`, 30 gün |
| Gizli bilgi | Depo herkese açık. Seçilen dosyalarda JWT, Argon2 hash'i, Bearer başlığı, parola benzeri bir değer veya forma yazılan parola bulunursa **hiçbir dosya yüklenmez** ve job başarısız olur |
| Kayıt dosyası | Ürün testlerinin klasöründe trace, video veya ekran görüntüsü bulunursa yine hiçbir dosya yüklenmez ve job başarısız olur |

Parolalar ve JWT anahtarı her koşuda rastgele üretilir ve yalnızca o koşunun geçici veritabanında geçerlidir. Tarama ek bir önlemdir; her tür gizli bilgiyi bulacağı garanti değildir. Asıl koruma, yalnızca adı önceden belli dosyaların seçilmesidir.

**25 Aralık'ta kapatılan açık:** Başarısız bir Playwright adımı, forma yazılan değeri `results.json` ve `junit.xml` içine `fill("…")` olarak yazıyor. Eski tarama bunu görmüyordu; rastgele bir değerle denendi, yeni tarama yüklemeyi durduruyor. Aynı satır job loguna da düşüyordu. Ürün testlerinin çıktısı artık aynı desenlerle süzülüyor: rastgele bir değer ham logda görünüyor, süzülmüş logda `[hidden]` oluyor. Süzgeç başarısız testi gizlemez, adım yine başarısız olur.

**Bu daraltmanın bedeli:** `run.json` ve `results.json` artifact'te olmadığı için `verify_playwright_evidence.py` indirilen dosyalarla yeniden çalıştırılamaz. Doğrulayıcı koşunun içinde çalışır, sonucu job özetindedir. Başarısız bir testte `junit.xml`, herkese açık test dosyasının runner'daki yolunu ve ilgili kod satırlarını içerir.

### Trace

**Öneri: kabul koşusunda trace kapalı kalsın.** Ürün testlerinin ayarı (#98, #105) zaten böyle. Sentetik testin ayarı (#95) hata olunca trace saklıyor; workflow onu da `--trace off` ile kapatıyor. Nedenini ölçtüm: aynı beş senaryo yerelde trace açık çalıştırıldığında 5 trace dosyası (toplam 2,4 MB) **82 oturum token'ı ve yazılan parolaları** açık metin olarak içeriyordu. Bu dosyalar herkese açık bir depoya yüklenemez.

| Durum | Yapılacak |
| --- | --- |
| Kabul koşusu | Trace yok. Kanıt: yukarıdaki artifact ve job özeti |
| Senaryo hosted'da başarısız, yerelde geçiyor | Ayrı bir teşhis koşusu. Sonucu kabul kanıtı sayılmaz |
| Teşhis koşusunun trace'i | Yalnızca şifreli yüklenir, en fazla 3 gün saklanır. Özel anahtar GitHub'a konmaz |

Şifreleme yerelde `openssl cms` ile denendi: dosya geri açıldığında birebir aynı, şifreli hâlinde token görünmüyor. Bu yol workflow'a **eklenmedi**; teşhis koşusu gerekirse Mert ve Arda karar verir (P5).

## 6. Workflow

Draft PR: [#118](https://github.com/mert494/student-information-system/pull/118), branch `ci/64-hosted-product-e2e`, taban `develop`, HEAD `43e89ef5337dbc8a6550db83b4a6cd04c6b8ecdb`.

| Dosya | Görevi |
| --- | --- |
| `.github/workflows/product-e2e.yml` | Sabit bir commit'i derler ve üç test grubunu çalıştırır |
| `scripts/hosted_e2e_evidence.py` | Kanıtı o SHA'ya bağlar, dosyaları tarar ve seçer |
| `scripts/tests/test_hosted_e2e_evidence.py` | Bu betiğin 11 testi; mevcut `CI result` job'ında çalışır |

- **Kaynak:** `SOURCE_SHA`, #117'nin tam SHA'sı: `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8`.
- **Başlatma:** Yalnızca PR'a `run-product-e2e` etiketi eklenince. PR açmak, güncellemek veya commit göndermek koşu başlatmaz. Etiket depoda henüz yok; çalıştırma onayından sonra oluşturulur.
- **Ürün kodu kopyalanmaz.** Workflow, birleşik kaynağı kendi SHA'sından alır; kanıt da o SHA'yı taşır.
- **Yeni doğrulayıcı yazılmadı.** Ürün sonuçlarını #98 ve #105'teki `verify_playwright_evidence.py` değerlendirir.
- **Sıra:** backend derlemesi ve testleri, tip kontrolleri, sentetik test ve olumsuz kontrolü, anonim senaryolar, Grade senaryoları. Bir grup başarısız olsa da diğerleri çalışır.
- **Senaryo sayısı sabittir:** 6 Grade, 2 anonim. Senaryoları kaynaktaki iki liste belirler; `hosted_e2e_evidence.py` sayıları ayrıca denetler. Eksik, yinelenen veya fazladan senaryo Grade ya da anonim satırını FAIL yapar.
- **Altıncı senaryo zorunlu.** Kaynağın listesinde [#115](https://github.com/mert494/student-information-system/pull/115)'teki INACTIVE senaryosu tam adıyla yoksa veya koşu `inactive-proof.json` bırakmadıysa, diğer beşi geçse bile Grade satırı FAIL olur. Senaryonun adı değişirse `REQUIRED_CASE` da değişmelidir.
- **Yetki:** `contents: read`. Secret kullanmaz, deployment yapmaz, `CI result` kapısına bağlı değildir.

**Arda'nın [şartları](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763)**, workflow ile karşılaştırıldı. Onay `b7ed97e` içindi; sonra üç şey değişti: kaynak SHA'sı, etiketle başlatma ve sabit senaryo sayıları. Arda yeni HEAD'i 26 Aralık'ta inceledi ve [değişiklik istedi](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099818406). Koşu başlatılmadı, etiket oluşturulmadı:

| İstenen | Neden | Kim |
| --- | --- | --- |
| Yalnızca bir kez çalışma garantisi | Etiket kaldırılıp yeniden eklenirse ikinci koşu başlar; `concurrency` bunu önlemez | Mert öneri hazırlıyor, Arda karar verecek |
| Ham test çıktısı loga yazılmamalı | Süzgeç yalnızca bilinen kalıpları yakalar; kısa veya farklı bir değer geçebilir | Mert yama hazırlıyor |
| Yalnızca bütün gruplar geçerse artifact yüklenmeli | Bugün bir grup başarısız olsa da dosyalar yüklenebiliyor | Mert yama hazırlıyor |
| Bu üç durum için testler | Düzeltmelerin kanıtı | Mert, Barış |

Mert yamayı [göndereceğini](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099932333) yazdı; aynı iş ayrıca yapılmadı. Aşağıdaki tablo `43e89ef`'i anlatır; log süzme ve artifact satırları Arda'ya göre yeterli değildir.

| Şart | Workflow'daki karşılığı |
| --- | --- |
| Yalnızca okuma yetkisi; secret, OIDC, deployment yok | `permissions: contents: read`, hiçbiri kullanılmıyor |
| Action'lar tam SHA; kaynak tek ve temiz bir SHA | İki checkout'ta da `persist-credentials: false`; HEAD ve `git status` kontrol ediliyor |
| Onaylı SHA olmadan çalışmaz | `SOURCE_SHA` Mert'in verdiği `84f42c6`; koşu ayrıca onay etiketi ister |
| 6 Grade, 2 anonim, sentetik olumlu ve olumsuz kontrol; retry ve atlama yok | Var; doğrulayıcı reddediyor |
| Rapor koşuya, çağrıya, HEAD'e ve kaynak özetine bağlı | `verify_playwright_evidence.py` kontrol ediyor |
| Yalnızca izin listesindeki dosyalar; tarama hatası hepsini durdurur | `PUBLISHED`, `RUN_FACTS` ve `safe` çıktısı |
| Test çıktısı loga düşmeden süzülür | Ürün testleri `--redact` ile süzülüyor. Sentetik test süzülmüyor; forma değer yazmıyor ve giriş yapmıyor |
| Süreli artifact | 30 gün |

Başarılı bir hosted koşu yalnızca test kanıtıdır; E3/E5 kaydı, merge, deployment veya PO kabulü sayılmaz.

## 7. Yerel prova, 25 Aralık 2026

Workflow dosyasındaki komutlar dosyadan okunup WSL'de sırayla çalıştırıldı (Ubuntu 24.04, JDK 21, Node 24.24.0, Playwright 1.66.0, PostgreSQL 18.7). Workflow commit'i: `ec60fe42839d7dd28424fff9fa5bfea134f49986`.

| Deneme | Sonuç |
| --- | --- |
| Birleşik kaynak (bölüm 8) | Geçti: sentetik 1/1, olumsuz kontrol beklendiği gibi başarısız, anonim 2/2, Grade 5/5. Toplam yaklaşık 85 sn |
| Aynı kaynak, #104 olmadan | Job başarısız: Grade 1/5, anonim 2/2. Ahmet'in eksik arayüzle yaptığı [olumsuz kontrolde](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359) de 4 senaryo başarısızdı |
| `SOURCE_SHA` seçilmemiş | Job ilk adımda durdu |
| Aynı kaynağın backend testleri | 655 unit, 5 HTTP, 7 sözleşme, 1 koruma testi geçti |

**Gerçek adayla prova, 25 Aralık akşamı.** Workflow'un güncel hâli (`b7ed97eb77a865540d706f2914c6b6aae70f8921`) üç kaynakla denendi:

| Kaynak | Sonuç |
| --- | --- |
| Aday, [#116](https://github.com/mert494/student-information-system/pull/116) (`56f9962e559c8c95a7568913f8fc4066e2da7c54`) | Job **PASS**: sentetik 1/1, anonim 2/2, Grade **6/6**; 113 sn |
| Beş senaryolu önceki taban (`92d141436ad5a398fd3dc1ac18092848468986a7`) | 5/5 geçti, job **FAIL**: altıncı senaryo yok (beklenen) |
| Aday, INACTIVE kuralı yalnızca yerelde çıkarılmış | Job **FAIL**: altıncı senaryoda 403 yerine 201 (beklenen) |

Üç koşuda da trace ve video oluşmadı. Adayın altıncı senaryosunda dört işlem (oluşturma, güncelleme, yayımlama, yeniden yayımlama) 403 aldı; not ve audit kayıtlarının özeti değişmedi. Bu bir yerel koşudur; hosted kanıt ve bağımsız QA yerine geçmez.

**#117 ile son prova, 25 Aralık gecesi.** `43e89ef`'teki workflow dosyası, `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8` kaynağıyla:

| Kaynak | Sonuç |
| --- | --- |
| `84f42c6` | Job **PASS**: sentetik 1/1, olumsuz kontrol beklendiği gibi başarısız, anonim 2/2, Grade **6/6**; 92 sn |
| `84f42c6`, INACTIVE kuralı yalnızca yerelde çıkarılmış | Job **FAIL** (beklenen); 89 sn |

Trace ve video oluşmadı. Artifact 11 dosya, 81 KB; içinde sunucu logu, JDBC adresi, port, token veya parola yok. Etiketle başlatma yerelde denenemez; PR açılınca hosted koşu başlamadığı GitHub'da görüldü.

**Bağımsız QA:** Ahmet aynı kaynakta, kendi makinesinde ve kendi yerel uyarlamasıyla altı Grade senaryosunu iki kez, anonim senaryoları bir kez [geçirdi](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909). Bu da hosted kanıt değildir.

### Kaynak ihtiyacı

Aynı workflow, hosted runner'a benzemesi için 4 CPU ile sınırlanarak tekrarlandı. Sonuç yine geçti.

| Konu | Ölçülen | Hosted runner (herkese açık depo) |
| --- | --- | --- |
| Süre | 102 sn: derleme 44, bağımlılıklar 6, sentetik 9, anonim 15, Grade 22 | Job sınırı 30 dk |
| Ek bellek | En çok yaklaşık 1,1 GB | 16 GB |
| Disk | Yaklaşık 750 MB ve PostgreSQL imajı | 14 GB |
| Artifact | Yaklaşık 80 KB | 30 gün |
| Ücret | — | Standart runner'lar herkese açık depolarda [ücretsiz](https://docs.github.com/en/actions/reference/runners/github-hosted-runners) |

Yerelde Maven ve npm cache'i doluydu; ilk hosted koşu indirmeler yüzünden daha uzun sürer.

**Provanın göstermediği:** GitHub'ın checkout, setup, cache ve artifact adımları; `--with-deps` ile sistem paketlerinin kurulması; indirme hızı. Bunlar yerel karşılıklarla değiştirildi. Yerel sonuç, hosted koşunun yerine geçmez.

## 8. Nihai kaynak hazır olunca

**Güncel aday:** Mert birleşik kaynağı 25 Aralık'ta [#116](https://github.com/mert494/student-information-system/pull/116) olarak yayımladı (`codex/s4-inactive-system-review-20261225`, `56f9962`), ardından [#117](https://github.com/mert494/student-information-system/pull/117)'yi (`84f42c6`) nihai birleşik aday olarak bildirdi. #117, #83'ün Compose ve imaj dosyalarını ve `*.ts` düzeltmesini de taşır. [Arda](https://github.com/mert494/student-information-system/pull/117#issuecomment-8073592077) ve [Ahmet](https://github.com/mert494/student-information-system/pull/117#pullrequestreview-6510253909) kendi kapsamlarında onayladı; Draft'tır. INACTIVE kuralı ([#111](https://github.com/mert494/student-information-system/pull/111)) ve altıncı senaryo ([#115](https://github.com/mert494/student-information-system/pull/115)) bu adayda var.

Önceki provalarda şu sürümler yalnızca yerelde birleştirilmişti:

| PR | SHA | Getirdiği |
| --- | --- | --- |
| [#109](https://github.com/mert494/student-information-system/pull/109) | `23b269035dbb7c16035c158caae47d591ae8d642` | Test araçları; #95, #98 ve #105'i içerir |
| [#108](https://github.com/mert494/student-information-system/pull/108) | `e2bca3534982fe9ae0ca8f3dafed7499d612bca1` | Backend; #94 ile #101 ve #103'ün içeriği |
| [#107](https://github.com/mert494/student-information-system/pull/107) | `4a87556b62a099851c550702af894275c91cdef6` | F94-8 düzeltmesi |
| [#104](https://github.com/mert494/student-information-system/pull/104) | `5d33f53a1d1247fdfec4a19ec3dff709dfdcefe5` | Arayüz |
| [#110](https://github.com/mert494/student-information-system/pull/110) | `9d8658bde41cb20f6c8ba2a5bae5835c028d3777` | Geri yükleme kontrolü (yalnızca test) |

**Tek çakışma:** `frontend/src/api/gradeContract.ts` hem #94'te hem #104'te ekleniyor. #104'ün sürümü aynı alanları içeriyor ve `GradeStatus` tipini ekliyor; provada o kullanıldı.

**Nihai SHA'dan önce kapanması gerekenler (ikisi de kapandı):**

- **#110:** Arda [değişiklik istedi](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275). Düzeltmeyi [#113](https://github.com/mert494/student-information-system/pull/113)'te Arda ve Ahmet onayladı. Aday kaynakta yer almıyor, Playwright sonucunu etkilemez.
- **INACTIVE ders:** PO, INACTIVE CourseOffering'de not işlemlerinin 403 ile reddedilmesine [karar verdi](https://github.com/mert494/student-information-system/pull/104#issuecomment-8046447965). Ahmet #108'de denediğinde [beş davranıştan dördü başarısızdı](https://github.com/mert494/student-information-system/pull/108#issuecomment-8047759948). Kural artık [#111](https://github.com/mert494/student-information-system/pull/111)'de; Arda ve Ahmet onayladı, #117 içeriyor.

Sıradaki adımlar:

1. Arda #118'in yeni HEAD'ini değerlendirir; Mert çalıştırma onayını verir.
2. `run-product-e2e` etiketi oluşturulur ve PR'a eklenir; koşu bununla başlar. Etiketi yeniden eklemek yeni bir koşu başlatır.
3. Koşu biter; job özeti ve artifact Ahmet'e verilir.
4. Kaynak değişirse SHA güncellenir ve koşu tekrarlanır. Eski sonuç yeni SHA'ya taşınmaz.

**Kabul ölçütleri:** dört grup beklenen sonucu verir, retry 0; kanıttaki SHA nihai SHA ile aynıdır; "Re-run" yeni bir artifact üretir; mevcut CI job'larının sonucu değişmez; süre kaydedilir.

**Bilinen riskler:** İlk koşuda Maven cache'i boştur; Maven Central veya Docker Hub sınır koyarsa kurulum adımı başarısız olabilir. Bu bir test sonucu değildir, job yeniden çalıştırılır. Anonim test aracı container'ını durdurur ama silmez (F98-1); hosted makine koşudan sonra silindiği için etkisi yoktur.

## 9. F105-2'nin kapanması için gereken kanıt

[F105-2](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359): normal CI yeşil, ama tarayıcı senaryolarını çalıştırmıyor. Kapanması için hepsi gerekir:

| No | Kanıt | Nerede görülür? | Bugün |
| --- | --- | --- | --- |
| 1 | Koşu GitHub runner'ında, nihai birleşik SHA ile yapıldı | Koşu bağlantısı, "clean pinned checkout" adımı | Yok |
| 2 | Altı Grade senaryosu geçti; atlanan ve tekrar denenen yok | JUnit, `execution.json`, `inactive-proof.json`; job özetindeki `verify_playwright_evidence.py` sonucu | Yalnızca yerel |
| 3 | Gerçek PostgreSQL 18.7, backend ve Chromium kullanıldı | `run-facts.json` ve sürüm adımı | Yalnızca yerel |
| 4 | Olumsuz kontrol beklendiği gibi başarısız oldu | `negative-control` satırı | Yalnızca yerel |
| 5 | Artifact indirildi, `SHA256SUMS` tuttu, gizli bilgi bulunmadı | Artifact ve kontrol kaydı | Yok |
| 6 | Ahmet artifact'i bağımsız kontrol etti ve bulguyu kapattı | #105 | Yok |

Yerel koşu, `CI result` veya eski bir SHA'nın sonucu bu kanıtın yerine geçmez.

### Altı senaryo

| Senaryo (`grade-product.spec.ts`) | Gösterdiği |
| --- | --- |
| Not oluşturma, güncelleme, yayımlama, düzeltme, yeniden yayımlama | Düzeltme yayımlanana kadar öğrenci eski notu görür |
| 409, eski sürümle güncelleme | Ekran kilitlenir, yeniden yüklemeyle açılır |
| 428, sürüm bilgisi olmadan güncelleme | Ekran kilitlenir, istek kendiliğinden tekrarlanmaz |
| Başka eğitmen ve başka öğrenci | İstek reddedilir, not görünmez |
| ADMIN | Menü, doğrudan adres, okuma ve yazma reddedilir |
| INACTIVE ders (#115) | Dört not işlemi 403 alır, not ve audit kayıtları değişmez, yayımlanmış not öğrenciye görünür kalır |

**Eksik:** PO her senaryo için test kimliği ve FR-06/FR-07 eşlemesi [istiyor](https://github.com/mert494/student-information-system/pull/104#issuecomment-8046447965). Kodda kimlik yok; kimlikleri Ahmet ve Mert belirlemeli.

Altıncı senaryoyu Arda [istedi](https://github.com/mert494/student-information-system/pull/105#issuecomment-8048395251); [#115](https://github.com/mert494/student-information-system/pull/115)'te eklendi; Arda ve Ahmet onayladı.

### Sonucun raporlanması

Hosted ürün testi, normal CI'dan ayrı bir satırda yazılır: SHA, koşu bağlantısı, senaryo sayısı, sonuç, artifact adı. 12 CI job'ının yeşil olması bu satırı doldurmaz. Güncel satır: [operasyon durumu](S4_Operational_Status.md).

## 10. Bekleyen kararlar

| No | Karar | Kim |
| --- | --- | --- |
| P1 | Nihai birleşik kaynağın SHA'sı: **verildi**, `84f42c6` ([#117](https://github.com/mert494/student-information-system/pull/117)). Mert tek pilot koşuyu, Arda'nın #118 onayı şartıyla onayladı (26 Aralık, mesaj). Şart henüz sağlanmadı | Mert |
| P2 | Workflow yapılandırması: [onaylandı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763), `b7ed97e`. Yeni HEAD `43e89ef` için [değişiklik istendi](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099818406). Tarayıcı cache'i kararda ayrıca geçmiyor | Arda |
| P3 | Pilot sonrası job'ın kalıcı veya zorunlu olması | Mert, Arda |
| P4 | Raporların bağımsız doğrulanması | Ahmet |
| P5 | Teşhis koşusunda şifreli trace kullanılması | Mert, Arda |

Pilot için ayrı Draft PR'a Mert 23 Aralık'ta izin verdi (mesaj; GitHub kaydı [TODO]).

## Kaynaklar

- [Playwright 1.66.0 CI belgesi](https://github.com/microsoft/playwright/blob/v1.66.0/docs/src/ci.md)
- [Playwright 1.66.0 tarayıcı sürümleri](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/browsers.json)
- [Playwright 1.66.0 sistem bağımlılıkları](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/src/server/registry/nativeDeps.ts)
- [GitHub Ubuntu 24.04 runner içeriği](https://github.com/actions/runner-images/blob/main/images/ubuntu/Ubuntu2404-Readme.md)
- [`develop` CI koşusu 50857024573](https://github.com/mert494/student-information-system/actions/runs/50857024573)
