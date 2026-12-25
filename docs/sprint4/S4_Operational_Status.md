# Sprint 4: Operasyon durumu, 25 Aralık 2026

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Kapsam:** Güncel durum. Merge, deployment, gerçek kaynak oluşturma ve provisioning CLI için onay yok; hiçbiri yapılmadı.

| Alan | Hazır olan | Eksik | Kimden bekleniyor? |
| --- | --- | --- | --- |
| Hosted Playwright | Workflow altıncı senaryoyu zorunlu tutuyor, trace kapalı, artifact'te sunucu bilgisi yok. Aday `56f9962` yerelde 6/6 ([rapor](S4-06_Hosted_Runner_Evaluation.md)) | Hosted koşu **NOT RUN**, F105-2 açık | Mert: nihai SHA ve çalıştırma onayı. Arda workflow'un güvenlik yapısını `b7ed97e` için [onayladı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) |
| Backup/restore | Ahmet aracı `597b641` için onayladı. 8 ölçümde yedekten doğrulanmış servise 13–33 sn; veri ve yetkiler aynı ([plan](https://github.com/mert494/student-information-system/blob/fix/s4-14-backup-v7/docs/sprint4/S4-14_Backup_Restore_Plan.md), #106) | #110 denetiminin gerçek geri yüklemeye bağlanması (Arda [şart koştu](https://github.com/mert494/student-information-system/pull/106#issuecomment-8048393871)), zamanlanmış yedek, makine dışı kopya | Arda: [#113](https://github.com/mert494/student-information-system/pull/113) incelemesi (F110-1), sonra Barış bağlar. Ahmet: değişen araç (F106-1). Mert ve Nurefşan: B-K2, B-K4 |
| RTO ≤ 4 saat | Yalnızca **teknik** süre ölçüldü: 13–33 sn | **Operasyonel kabul yok.** Fark etme, karar ve yedeği getirme süresi | Gerçek ortam |
| RPO ≤ 24 saat | 12 saatlik plan [PO'ya uygun](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822); mekanizma kısaltılmış aralıkla denendi | **Operasyonel kabul yok.** Gerçek zamanlamayla işletme kaydı | B-K4 |
| Deployment | Ön koşullar, geri dönüş ve kontrol listeleri; geri dönüş yolları denendi ([belge](S4_Deployment_Readiness.md)) | 10 ön koşul açık. #78 için tek satırlık düzeltme hazır ve denendi; [#112](https://github.com/mert494/student-information-system/pull/112) ile aynı satırda çakışıyor (U1) | Mert, Arda |
| E3 ve E5 | İhtiyaç, maliyet ve güvenlik raporu; kaynak, port, volume ve ağ planı ([envanter](S4-04_Resource_Inventory.md), bölüm 8 ve 9) | Kaynaklar ve gerçek değerler. Arda iki hesabı [onayladı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) ve düzen yerelde çalıştı; fingerprint kaynağı uygulama hesabını tanımıyor (envanter, bölüm 10) | Mert: oluşturma izni ve fingerprint kaynağı (#101). Arda: hesap adı ve değerlerin onayı |
| E6 migration kilidi | [#108](https://github.com/mert494/student-information-system/pull/108)'de; Arda [onayladı](https://github.com/mert494/student-information-system/pull/108#issuecomment-8047420727), Ahmet Windows'ta [doğruladı](https://github.com/mert494/student-information-system/pull/108#pullrequestreview-6501462846) | Nihai kaynakta tekrar | Mert |
| SonarQube | İlk yerel analiz 23 Aralık'ta yapıldı ([plan](S4_SonarQube_Community_Build_Plan.md)) | Raporun yayımlanması; nihai SHA **NOT RUN** | Barış; nihai SHA için Mert |
| Docker runbook | Komutlar tüm sistemle denendi ([runbook](S4_Docker_Runbook.md)) | #78 kabulü | Arda, Ahmet |

## Normal CI

Her PR'ın tam HEAD'indeki son koşu, 25 Aralık'ta okundu. Bu belgeyi içeren commit, #91 satırındaki HEAD'den yenidir.

| PR | Head | Koşu | Sonuç | Not |
| --- | --- | --- | --- | --- |
| [#91](https://github.com/mert494/student-information-system/pull/91) | `87cc224` | [51675225482](https://github.com/mert494/student-information-system/actions/runs/51675225482) | 12/12 | Bu belgeler |
| [#94](https://github.com/mert494/student-information-system/pull/94) | `865133d` | [51450076039](https://github.com/mert494/student-information-system/actions/runs/51450076039) | 13/13 | Backend tabanı |
| [#98](https://github.com/mert494/student-information-system/pull/98) | `22c36ed` | [51393727653](https://github.com/mert494/student-information-system/actions/runs/51393727653) | 12/12 | Anonim ürün testi |
| [#103](https://github.com/mert494/student-information-system/pull/103) | `49f4f49` | [51614017512](https://github.com/mert494/student-information-system/actions/runs/51614017512) | 14/14 | Migration kilidi; içeriği #108'de |
| [#104](https://github.com/mert494/student-information-system/pull/104) | `5d33f53` | [51663664894](https://github.com/mert494/student-information-system/actions/runs/51663664894) | 12/12 | Arayüz; birleşik ve bağımsız test kanıtı bekleniyor |
| [#105](https://github.com/mert494/student-information-system/pull/105) | `e4f88b3` | [51603065106](https://github.com/mert494/student-information-system/actions/runs/51603065106) | 12/12 | Grade E2E; F105-2 açık |
| [#106](https://github.com/mert494/student-information-system/pull/106) | `74bd47f` | [51675231217](https://github.com/mert494/student-information-system/actions/runs/51675231217) | 12/12 | Backup/restore aracı; uçtan uca kabul değil ([Arda](https://github.com/mert494/student-information-system/pull/106#issuecomment-8048393871)) |
| [#107](https://github.com/mert494/student-information-system/pull/107) | `4a87556` | [51662172442](https://github.com/mert494/student-information-system/actions/runs/51662172442) | 13/13 | F94-8; Arda onayladı |
| [#108](https://github.com/mert494/student-information-system/pull/108) | `e2bca35` | [51662212774](https://github.com/mert494/student-information-system/actions/runs/51662212774) | 15/15 | Migration kilidi onaylı. INACTIVE kuralı eksik, [teslimi engelliyor](https://github.com/mert494/student-information-system/pull/108#issuecomment-8048392351) |
| [#109](https://github.com/mert494/student-information-system/pull/109) | `23b2690` | [51662231256](https://github.com/mert494/student-information-system/actions/runs/51662231256) | 12/12 | Test aracı düzeltmesi; Arda onayladı, F105-3 kapandı |
| [#110](https://github.com/mert494/student-information-system/pull/110) | `9d8658b` | [51662252361](https://github.com/mert494/student-information-system/actions/runs/51662252361) | 15/15 | F110-1 açık; Arda [değişiklik istiyor](https://github.com/mert494/student-information-system/pull/110#issuecomment-8048393072) |
| [#111](https://github.com/mert494/student-information-system/pull/111) | `0e08a78` | [51825653631](https://github.com/mert494/student-information-system/actions/runs/51825653631) | 15/15 | INACTIVE kuralı; inceleme bekliyor |
| [#112](https://github.com/mert494/student-information-system/pull/112) | `402994c` | [51825656169](https://github.com/mert494/student-information-system/actions/runs/51825656169) | 12/12 | Dockerfile için #78'deki düzeltmenin alternatifi (U1) |
| [#113](https://github.com/mert494/student-information-system/pull/113) | `5d9f7dd` | [51825658840](https://github.com/mert494/student-information-system/actions/runs/51825658840) | 15/15 | F110-1 düzeltmesi; inceleme bekliyor |
| [#114](https://github.com/mert494/student-information-system/pull/114) | `6ab989f` | [51825660568](https://github.com/mert494/student-information-system/actions/runs/51825660568) | 15/15 | F108 belgeleri |
| [#115](https://github.com/mert494/student-information-system/pull/115) | `366eadf` | [51825664730](https://github.com/mert494/student-information-system/actions/runs/51825664730) | 15/15 | Altıncı Grade senaryosu; inceleme bekliyor |
| [#116](https://github.com/mert494/student-information-system/pull/116) | `56f9962` | [51825667323](https://github.com/mert494/student-information-system/actions/runs/51825667323) | 15/15 | Birleşik aday; nihai SHA onayı yok |

#91, #98, #101, #105 ve #106'daki kırmızı kayıtlar, yeni koşu başlayınca iptal edilen eski koşulardır. #86, #87 ve #88 bilerek başarısız olan kontrollerdir. #80 hâlâ 10/12: Maven Central 18 Aralık'ta 429 vermişti; #82 bunu `develop`'ta çözdü.

**Bu job'lar tarayıcıda ürün testi çalıştırmaz ve Docker imajı derlemez.** U1 bu yüzden CI'da görünmedi.

## Hosted ürün testleri

Normal CI'dan ayrı raporlanır.

| Test | SHA | Koşu | Sonuç |
| --- | --- | --- | --- |
| Anonim, 2 senaryo | Nihai SHA yok | — | **NOT RUN** |
| Grade, 6 senaryo | Nihai SHA yok | — | **NOT RUN** |

## Artifact ve gizli bilgi kontrolü

#91'den #110'a kadar olan 11 koşunun 120 artifact'i indirildi (#111–#116'nınkiler indirilmedi):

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

#78, #80, #81 ve #83 `develop`'un 8 commit gerisinde. #83'ü Ahmet ve Arda `56fd54a` için onayladı; #78'in güncel SHA'sı (`05090da`) için onay yok. Güncellenirlerse SHA değişir; SHA'ya bağlı onaylar ve runtime kanıtları yeniden değerlendirilir. U1 düzeltmesi de bu branch'lerde gerekir.

## Nihai SHA belli olunca

1. CI job'ları, cache satırları ve artifact'ler aynı yöntemle kontrol edilir.
2. Onay alınınca hosted Playwright çalıştırılır.
3. İmajlar o SHA'dan derlenir, runtime ve geri yükleme kontrolleri tekrarlanır.
4. SonarQube analizi o SHA ile yapılır.
