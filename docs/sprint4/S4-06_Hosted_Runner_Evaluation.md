# Sprint 4: Hosted Playwright hazırlığı

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026, 25 Aralık'ta güncellendi
**Durum:** Workflow hazır ve adımları yerelde prova edildi. **Hosted koşu: NOT RUN.** `ci.yml` değiştirilmedi. Eksik olan: nihai birleşik kaynağın SHA'sı
**Kaynak:** [#95](https://github.com/mert494/student-information-system/pull/95) (#81'in yerine geçti), [#98](https://github.com/mert494/student-information-system/pull/98), [#105](https://github.com/mert494/student-information-system/pull/105) ve [#109](https://github.com/mert494/student-information-system/pull/109)
**İlgili Issue:** [#64](https://github.com/mert494/student-information-system/issues/64)

Arda #95'i (yalnızca sentetik araç) ve #98'i (iki anonim senaryo) kendi SHA'larında onayladı. Hosted CI entegrasyonunu ve nihai ürün koşusunu henüz onaylamadı.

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
| İçerik | JUnit ve JSON raporları, koşu kaydı, kaynak dosya hash'leri, backend ve frontend logları, `SHA256SUMS` |
| İçermediği | Ekran görüntüsü, video, trace ve hata sayfası içeriği |
| Ad ve süre | `product-e2e-<run_id>-<run_attempt>`, 30 gün |
| Gizli veri | Depo herkese açık. Seçilen dosyalarda JWT, Argon2 hash'i, Bearer başlığı veya parola benzeri bir değer bulunursa **hiçbir dosya yüklenmez** ve job başarısız olur |

Parolalar ve JWT anahtarı her koşuda rastgele üretilir ve yalnızca o koşunun geçici veritabanında geçerlidir. Tarama ek bir önlemdir; her tür gizli bilgiyi bulacağı garanti değildir.

## 6. Workflow

Branch: `ci/64-hosted-product-e2e`, taban `develop`. PR: [TODO].

| Dosya | Görevi |
| --- | --- |
| `.github/workflows/product-e2e.yml` | Sabit bir commit'i derler ve üç test grubunu çalıştırır |
| `scripts/hosted_e2e_evidence.py` | Kanıtı o SHA'ya bağlar, dosyaları tarar ve seçer |
| `scripts/tests/test_hosted_e2e_evidence.py` | Bu betiğin 5 testi; mevcut `CI result` job'ında çalışır |

- **Tek ayar:** `SOURCE_SHA`. Şu an sıfırlarla dolu; bu hâliyle job hemen başarısız olur.
- **Ürün kodu kopyalanmaz.** Workflow, birleşik kaynağı kendi SHA'sından alır; kanıt da o SHA'yı taşır.
- **Yeni doğrulayıcı yazılmadı.** Ürün sonuçlarını #98 ve #105'teki `verify_playwright_evidence.py` değerlendirir.
- **Sıra:** backend derlemesi ve testleri, tip kontrolleri, sentetik test ve olumsuz kontrolü, 2 anonim senaryo, 5 Grade senaryosu. Bir grup başarısız olsa da diğerleri çalışır.
- **Yetki:** `contents: read`. Secret kullanmaz, deployment yapmaz, `CI result` kapısına bağlı değildir.

## 7. Yerel prova, 25 Aralık 2026

Workflow dosyasındaki komutlar dosyadan okunup WSL'de sırayla çalıştırıldı (Ubuntu 24.04, JDK 21, Node 24.24.0, Playwright 1.66.0, PostgreSQL 18.7). Workflow commit'i: `ec60fe42839d7dd28424fff9fa5bfea134f49986`.

| Deneme | Sonuç |
| --- | --- |
| Birleşik kaynak (bölüm 8) | Geçti: sentetik 1/1, olumsuz kontrol beklendiği gibi başarısız, anonim 2/2, Grade 5/5. Toplam yaklaşık 85 sn |
| Aynı kaynak, #104 olmadan | Job başarısız: Grade 1/5, anonim 2/2. Ahmet'in eksik arayüzle yaptığı [olumsuz kontrolde](https://github.com/mert494/student-information-system/pull/105#pullrequestreview-6499312359) de 4 senaryo başarısızdı |
| `SOURCE_SHA` seçilmemiş | Job ilk adımda durdu |
| Aynı kaynağın backend testleri | 655 unit, 5 HTTP, 7 sözleşme, 1 koruma testi geçti |

**Provanın göstermediği:** GitHub'ın checkout, setup, cache ve artifact adımları; `--with-deps` ile sistem paketlerinin kurulması; indirme hızı. Bunlar yerel karşılıklarla değiştirildi. Yerel sonuç, hosted koşunun yerine geçmez.

## 8. Nihai kaynak hazır olunca

GitHub'da henüz birleşik bir branch yok. Provada şu sürümler yalnızca yerelde birleştirildi ve yayımlanmadı:

| PR | SHA | Getirdiği |
| --- | --- | --- |
| [#109](https://github.com/mert494/student-information-system/pull/109) | `23b269035dbb7c16035c158caae47d591ae8d642` | Test araçları; #95, #98 ve #105'i içerir |
| [#108](https://github.com/mert494/student-information-system/pull/108) | `e2bca3534982fe9ae0ca8f3dafed7499d612bca1` | Backend; #94 ile #101 ve #103'ün içeriği |
| [#107](https://github.com/mert494/student-information-system/pull/107) | `4a87556b62a099851c550702af894275c91cdef6` | F94-8 düzeltmesi |
| [#104](https://github.com/mert494/student-information-system/pull/104) | `5d33f53a1d1247fdfec4a19ec3dff709dfdcefe5` | Arayüz |
| [#110](https://github.com/mert494/student-information-system/pull/110) | `9d8658bde41cb20f6c8ba2a5bae5835c028d3777` | Geri yükleme kontrolü (yalnızca test) |

**Tek çakışma:** `frontend/src/api/gradeContract.ts` hem #94'te hem #104'te ekleniyor. #104'ün sürümü aynı alanları içeriyor ve `GradeStatus` tipini ekliyor; provada o kullanıldı.

**Birleştirmeden önce kapanması gerekenler:**

- **#110:** Arda [değişiklik istedi](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275). SHA'sı değişecek; yalnızca test kodu olduğu için Playwright sonucunu etkilemez.
- **INACTIVE ders:** PO, INACTIVE CourseOffering'de not işlemlerinin 403 ile reddedilmesine [karar verdi](https://github.com/mert494/student-information-system/pull/104#issuecomment-8046447965). #108'in not kodunda bu kontrol yok ve beş Grade senaryosu bunu denemiyor. Arda bu kanıtı [istiyor](https://github.com/mert494/student-information-system/pull/104#issuecomment-8047423498).

Sıradaki adımlar:

1. Mert birleşik kaynağı bir branch olarak yayımlar ve tam SHA'yı verir.
2. Barış `SOURCE_SHA` satırını değiştirir ve workflow için ayrı bir Draft PR açar.
3. Koşu biter; job özeti ve artifact Ahmet'e verilir.
4. Kaynak değişirse SHA güncellenir ve koşu tekrarlanır. Eski sonuç yeni SHA'ya taşınmaz.

**Kabul ölçütleri:** dört grup beklenen sonucu verir, retry 0; kanıttaki SHA nihai SHA ile aynıdır; "Re-run" yeni bir artifact üretir; mevcut CI job'larının sonucu değişmez; süre kaydedilir.

**Bilinen riskler:** İlk koşuda Maven cache'i boştur; Maven Central veya Docker Hub sınır koyarsa kurulum adımı başarısız olabilir. Bu bir test sonucu değildir, job yeniden çalıştırılır. Anonim test aracı container'ını durdurur ama silmez (F98-1); hosted makine koşudan sonra silindiği için etkisi yoktur.

## 9. Bekleyen kararlar

| No | Karar | Kim |
| --- | --- | --- |
| P1 | Nihai birleşik kaynağın SHA'sı | Mert |
| P2 | Workflow yapılandırması ve tarayıcı cache'i kullanılmaması | Arda |
| P3 | Pilot sonrası job'ın kalıcı veya zorunlu olması | Mert, Arda |
| P4 | Raporların bağımsız doğrulanması | Ahmet |

Pilot için ayrı Draft PR'a Mert 23 Aralık'ta izin verdi (mesaj; GitHub kaydı [TODO]).

## Kaynaklar

- [Playwright 1.66.0 CI belgesi](https://github.com/microsoft/playwright/blob/v1.66.0/docs/src/ci.md)
- [Playwright 1.66.0 tarayıcı sürümleri](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/browsers.json)
- [Playwright 1.66.0 sistem bağımlılıkları](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/src/server/registry/nativeDeps.ts)
- [GitHub Ubuntu 24.04 runner içeriği](https://github.com/actions/runner-images/blob/main/images/ubuntu/Ubuntu2404-Readme.md)
- [`develop` CI koşusu 50857024573](https://github.com/mert494/student-information-system/actions/runs/50857024573)
