# S4-15-A — Önerilen demo ve ekip devri

17 Aralık 2026 durum okuması. Bu dosya bir rehearsal veya teslim kaydı değildir.
Resmî final teslim 27 Aralık 2026; hedef freeze 25, paket 26 Aralık. Jüri saati/süresi ve ekip kapasitesi teyit bekler; prova yapılmış değildir.
[Mimari anlatım](S4-15_ARCHITECTURE_DEFENSE.md) ve [soru-cevap](S4-15_JURY_QA_TR.md)
ile birlikte okunur. İlgili takip: [#65](https://github.com/mert494/student-information-system/issues/65),
[#64](https://github.com/mert494/student-information-system/issues/64),
[#54](https://github.com/mert494/student-information-system/issues/54).

## 1. Demo başlamadan sağlanacak koşullar

- Gösterilecek kaynak SHA ve runtime/build artifact kimliği Mert tarafından kayıt altına alınmalı; unmerged adaylar accepted baseline diye gösterilmemeli.
- Barış yeni/izole project-volume, boş loopback portları, host kaynağı, private env/DB parolası/JWT key ve veri sahipliğini teyit etmeli. Bu hazırlık hiçbirini provision etmedi.
- S4-03-B runtime doğrulaması ve bağımsız review; ardından kullanılacak deployment yöntemi açıkça seçilmeli. Accepted baseline'ın PostgreSQL-only Compose'u full-stack komut diye sunulmamalı.
- Demo ADMIN/STUDENT hesapları ve güncel, açık enrollment pencereli Offering onaylı yoldan hazırlanmalı. S4-04 repeat-execution sözleşmesi PENDING; idempotent seed varmış gibi davranılmamalı.
- [Eski demo][OLDDEMO] kaynağı taşınabilir, kesin bir Offering kimliği veya bitiş tarihi kanıtlamaz. Demo öncesi onaylı fixture manifestindeki gerçek ID, server zamanı ve start-inclusive/end-exclusive pencere doğrulanmalı; geçmiş veriler değiştirilmemeli/resetlenmemeli.
- Credential/token/screenshot/trace mahremiyeti kontrol edilmeli; Browser UI authority ile server authorization birbirinden ayrılmalı.
- Demo yazma ve koltuk tüketme eylemleri için ayrıca runtime/data authorization gerekir. Bugünkü doküman yetkisi bunları kapsamaz.

## 2. Önerilen canlı akış — bu oturumda tüm runtime adımları NOT RUN

| Adım | Gösterilecek davranış / kanıt | Önkoşul ve bugünkü durum | Sorumlu rol | Beklenen çıktı |
| --- | --- | --- | --- | --- |
| 1 | SHA/scope ve Arda'nın mevcut C4 container çizimi; actual source eşlemesi | Doküman/kaynak incelemesi yapıldı; jüri sunumu NOT RUN. | Mert sunum, Arda teknik savunma | Exact SHA/tree + diagram kaynak linkleri |
| 2 | Onaylı runtime yöntemiyle startup; frontend/process/PG health farkını açıklama | Private resources + S4-03-B teyidi; startup NOT RUN. | Barış runtime, Ahmet gözlem | Build exit/image ID, compose ps, PG migration+health ve timestamp |
| 3 | ADMIN login; session/key/role sınırlarını açıklama | Yetkili sentetik hesap; live login NOT RUN. | Mert demo, Ahmet QA | Sansürlü başarılı login sonucu; secret/token yok |
| 4 | ADMIN Student/Course oluşturma veya onaylı readback; gerçek lookup ile Offering gösterme | Veri yazma yetkisi; önceki ID'ler ve doluluk varsayılmaz; NOT RUN. | Mert demo, Nurefşan ürün kontrolü | 201/200 + generated Student/Course/Offering ID ve readback |
| 5 | Ayrı sentetik Student için ADMIN on-behalf enrollment | Güncel pencere, yeterli koltuk; gerçek response201 ve persisted ID; NOT RUN. | Mert demo, Ahmet QA | 201 receipt + persisted Enrollment ID |
| 6 | Logout, Student login, kendi enrollment'ını oluşturma ve okuma | Ayrı onaylı Student/Offering; body yalnız courseOfferingId; NOT RUN. | Mert demo, Ahmet QA | Kendi generated Enrollment ID ve GET readback |
| 7 | Duplicate conflict ve foreign/admin erişim reddi; kayıt sayısının değişmemesi | Private token ekrana/loga dökülmez; kontrollü negatif API senaryosu; NOT RUN. | Ahmet kontrollü negatif test, Mert demo | 409/403 ve değişmeyen kayıt/occupancy kanıtı |
| 8 | Logout sonrası korumalı isteğin reddi; UI memory reset | Güvenli replay yöntemi QA tarafından seçilmeli; NOT RUN. | Ahmet QA, Mert demo | Logout sonrası401 + bellek/odak gözlemi |
| 9 | Concurrency savunması: kilit protokolünü kaynak ve retained test raporuyla açıklama | Canlı yarış/jüri ortamında yeni DB testi varsayılmaz. Yeni execution NOT RUN. | Arda transaction savunması, Ahmet kanıt | Exact kaynak satırları + retained concurrency XML/test ID |
| 10 | Stop/restart sonrası aynı veriyi readback | Barış'ın onaylı persistence senaryosu; volume silme yok; NOT RUN. | Barış runtime, Ahmet readback | Aynı volume/record ID ile restart sonrası readback |
| 11 | 126-test gerçek evidence raporu ile synthetic Playwright raporunu ayrı gösterme | Retained dosyalar yerelde incelendi; jüri gösterimi NOT RUN. Sentetik browser sonucu ürün E2E değildir. | Mert kanıt indeksi, Ahmet doğrulama | 126 exact PG XML indeksi; synthetic1-case raporu ayrı |
| 12 | SonarQube/debt ve açık borçları açıklama; tamamlanmamışı tamamlandı dememe | Sonar analizi/debt raporu henüz yok; hazırlanmış teslim gibi gösterilemez. | Barış Sonar, Arda teknik borç savunması | Exact SHA, CE task/analysis ID, Quality Gate ve ölçülmüş debt raporu (yoksa NOT RUN) |

Bir önkoşul sağlanmazsa ilgili adım atlanıp NOT RUN sebebi söylenir; fallback
sunumu kaynak ve geçmiş kanıtla sınırlanır. Instructor/Grade/cancellation,
prerequisite/advisor ekranı gösterilmez. SQL reset, password overwrite,
Flyway clean/repair veya down -v demo stratejisi değildir. Bu dosyada runtime
komutları çalıştırılmadı; [PR #78 runbook][RUNBOOK78] ayrıca izin sınırını açıklar.

## 3. Konsolide teknik durum

| İş | Doğrulanmış durum | Bir sonraki sahip/review sınırı |
| --- | --- | --- |
| PR #78 / S4-03-A | Draft, develop hedefi, unmerged; HEAD `05090daf264ee849e73dd2d6d3d8af85fe563673`. Ahmet önceki HEAD için COMMENT verdi; Barış exact HEAD image build/runtime PASS raporladı; nihai Arda kabulü PENDING. Yeni HEAD için Arda/Ahmet/Barış review yeniden istendi. | Arda architecture, Ahmet QA, Barış operational review. Arda same-origin topology yönünü kabul etti; bu implementation review yerine geçmez. |
| PR #78 tarihsel e692c231 kanıtı | [Run 49855260166 attempt2][RUN78] SUCCESS. Sekiz PG artifact: 2+12+12+38+21+14+19+8=126; altı inherited attempt1, iki yeni attempt2. | Tested merge `7f847313b8aa70d0f9b988a750679fd529d1b7c9` ile PR HEAD ayrı tutulur; Arda/Ahmet bağımsız kabulü gerekir. |
| S4-03-B | Barış config/build/startup/readiness/routing/anonymous-denial/restart/recreation/recovery PASS raporladı; gerçek login/RBAC/iş verisi readback NOT RUN. | Barış COMMENT; Arda S4-03-B nihai değerlendirmesi PENDING; S4-04 ve ürün QA bekleniyor. |
| PR #79 / S4-05 | Draft, unmerged; HEAD `fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a`. Odaklı dört dosya düzeltmesi; 85+24=109/109 Python testi Ahmet tarafından PASS doğrulandı. F79-1 RESOLVED; F79-4/F79-5 MAJOR OPEN. | [Yeni run50092772013](https://github.com/mert494/student-information-system/actions/runs/50092772013) SUCCESS; Ahmet COMMENT, Arda kabulü PENDING. Offline PASS/126 origin-unverified; online FAIL; integration dışı kabul sağlamaz. |
| PR #79 CI reliability | [Run 49861722195][RUN79] FAILURE: HTTP 153648124640 + aggregate. Daha yeni [run 49862308588][RUN79NEW] de FAILURE: Course 153650210192, Student 153650210205 + aggregate 153651425507. | Ahmet'in bağımsız review'ü ve yeni job/artifact incelemesi: Student/Course Failsafe3.6.1 resolution/HTTP429; ilk HTTP hatası yalnız dependency resolution,429 kanıtlamaz. Yeni reporter HEAD CI yeşil olsa da Barış'ın cache/reliability işi ve partial-skip açığı ayrı sürer. |
| S4-06-A | Draft PR #81 / `4c996468c5be4cb6f2d9eb6bdbd5b0c49d8cb09a`, yedi dosya; exact Playwright 1.66.0; 105 unit testi korunmuş; sentetik 1 PASS/exit 0 ve 1 deliberate FAIL/exit 1, retry 0, JUnit/HTML/JSON doğrulanmış. | Arda formal tooling kabulü PENDING; Ahmet bağımsız tekrar; ürün 14-senaryo matrisi ve fixture/live stack ayrı. |
| S4-15-A | Üç yeni Türkçe savunma belgesi; eski çizimler ve kaynaklar salt okunur eşlendi. | Arda teknik doğruluk; Ahmet kanıt/NOT RUN ayrımı; Nurefşan ürün kapsam dili. Jüri provası yapılmadı. |

## 4. CI reliability için Barış'a aktarılabilir bulgu

Takip [#54](https://github.com/mert494/student-information-system/issues/54);
negatif kontrol [PR #77](https://github.com/mert494/student-information-system/pull/77)
Barış'ın işidir; bu hazırlık onu değiştirmedi, iptal/retry/merge yapmadı.

Run 49861722195 HTTP artifact 17030046297 dış SHA256:
`146c04b58a8df013f75efc835ba322c14a55db26f4fdb5b20c7da9df2c67ac58`.
Dış digest ve yedi iç checksum daha önce doğrulandı. Cache restore başarılı;
build.log Failsafe 3.6.1 POM/JAR bulunamadı diyor, HTTP 429 göstermiyor. Güncel
POM/JAR HEAD kontrolleri 200; bu geçmiş transient nedenini kanıtlamaz.
Artifact .m2 içeriğini veya .lastUpdated kayıtlarını içermediğinden eksik/negatif
cache ile geçmiş remote lookup ayrıştırılamadı. Bozuk cache veya application
assertion regression kanıtlanmadı; conditional retry şartı sağlanmadı, retry yok.
Yeni failure'lar ayrıca log/artifact üzerinden sınıflandırılmalı. Bu dosya bir
Issue yorumu veya Barış'a gönderilmiş mesaj değildir; devir metnidir.

Required CI ruleset enforcement, reliability ve F-04 bağımsız kabulünden sonra
ayrıca yetkilendirilecek. Yeşil integration artifact'leri F-04 negatif-control
raporunu kapatmaz. Maven/npm cache'leri veya CI workflow'u burada değiştirilmedi.

## 5. Açık kararlar ve ekip devri

| Kişi / rol | Somut sonraki karar veya inceleme; yeni atama/taahhüt değildir |
| --- | --- |
| Mert / integration | PR #78/79 review sırasını ve exact SHA kanıtını takip; D-01 gerçek kapasite/tarih/jüri formatı; scoped runtime ve sonraki Git yetkilerini ayrı tut. |
| Arda / architecture | PR #78/79 review; S4-06 formal tooling; D-03 create-new-only/repeat verify sözleşmesi; D-04 Sonar Community Build/Cloud rubric eşlemesi; bu ekin diagram drift tablosunu doğrula. |
| Barış / DB-DevOps | S4-03-B private kaynaklar; mevcut cache correction + PR #77 negatif controls; D-05 backup/restore hedefleri ve isolated restore kanıtı. |
| Ahmet / QA | 126-test provenance ve reporter review; 109 tool testini product testinden ayır; D-14 real-stack14-senaryo matrisi, F-04 kabulü, kalan MINOR/waiver kararları. |
| Azra / UI-UX | F-03/F-06/07/08/09/11/12 seçimi ve gerçek baseline'da retest; `feature/sprint4-a11y-develop` HEAD `4f63325a59392234e75d784759439f06adb6a4ff`: iki CSS değişikliği; MvpApp/API aynı, 105/105 ve build bağımsız yerel PASS.72-test sayısı eski #76 türevidir. F-08/F-11 PO+QA olmadan kapanmaz; kendi PR'ı ve authorship korunur. |
| Nurefşan / PO | Bağlayıcı Instructor/Grade/cancellation ürün kuralları alınmıştır; Arda kesin teknik sözleşmeyi kurmalı. 0–100/en çok2 ondalık, draft/tekil publish/korunan published snapshot+audit; own/window/capacity cancellation. Advisor/prerequisite deferred. Ürün kararı tek başına endpoint onayı değildir. |

Mandatory kalanlar: Arda runtime nihai değerlendirmesi, gerçek login/RBAC/iş verisi readback, güvenli repeat fixture,
bağımsız integration ve gerçek browser E2E raporu, SonarQube/debt raporu,
deployment/backup/recovery ve jüri rehearsal/architecture defense. Bu liste yeni completion veya ekip onayı iddiası içermez; resmî teslim tarihi yukarıda belirtilmiştir.

Bir sonraki bağımsız adım Arda/Ahmet'in bu belgeleri ve mevcut adayları kaynak
üzerinden incelemesidir. Canlı demo provası için önce S4-03-B private girdileri
ve yetkisi gerekir; tooling kabulü tek başına DB yazma yetkisi değildir.

## 6. Kanıt erişimi ve taşınabilirlik

[Gerçek hosted kanıt referansları][EVIDENCE79] ve [run attempt2][RUN78]
repository dışındaki makine yollarına ihtiyaç duymadan incelenebilir. PR #79
açıklaması sekiz artifact ID'sini, digest'lerini ve execution eşlemesini içerir;
[immutable reporter kaynağı][REPORTER79] ve [kullanım sözleşmesi][REPORTDOC79]
yeniden üretim yöntemini açıklar. PR açıklaması değişebilir; source SHA, run ID,
artifact ID ve digest birlikte tutulmalıdır. Artifact erişimi GitHub erişim ve
saklama süresine bağlıdır; süre uzatma veya yeni artifact upload yapılmadı.

Üretilmiş Markdown/JSON rapor dosyaları Git'te yayımlanmış değildir; bunlar için
var olmayan bir public URL verilmez. Sentetik Playwright kaynak/runbook'u Draft PR #81 ile yayımlanmıştır; browser artifact'leri Git'e eklenmemiştir. Belgeler yalnız doğrulanmış sonucu ve sınırını özetler. Asıl
report/ZIP dosyaları değiştirilmedi veya bu doküman yayınına eklenmedi.

[OLDDEMO]: ../sprint3/December14_Demo.md
[RUNBOOK78]: https://github.com/mert494/student-information-system/blob/05090daf264ee849e73dd2d6d3d8af85fe563673/docs/sprint4/S4-03_RUNTIME.md
[RUN78]: https://github.com/mert494/student-information-system/actions/runs/49855260166/attempts/2
[RUN79]: https://github.com/mert494/student-information-system/actions/runs/49861722195
[RUN79NEW]: https://github.com/mert494/student-information-system/actions/runs/49862308588
[EVIDENCE79]: https://github.com/mert494/student-information-system/pull/79
[REPORTER79]: https://github.com/mert494/student-information-system/blob/fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a/scripts/report_integration_evidence.py
[REPORTDOC79]: https://github.com/mert494/student-information-system/blob/fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a/docs/sprint4/S4-05_EVIDENCE_REPORTING.md

Güncel #78 CI sorgusu run50090335330 SUCCESS; #79 run50092772013 SUCCESS. Jüri öncesi PR #78/#79/#81 HEAD, merge, CI, bağımsız review ve runtime kanıtını yeniden doğrulayın. F-04 için72 ZIP (64 PG+8 ek) 17 Aralıkta digest/CRC ile yerel korundu; N1–N8,N10,N11=10 senaryo, N9 partial-skip ayrı açık; N6 temiz kodda değil N3 commit'inde iptal kontrolüdür. Bu doküman QA kabulünün yerine geçmez.

## 18 Aralık 2026 — bağımsız kanıt güncellemesi

[Ahmet'in QA re-review'ü](https://github.com/mert494/student-information-system/pull/79#pullrequestreview-6397319009), reporter HEAD
`fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a`: **F79-1 RESOLVED**;
**F79-4 MAJOR OPEN** (job-log redirect sırasında Authorization aktarımı),
**F79-5 MAJOR OPEN** (mutable PR head decoration kimlik kontrolü).
Karar COMMENT; APPROVE değildir. 85 script + 24 submission = **109/109**
Ahmet tarafından tekrar çalıştırıldı. [CI run 50092772013](https://github.com/mert494/student-information-system/actions/runs/50092772013)
bu HEAD için SUCCESS; CI yeşili açık bulguları kapatmaz.

Ahmet'in özgün sekiz artifact ile `--offline` sonucu PASS/126, exit 0 ve
`OFFLINE: origin unverified`; varsayılan online ve `--require-complete` online
exit 1. Offline bütünlük başarısı online provenance kabulü değildir.
F79-1'in on negatif regresyonu, ilk review'ün on negatifi ve dropped-test
forgery reddedildi. F79-3 hata ayrıntısı MINOR kısmen açık. Yeni kaynak düzeltmesi,
gerçek redirect testi, yeni HEAD CI ve Ahmet'in online/offline tekrar incelemesi
bekleniyor; offline-only kullanım kararı alınmış değildir.

[Barış'ın S4-03-B raporu](https://github.com/mert494/student-information-system/pull/78#issuecomment-7816744367), exact HEAD
`05090daf264ee849e73dd2d6d3d8af85fe563673`: config/eksik secret reddi,
image build, startup (19 s), authenticated SCRAM readiness, hardening, routing,
anonymous/invalid-bearer 401, security headers ve body-limit kontrolleri PASS.
Backend restart (6.2 s), yeni IP ile recreation (5.5 s), DB outage sonrası
recovery (1.1 s) ve aynı volume/system identifier/migration timestamp ile
stop/start ve tüm container recreation PASS olarak raporlandı. Bu oturumda
runtime yeniden çalıştırılmadı. Recovery ölçümü health ve **olmayan hesapla**
login denemesine dayanır; gerçek hesap login'i değildir.

Gerçek hesapla login, RBAC/roller, logout ve persisted iş verisi readback'i
**NOT RUN** (S4-04 bekleniyor). Browser E2E, container operator CLI ve crash/host
restart recovery de NOT RUN. Rapor sekiz PG profilini çalıştırmadı; onlar ayrı CI
kanıtıdır. Aynı boş volume'un korunması iş kaydı readback kanıtı değildir.
Duplicate security headers MINOR açık; DB outage sırasında health 200 liveness
sınırıdır; 401 charset gözlemi mevcut davranıştır. Barış'ın kararı COMMENT,
merge onayı değildir. **Arda'nın S4-03-B nihai değerlendirmesi PENDING**.

Tarihsel reporter snapshot: `2ba94256c1d4e53398c34c419e7839831e5ea738`,
[run 50089947195](https://github.com/mert494/student-information-system/actions/runs/50089947195) SUCCESS
ve 83+24=107 Python sonucu önceki HEAD kaydıdır; güncel HEAD/109 sonucu değildir.
