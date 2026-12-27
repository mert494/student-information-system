# Sprint 4: Operasyon durumu, 26 Aralık 2026

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Kapsam:** Güncel durum. Merge, deployment, gerçek kaynak oluşturma ve provisioning CLI için onay yok; hiçbiri yapılmadı.

| Alan | Hazır olan | Eksik | Kimden bekleniyor? |
| --- | --- | --- | --- |
| Hosted Playwright | Workflow Draft [#118](https://github.com/mert494/student-information-system/pull/118)'de, kaynağı [#117](https://github.com/mert494/student-information-system/pull/117) (`84f42c6`). 6 Grade ve 2 anonim senaryo zorunlu, trace kapalı, artifact'te sunucu bilgisi yok. Yerelde 6/6 ve 2/2 ([rapor](S4-06_Hosted_Runner_Evaluation.md)) | Hosted koşu **NOT RUN**, F105-2 açık; etiket oluşturulmadı | Arda `43e89ef` için [değişiklik istedi](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099818406): tek koşu garantisi, ham çıktının loga yazılmaması, eksik kanıtın yüklenmemesi. Mert tek pilot koşuyu, Arda'nın onayı şartıyla onayladı; **şart sağlanmadı** |
| Backup/restore | 6/6 geri yükleme başarılı, her birinde 70 okuma kaynakla aynı ([kanıt](https://github.com/mert494/student-information-system/blob/2078f21255bf03b93ff2f2a0efcd314085cf201f/docs/sprint4/S4-14_Restore_Evidence.md)). Mert bunun **teknik kanıt** olarak kaydedileceğini yazdı (26 Aralık, mesaj); operasyonel kabul değildir. Ahmet `2078f21`'i kendi kapsamında onayladı ([#106](https://github.com/mert494/student-information-system/pull/106)) | F106-3: denetim dosyaları yalnızca #113'te. Komutun tamamını Docker'da bağımsız olarak henüz kimse çalıştırmadı. Zamanlanmış yedek ve makine dışı kopya yok | Arda, Mert: #101, #113 ve #106'nın birlikte güncellenmesi. Mert ve Nurefşan: kalan operasyonel gereksinimler |
| RTO ≤ 4 saat | Yalnızca **teknik** süre ölçüldü: 6 başarılı geri yükleme, 8,6–23,7 sn ([kanıt](https://github.com/mert494/student-information-system/blob/2078f21255bf03b93ff2f2a0efcd314085cf201f/docs/sprint4/S4-14_Restore_Evidence.md)) | **Operasyonel kabul yok.** Fark etme, karar ve yedeği getirme süresi | Gerçek ortam |
| RPO ≤ 24 saat | 12 saatlik plan [PO'ya uygun](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822); mekanizma kısaltılmış aralıkla denendi | **Operasyonel kabul yok.** Gerçek zamanlamayla işletme kaydı | B-K4 |
| Deployment | Ön koşullar, geri dönüş ve kontrol listeleri; geri dönüş yolları denendi ([belge](S4_Deployment_Readiness.md)) | 9 ön koşul açık. Dockerfile düzeltmesi #78'de yayımlandı (`033c404`, U1); [#112](https://github.com/mert494/student-information-system/pull/112)'ye gerek kalmadı | Mert, Arda |
| E3 ve E5 | İhtiyaç, maliyet ve güvenlik raporu; kaynak, port, volume ve ağ planı ([envanter](S4-04_Resource_Inventory.md), bölüm 8 ve 9) | Kaynaklar ve gerçek değerler. Arda iki hesabı [onayladı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) ve düzen yerelde çalıştı; fingerprint kaynağı uygulama hesabını tanımıyor (envanter, bölüm 10) | Mert: oluşturma izni ve fingerprint kaynağı (#101). Arda: hesap adı ve değerlerin onayı |
| E6 migration kilidi | [#108](https://github.com/mert494/student-information-system/pull/108)'de; Arda [onayladı](https://github.com/mert494/student-information-system/pull/108#issuecomment-8047420727), Ahmet Windows'ta [doğruladı](https://github.com/mert494/student-information-system/pull/108#pullrequestreview-6501462846) | Nihai kaynakta tekrar | Mert |
| SonarQube | Nihai aday `84f42c6` analiz edildi: 21 bulgu, Hotspot 0 ([rapor](S4_Final_Candidate_Quality_Report.md)). [Baseline](S4_SonarQube_Baseline_Raporu.md) yayımlandı | Quality Gate **FAIL**: yeni kodda coverage backend %41,7, frontend %31,1; 12 yeni bulgu. Kritik veya yüksek riskli yeni bulgu görülmedi, 12'si de düşük; coverage teknik borç | Yamalı ara aday `148f648`: 17 bulgu giderildi, frontend kapısı PASS, backend **FAIL**. Son backend bulguları için düzeltmeler #120 ve #121'de ([rapor](S4_Final_Candidate_Quality_Report.md), bölüm 5; 27 Aralık). Arda: #121 exact-HEAD kararı. Barış: nihai SHA seçilince yeni analiz. Sonuç FAIL, kabul edilmiş sayılmaz |
| Docker imajları | `84f42c6`'dan cache'siz derlendi, 52/52 çalışma kontrolü geçti ([rapor](S4_Final_Candidate_Quality_Report.md)) | İki hesaplı düzen bu imajlarla denenmedi | Mert, Ahmet: kanıtın incelemesi |
| Docker runbook | Komutlar tüm sistemle denendi ([runbook](S4_Docker_Runbook.md)) | #78 kabulü | Arda, Ahmet |

## Normal CI

Her PR'ın tam HEAD'indeki son koşu, 25 Aralık'ta okundu. Bu belgeyi içeren commit, #91 satırındaki HEAD'den yenidir.

| PR | Head | Koşu | Sonuç | Not |
| --- | --- | --- | --- | --- |
| [#78](https://github.com/mert494/student-information-system/pull/78) | `033c404` | [51845119203](https://github.com/mert494/student-information-system/actions/runs/51845119203) | 12/12 | Compose; `*.ts` düzeltmesi, inceleme bekliyor |
| [#91](https://github.com/mert494/student-information-system/pull/91) | `efe374d` | [51831484224](https://github.com/mert494/student-information-system/actions/runs/51831484224) | 12/12 | Bu belgeler |
| [#94](https://github.com/mert494/student-information-system/pull/94) | `865133d` | [51450076039](https://github.com/mert494/student-information-system/actions/runs/51450076039) | 13/13 | Backend tabanı |
| [#98](https://github.com/mert494/student-information-system/pull/98) | `22c36ed` | [51393727653](https://github.com/mert494/student-information-system/actions/runs/51393727653) | 12/12 | Anonim ürün testi |
| [#103](https://github.com/mert494/student-information-system/pull/103) | `49f4f49` | [51614017512](https://github.com/mert494/student-information-system/actions/runs/51614017512) | 14/14 | Migration kilidi; içeriği #108'de |
| [#104](https://github.com/mert494/student-information-system/pull/104) | `5d33f53` | [51663664894](https://github.com/mert494/student-information-system/actions/runs/51663664894) | 12/12 | Arayüz; birleşik ve bağımsız test kanıtı bekleniyor |
| [#105](https://github.com/mert494/student-information-system/pull/105) | `e4f88b3` | [51603065106](https://github.com/mert494/student-information-system/actions/runs/51603065106) | 12/12 | Grade E2E; F105-2 açık |
| [#106](https://github.com/mert494/student-information-system/pull/106) | `b2ac453` | [51847089587](https://github.com/mert494/student-information-system/actions/runs/51847089587) | 12/12 | Backup/restore aracı ve manifest denetimi; yeni HEAD inceleme bekliyor |
| [#107](https://github.com/mert494/student-information-system/pull/107) | `4a87556` | [51662172442](https://github.com/mert494/student-information-system/actions/runs/51662172442) | 13/13 | F94-8; Arda onayladı |
| [#108](https://github.com/mert494/student-information-system/pull/108) | `e2bca35` | [51662212774](https://github.com/mert494/student-information-system/actions/runs/51662212774) | 15/15 | Migration kilidi onaylı. INACTIVE kuralı eksik, [teslimi engelliyor](https://github.com/mert494/student-information-system/pull/108#issuecomment-8048392351) |
| [#109](https://github.com/mert494/student-information-system/pull/109) | `23b2690` | [51662231256](https://github.com/mert494/student-information-system/actions/runs/51662231256) | 12/12 | Test aracı düzeltmesi; Arda onayladı, F105-3 kapandı |
| [#110](https://github.com/mert494/student-information-system/pull/110) | `9d8658b` | [51662252361](https://github.com/mert494/student-information-system/actions/runs/51662252361) | 15/15 | F110-1 açık; Arda [değişiklik istiyor](https://github.com/mert494/student-information-system/pull/110#issuecomment-8048393072) |
| [#111](https://github.com/mert494/student-information-system/pull/111) | `0e08a78` | [51825653631](https://github.com/mert494/student-information-system/actions/runs/51825653631) | 15/15 | INACTIVE kuralı; Arda ve Ahmet onayladı |
| [#112](https://github.com/mert494/student-information-system/pull/112) | `402994c` | [51825656169](https://github.com/mert494/student-information-system/actions/runs/51825656169) | 12/12 | #78 + #83'ten tek farkı `COPY` satırının eski biçimi, başka gerekli değişiklik yok. Mert kapatılmasını değerlendiriyor |
| [#113](https://github.com/mert494/student-information-system/pull/113) | `5d9f7dd` | [51825658840](https://github.com/mert494/student-information-system/actions/runs/51825658840) | 15/15 | F110-1 düzeltmesi; Arda ve Ahmet onayladı |
| [#114](https://github.com/mert494/student-information-system/pull/114) | `6ab989f` | [51825660568](https://github.com/mert494/student-information-system/actions/runs/51825660568) | 15/15 | F108 belgeleri |
| [#115](https://github.com/mert494/student-information-system/pull/115) | `366eadf` | [51825664730](https://github.com/mert494/student-information-system/actions/runs/51825664730) | 15/15 | Altıncı Grade senaryosu; Arda ve Ahmet onayladı |
| [#116](https://github.com/mert494/student-information-system/pull/116) | `56f9962` | [51825667323](https://github.com/mert494/student-information-system/actions/runs/51825667323) | 15/15 | Önceki birleşik aday |
| [#117](https://github.com/mert494/student-information-system/pull/117) | `84f42c6` | [51828554901](https://github.com/mert494/student-information-system/actions/runs/51828554901) | 15/15 | Nihai birleşik aday; Arda ve Ahmet onayladı, F117-1 (test zamanlaması, MINOR) açık |
| [#118](https://github.com/mert494/student-information-system/pull/118) | `43e89ef` | [51846564978](https://github.com/mert494/student-information-system/actions/runs/51846564978) | 12/12 | Hosted Playwright workflow'u; ürün testi çalıştırmadı |

#91, #98, #101, #105 ve #106'daki kırmızı kayıtlar, yeni koşu başlayınca iptal edilen eski koşulardır. #86, #87 ve #88 bilerek başarısız olan kontrollerdir. #80 hâlâ 10/12: Maven Central 18 Aralık'ta 429 vermişti; #82 bunu `develop`'ta çözdü.

**Bu job'lar tarayıcıda ürün testi çalıştırmaz ve Docker imajı derlemez.** U1 bu yüzden CI'da görünmedi.

## Hosted ürün testleri

Normal CI'dan ayrı raporlanır.

| Test | SHA | Koşu | Sonuç |
| --- | --- | --- | --- |
| Anonim, 2 senaryo | `84f42c6` | — | **NOT RUN** |
| Grade, 6 senaryo | `84f42c6` | — | **NOT RUN** |

## Artifact ve gizli bilgi kontrolü

#91'den #110'a kadar olan 11 koşunun 120 artifact'i indirildi (#111–#118'inkiler indirilmedi):

- 120'sinin de özeti GitHub'ın gösterdiği değerle aynı, bütün ZIP'ler açılıyor. İçlerindeki `SHA256SUMS` dosyaları doğru.
- Test raporlarında başarısız, hatalı veya atlanan test yok.
- Token, parola hash'i veya özel anahtar bulunmadı. Tek eşleşme, kapsama raporundaki kaynak kod satırıydı (`password=console.readPassword`); gizli bilgi değil.
- Artifact'ler 22–23 Ocak 2027'de silinir. Teslim için gerekenler o tarihten önce ayrıca saklanmalıdır.

## CI ve Maven cache

`develop` `2df1fa1`, [koşu 50857024573](https://github.com/mert494/student-information-system/actions/runs/50857024573): 12/12 job başarılı. Job loglarında kontrol edildi:

- Backend unit ve 8 PostgreSQL job'ının **9'unda da** Maven cache'i tam anahtarla geldi (`…1d423e04…`). Maven Wrapper cache'i 9/9, npm cache'i 1/1.
- 10 artifact var; 20 Ocak 2027'ye kadar saklanıyor.

Böylece #82'deki cache düzeltmesi, merge sonrası ikinci `develop` koşusunda doğrulandı. `pom.xml` veya Wrapper ayarı değişirse anahtar da değişir ve ilk koşu cache'siz olur. #89, #94, #103 ve #108 `pom.xml` dosyasını değiştiriyor; merge sonrası ilk koşu cache'siz ve daha yavaş olur.

## Eski taban üzerindeki PR'lar

#78, #80, #81 ve #83 `develop`'un 8 commit gerisinde. #83'ü Ahmet ve Arda `56fd54a` için onayladı; #78'in güncel SHA'sı (`033c404`) için onay yok. Güncellenirlerse SHA değişir; SHA'ya bağlı onaylar ve runtime kanıtları yeniden değerlendirilir. U1 düzeltmesi #78'de; #83 onu #78 ile birleşince alır.

## #78, #112 ve #117 karşılaştırması, 26 Aralık

- `backend/Dockerfile`, `frontend/Dockerfile` ve `compose.yaml`, #78 (`033c404`) ile #117'de (`84f42c6`) **birebir aynı**.
- #78 ile #83 birleşince `nginx.conf` da #117 ile aynı oluyor. #83 olmadan #78, #117 ile iki dosyada çakışıyor: `nginx.conf` ve `S4-03_RUNTIME.md`.
- #78 + #83, #117'ye çakışmasız ekleniyor. Tek etkisi #117'de eksik olan belge satırları: `.env.example` 7, `README.md` 9 satır.
- #112'nin (`402994c`) #78 + #83'ten tek farkı, `COPY` satırlarının dosyaları tek tek yazması. Backend testleri yalnızca `sis.ts` ve `gradeContract.ts` dosyalarını okuyor; `*.ts` ikisini de kopyalıyor. İmaj bu biçimle `84f42c6`'dan derlendi ve bütün testleri geçti ([rapor](S4_Final_Candidate_Quality_Report.md)).

Karşılaştırma yalnızca yereldedir; hiçbir branch birleştirilmedi ve hiçbir PR kapatılmadı.

## Nihai aday `84f42c6` için adımlar

1. Hosted Playwright: #118'in düzeltilmesi ve Arda'nın yeni HEAD'i onaylaması gerekiyor. Ondan sonra yalnızca bir koşu yapılır; kanıtları Ahmet inceler.
2. Docker derleme ve çalışma kontrolü: tamam ([rapor](S4_Final_Candidate_Quality_Report.md)).
3. SonarQube analizi: tamam, Quality Gate **FAIL** ([rapor](S4_Final_Candidate_Quality_Report.md)).
4. Kaynak değişirse 2 ve 3 yeni SHA ile tekrarlanır.
