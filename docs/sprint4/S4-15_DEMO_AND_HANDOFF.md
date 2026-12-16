# S4-15-A — Önerilen demo ve ekip devri

16 Aralık 2026 durum okuması. Bu dosya bir rehearsal veya teslim kaydı değildir.
Jüri tarihi/süresi doğrulanmadığından takvim veya süre taahhüdü verilmez.
[Mimari anlatım](S4-15_ARCHITECTURE_DEFENSE.md) ve [soru-cevap](S4-15_JURY_QA_TR.md)
ile birlikte okunur. İlgili takip: [#65](https://github.com/mert494/student-information-system/issues/65),
[#64](https://github.com/mert494/student-information-system/issues/64),
[#54](https://github.com/mert494/student-information-system/issues/54).

## 1. Demo başlamadan sağlanacak koşullar

- Gösterilecek kaynak SHA ve runtime/build artifact kimliği Mert tarafından kayıt altına alınmalı; unmerged adaylar accepted baseline diye gösterilmemeli.
- Barış yeni/izole project-volume, boş loopback portları, host kaynağı, private env/DB parolası/JWT key ve veri sahipliğini teyit etmeli. Bu hazırlık hiçbirini provision etmedi.
- S4-03-B runtime doğrulaması ve bağımsız review; ardından kullanılacak deployment yöntemi açıkça seçilmeli. Accepted baseline'ın PostgreSQL-only Compose'u full-stack komut diye sunulmamalı.
- Demo ADMIN/STUDENT hesapları ve güncel, açık enrollment pencereli Offering onaylı yoldan hazırlanmalı. S4-04 repeat-execution sözleşmesi PENDING; idempotent seed varmış gibi davranılmamalı.
- [Eski demo][OLDDEMO] Offering #2 penceresi **15 Aralık 2026 00:00 Europe/Istanbul** tarihinde biter (end exclusive). 16 Aralık'ta geçerli kayıt penceresi değildir. Eski veriyi değiştirmek/resetlemek yerine ayrıca yetkili yeni sentetik veri hazırlanmalı.
- Credential/token/screenshot/trace mahremiyeti kontrol edilmeli; Browser UI authority ile server authorization birbirinden ayrılmalı.
- Demo yazma ve koltuk tüketme eylemleri için ayrıca runtime/data authorization gerekir. Bugünkü doküman yetkisi bunları kapsamaz.

## 2. Önerilen canlı akış — bu oturumda tüm runtime adımları NOT RUN

| Adım | Gösterilecek davranış / kanıt | Önkoşul ve bugünkü durum |
| --- | --- | --- |
| 1 | SHA/scope ve Arda'nın mevcut C4 container çizimi; actual source eşlemesi | Doküman/kaynak incelemesi yapıldı; jüri sunumu NOT RUN. |
| 2 | Onaylı runtime yöntemiyle startup; frontend/process/PG health farkını açıklama | Private resources + S4-03-B teyidi; startup NOT RUN. |
| 3 | ADMIN login; session/key/role sınırlarını açıklama | Yetkili sentetik hesap; live login NOT RUN. |
| 4 | ADMIN Student/Course oluşturma veya onaylı readback; gerçek lookup ile Offering gösterme | Veri yazma yetkisi; önceki ID'ler ve doluluk varsayılmaz; NOT RUN. |
| 5 | Ayrı sentetik Student için ADMIN on-behalf enrollment | Güncel pencere, yeterli koltuk; gerçek response201 ve persisted ID; NOT RUN. |
| 6 | Logout, Student login, kendi enrollment'ını oluşturma ve okuma | Ayrı onaylı Student/Offering; body yalnız courseOfferingId; NOT RUN. |
| 7 | Duplicate conflict ve foreign/admin erişim reddi; kayıt sayısının değişmemesi | Private token ekrana/loga dökülmez; kontrollü negatif API senaryosu; NOT RUN. |
| 8 | Logout sonrası korumalı isteğin reddi; UI memory reset | Güvenli replay yöntemi QA tarafından seçilmeli; NOT RUN. |
| 9 | Concurrency savunması: kilit protokolünü kaynak ve retained test raporuyla açıklama | Canlı yarış/jüri ortamında yeni DB testi varsayılmaz. Yeni execution NOT RUN. |
| 10 | Stop/restart sonrası aynı veriyi readback | Barış'ın onaylı persistence senaryosu; volume silme yok; NOT RUN. |
| 11 | 126-test gerçek evidence raporu ile synthetic Playwright raporunu ayrı gösterme | Retained dosyalar yerelde incelendi; jüri gösterimi NOT RUN. Sentetik browser sonucu ürün E2E değildir. |
| 12 | SonarQube/debt ve açık borçları açıklama; tamamlanmamışı tamamlandı dememe | Sonar analizi/debt raporu henüz yok; hazırlanmış teslim gibi gösterilemez. |

Bir önkoşul sağlanmazsa ilgili adım atlanıp NOT RUN sebebi söylenir; fallback
sunumu kaynak ve geçmiş kanıtla sınırlanır. Instructor/Grade/cancellation,
prerequisite/advisor ekranı gösterilmez. SQL reset, password overwrite,
Flyway clean/repair veya down -v demo stratejisi değildir. Bu dosyada runtime
komutları çalıştırılmadı; [PR #78 runbook][RUNBOOK78] ayrıca izin sınırını açıklar.

## 3. Konsolide teknik durum

| İş | Doğrulanmış durum | Bir sonraki sahip/review sınırı |
| --- | --- | --- |
| PR #78 / S4-03-A | Draft, develop hedefi, unmerged; HEAD `e692c231fce64f24099310319e5435336eb9a09f`. Review listesi kontrolde boş; Arda/Ahmet/Barış requested. | Arda architecture, Ahmet QA, Barış operational review. Arda same-origin topology yönünü kabul etti; bu implementation review yerine geçmez. |
| PR #78 kanıtı | [Run 49855260166 attempt2][RUN78] SUCCESS. Sekiz PG artifact: 2+12+12+38+21+14+19+8=126; altı inherited attempt1, iki yeni attempt2. | Tested merge `7f847313b8aa70d0f9b988a750679fd529d1b7c9` ile PR HEAD ayrı tutulur; Arda/Ahmet bağımsız kabulü gerekir. |
| S4-03-B | Live Compose startup, routing/auth, persistence/recovery NOT RUN. | Barış private kaynak/port/volume/key teyidi; Mert scoped runtime yetkisi. |
| PR #79 / S4-05 | Draft, unmerged; HEAD `4e065ff299ae4d6cfcca8f9694e49202b676e8c2`. Dört dosya; 94 Python testi yerelde ve ilk hosted aggregate adımlarında PASS. Review listesi boş; Arda/Ahmet requested. | Bağımsız reporter/provenance review. Gerçek report PASS yalnız integration kategorisini kapsar. |
| PR #79 CI reliability | [Run 49861722195][RUN79] FAILURE: HTTP 153648124640 + aggregate. Daha yeni [run 49862308588][RUN79NEW] de FAILURE: Course 153650210192, Student 153650210205 + aggregate 153651425507. | Yeni run'ın job nedenleri bu mimari hazırlıkta teşhis edilmedi; önceki sebep otomatik taşınmaz. Barış'ın mevcut reliability çalışması sürer. |
| S4-06-A | Yalnız yerel yedi dosya; exact Playwright 1.66.0; 105 unit testi korunmuş; sentetik 1 PASS/exit 0 ve 1 deliberate FAIL/exit 1, retry 0, JUnit/HTML/JSON doğrulanmış. | Arda formal tooling kabulü PENDING; Ahmet bağımsız tekrar; ürün 14-senaryo matrisi ve fixture/live stack ayrı. |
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
| Ahmet / QA | 126-test provenance ve reporter review; 94 tool testini product testinden ayır; D-14 real-stack14-senaryo matrisi, F-04 kabulü, kalan MINOR/waiver kararları. |
| Azra / UI-UX | F-03/F-06/07/08/09/11/12 seçimi ve gerçek baseline'da retest; PR #76'daki 72 test beyanını 105-test baseline ile eşlemeden aday kabul etme; provenance korunarak seçici reconciliation. |
| Nurefşan / PO | D-06/07/08 kesin Instructor/Grade/publication/correction kuralları; D-09 cancellation kapasite/cutoff/history kararı; advisor/prerequisite deferral yönünü kaydet. Öneri implementation yetkisi değildir. |

Mandatory kalanlar: canlı tek komut runtime kanıtı, güvenli repeat fixture,
bağımsız integration ve gerçek browser E2E raporu, SonarQube/debt raporu,
deployment/backup/recovery ve jüri rehearsal/architecture defense. Bu liste
completion yüzdesi, teslim tarihi veya ekip onayı içermez.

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
var olmayan bir public URL verilmez. Sentetik Playwright kaynak/runbook'u da
yalnız yereldedir; bu yayın provisional branch'i veya browser artifact'lerini
yayımlamaz. Belgeler yalnız doğrulanmış sonucu ve sınırını özetler. Asıl
report/ZIP dosyaları değiştirilmedi veya bu doküman yayınına eklenmedi.

[OLDDEMO]: ../sprint3/December14_Demo.md
[RUNBOOK78]: https://github.com/mert494/student-information-system/blob/e692c231fce64f24099310319e5435336eb9a09f/docs/sprint4/S4-03_RUNTIME.md
[RUN78]: https://github.com/mert494/student-information-system/actions/runs/49855260166/attempts/2
[RUN79]: https://github.com/mert494/student-information-system/actions/runs/49861722195
[RUN79NEW]: https://github.com/mert494/student-information-system/actions/runs/49862308588
[EVIDENCE79]: https://github.com/mert494/student-information-system/pull/79
[REPORTER79]: https://github.com/mert494/student-information-system/blob/4e065ff299ae4d6cfcca8f9694e49202b676e8c2/scripts/report_integration_evidence.py
[REPORTDOC79]: https://github.com/mert494/student-information-system/blob/4e065ff299ae4d6cfcca8f9694e49202b676e8c2/docs/sprint4/S4-05_EVIDENCE_REPORTING.md
