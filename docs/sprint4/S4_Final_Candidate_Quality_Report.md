# Sprint 4: Nihai aday, SonarQube ve Docker raporu

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 26 Aralık 2026
**Kaynak:** [#117](https://github.com/mert494/student-information-system/pull/117), `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8`, tree `30367d655c34ad8c0803482579765855f17ddb07`
**İstek:** [Mert'in #91 yorumu](https://github.com/mert494/student-information-system/pull/91#issuecomment-8099553371)
**Durum:** Ölçüm raporudur; merge, deployment veya ürün kabulü değildir. Uygulama kodu değiştirilmedi. Bulgu değerlendirmeleri Barış'ın ön incelemesidir.

## 1. Özet

| Alan | Sonuç |
| --- | --- |
| SonarQube analizi | Tamam, tam SHA ile |
| Quality Gate | **FAIL**, backend ve frontend. Nedenler: yeni kodun coverage'ı %80'in altında ve yeni bulgular var |
| Bulgular | Backend 15, frontend 6. Security Hotspot 0, tekrar eden kod %0 |
| Docker derlemesi | **PASS**, iki imaj da cache kullanılmadan derlendi |
| Docker çalışma testi | **PASS**, 52/52 kontrol |

**Mert'in kararı (26 Aralık, mesaj):** Quality Gate sonucu **FAIL** olarak kalır; başarılı veya kabul edilmiş gösterilmez. Analiz ve teknik borç raporu teslim çıktısı olarak tamamlanmıştır. Mevcut kalite kapıları (CI'da %50 satır coverage) değişmez. Coverage eksikleri teknik borçtur (bölüm 5).

## 2. SonarQube yapılandırması

23 Aralık'taki [baseline](S4_SonarQube_Baseline_Raporu.md) ile aynı sunucu, kural profili ve hariç tutmalar kullanıldı.

| | |
| --- | --- |
| Sunucu | SonarQube Community Build 26.12.0.136340, MQR modu, yalnızca `127.0.0.1:9000` |
| İmaj | `sonarqube@sha256:823d10b1fb7b1524c9abd339f13caefbe52a5d1e26f5b3d436099b0aa7e941dc` |
| Veritabanı | Yalnızca Sonar'a ait PostgreSQL 18.7; dışarı port yok |
| Backend scanner | `sonar-maven-plugin` 5.9.0.7382 |
| Frontend scanner | SonarScanner CLI 12.5.0.4351_8.5.0 |
| Kural profili | "Sonar way core": Java 263, TypeScript 199, CSS 30 kural |
| Quality Gate | "Sonar way": yeni kodda coverage en az %80, tekrar en çok %3, yeni bulgu 0 |
| Coverage kaynağı | [CI 51828554901](https://github.com/mert494/student-information-system/actions/runs/51828554901) unit artifact'leri (backend 655, frontend 114 test). ZIP özetleri GitHub ile aynı |

Compose ve scanner dosyaları, [Arda'nın S3 kararına](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800) uygun olarak depoda değil.

| Analiz | Backend | Frontend |
| --- | --- | --- |
| Baseline `f50d76f`, 23 Aralık 2026 | `9195f9d5-e944-47a6-8027-92f62a6f2b78` | `9c0601f6-7d3d-4d90-8f74-ae5bef69e17c` |
| **Nihai aday `84f42c6`, 26 Aralık 2026, 21.01** | `2cd737a6-c6ea-4be6-b0c0-7fb0b5b45aab` | `e8fc7828-1495-4b0f-bf5f-c6aec0b1e5f0` |

## 3. Ölçümler

Baseline yalnızca karşılaştırma içindir.

| | Backend: baseline | Backend: nihai | Frontend: baseline | Frontend: nihai |
| --- | --- | --- | --- | --- |
| Kod satırı | 3030 | **3995** | 1453 | **2266** |
| Bulgu | 4 | **15** | 5 | **6** |
| Vulnerability | 4 | **10** | 0 | **0** |
| Security Hotspot | 0 | **0** | 0 | **0** |
| Reliability bulgusu | 0 | **4** (hepsi test kodunda) | 5 | **6** |
| Notlar (Security / Reliability / Maintainability) | D / A / A | **D / D / A** | A / C / A | **A / C / A** |
| Tahmini düzeltme süresi, bütün bulgular | 65 dk | **215 dk** | 8 dk | **28 dk** |
| Maintainability borcu | 60 dk, %0,1 | **190 dk, %0,2** | 0 | **0** |
| Satır coverage | %84,5 | **%68,7** | %96,2 | **%69,7** |
| Dal coverage | %76,1 | **%61,5** | %87,9 | **%65,8** |
| Tekrar eden kod | %0 | **%0** | %0 | **%0** |

CI'daki değerler backend'de aynı: satır 1167/1699, dal 634/1031. Frontend'de CI satır coverage'ı 459/668, yani **%68,71**. Sonar yalnızca dal kaydı olan 85 satırı da saydığı için 753 satır üzerinden hesaplıyor. İki taraf da CI'daki %50 kapısını geçiyor.

## 4. Quality Gate

| Koşul | Sınır | Backend | Frontend |
| --- | --- | --- | --- |
| Yeni kodda coverage | en az %80 | **%41,7, FAIL** | **%31,1, FAIL** |
| Yeni kodda tekrar | en çok %3 | %0, PASS | %0, PASS |
| Yeni bulgu | 0 | **11, FAIL** | **1, FAIL** |
| **Sonuç** | | **FAIL** | **FAIL** |

**Sonuç "yeni kod" tarihine bağlı mı?** Sonar yeni kodu 23 Aralık'taki baseline analizinden başlatıyor; o tarihten önce commit edilen Grade kodu bu hesaba girmiyor. Bu yüzden ayrı iki yerel Sonar projesinde başlangıç, `v0.3.0-mvp`'nin commit tarihi yapıldı. Sonuç değişmedi: backend %40,0 ve 11 bulgu, frontend %31,2 ve 1 bulgu, ikisi de **FAIL**.

## 5. Bulguların sınıflandırması

Önem derecesi iki ayrı sütunda: Sonar'ın verdiği derece ve kod okunarak belirlenen gerçek risk. Risk, kodun kim tarafından ve hangi girdiyle çalıştırılabildiğine göre verildi. **Bu, Barış'ın değerlendirmesidir;** güvenlik bulgularının son kararı Arda'nındır.

### 12 yeni bulgu

| Gerçek risk | Güvenlik | Ürün hatası | Test kodu | Toplam |
| --- | --- | --- | --- | --- |
| Kritik veya yüksek | 0 | 0 | 0 | **0** |
| Orta | 0 | 0 | 0 | **0** |
| Düşük | 6 | 1 | 5 | **12** |

Bu 12 bulgu içinde acil güvenlik düzeltmesi veya ciddi ürün hatası bulmadım. Tahmini toplam düzeltme süresi 170 dakika.

| Sıra | Bulgu | Sonar derecesi | Gerçek risk | Gerekçe | Öneri |
| --- | --- | --- | --- | --- | --- |
| 1 | `java:S2077`, `GradeService.java:45` | Security, orta | Düşük | HTTP üzerinden ulaşılan tek yeni SQL bulgusu, bu yüzden ilk sırada. Eklenen metin yalnızca sabit ` for update` veya boş; kayıt numarası parametreyle veriliyor | Arda doğrulasın. İki sabit sorguya ayrılırsa kapanır |
| 2 | `java:S2077`, `DemoAdminV7Locks.java:18` | Security, orta | Düşük | Rol adı veritabanının `current_user` değerinden geliyor ve çift tırnaklar kaçırılıyor. Ürün kodunda çağıran yok, yalnızca testler kullanıyor | Arda doğrulasın |
| 3 | `java:S2077`, `DemoAdminV7Locks.java:17` | Security, orta | Düşük | Tablo adları koddaki sabit listeden. 2. sıradaki gibi yalnızca testler kullanıyor | Arda doğrulasın |
| 4–6 | `java:S2077`, `InitialAdminBootstrap.java:65,70,73` | Security, orta | Düşük | Tablo adları sabit. Sınıf yalnızca web dışı `operator` profilinde yükleniyor; `demo-admin` yolu kapalı ve bu satırları yalnızca testler çağırıyor. **Yol açılmadan önce yeniden incelenmeli** | Arda doğrulasın |
| 7 | `typescript:S8786`, `gradeClient.ts:50` | Reliability, orta | Düşük | Regex yalnızca `baseUrl` ayarına uygulanıyor. Üç çağıran da bu ayarı vermiyor, değer boş. Yavaşlama ancak on binlerce `/` içeren bir ayarla oluşuyor | Regex yerine basit döngü |
| 8–9 | `java:S5783`, `MigrationLeaseTest.java:59,60` | Reliability, yüksek | Düşük (test) | Test yalnızca hata türüne bakıyor; hazırlıktaki bir `SQLException` da testi geçirebilir | Hazırlık lambda dışına alınsın, `55000` kodu da kontrol edilsin |
| 10 | `java:S5783`, `MigrationLeaseTest.java:56` | Reliability, yüksek | Düşük (test) | Test hata kodunu da karşılaştırıyor | Hazırlık lambda dışına alınsın |
| 11 | `java:S5783`, `MigrationLeasePersistenceCheck.java:90` | Reliability, yüksek | Düşük (test) | Hata kodu ve mesaj da kontrol ediliyor | İki çağrı ayrılsın |
| 12 | `java:S2699`, `MigrationLeaseTest.java:50` | Maintainability, en yüksek (blocker) | Düşük (test) | Test, hata çıkmamasını denetliyor; açık bir assertion yok | `assertDoesNotThrow` eklensin |

8–12 arasındaki testleri Barış yazdı; bu değerlendirmeyi Ahmet'in de incelemesi uygun olur.

**Sonar kayıtları.** Sıra numaraları yukarıdaki tabloyla aynı. Dereceler Sonar'ın kendi değerleridir. 21 bulgunun tamamı: [`S4_Sonar_Issues_84f42c6.json`](S4_Sonar_Issues_84f42c6.json). Ham dökümden yalnızca `author` alanı (commit e-postası) çıkarıldı; hiçbir bulgunun durumu değiştirilmedi.

| Sıra | Bulgu | Sonar issue kimliği | Derece (impact) | Eski ölçek |
| --- | --- | --- | --- | --- |
| 1 | `java:S2077`, `GradeService.java:45` | `1b51e74d-5a3c-4a2b-836d-f4fca5196c23` | Security MEDIUM, Maintainability LOW | MAJOR |
| 2 | `java:S2077`, `DemoAdminV7Locks.java:18` | `02d3a9fc-5ba4-4564-9643-542bfa177a86` | Security MEDIUM, Maintainability LOW | MAJOR |
| 3 | `java:S2077`, `DemoAdminV7Locks.java:17` | `2bf671a4-9115-4a92-b0a5-6489a919f4bd` | Security MEDIUM, Maintainability LOW | MAJOR |
| 4 | `java:S2077`, `InitialAdminBootstrap.java:65` | `b7207d6c-8bc4-421a-a3f4-8c1289b2fa1e` | Security MEDIUM, Maintainability LOW | MAJOR |
| 5 | `java:S2077`, `InitialAdminBootstrap.java:70` | `1ca4902c-92a8-4cee-8b55-2aebd087f18a` | Security MEDIUM, Maintainability LOW | MAJOR |
| 6 | `java:S2077`, `InitialAdminBootstrap.java:73` | `549b1f39-2f72-4be8-adbf-a4c374a8ab94` | Security MEDIUM, Maintainability LOW | MAJOR |
| 7 | `typescript:S8786`, `gradeClient.ts:50` | `51e29a9d-3027-4f8e-b788-5636855a9c68` | Reliability MEDIUM | MAJOR |
| 8 | `java:S5783`, `MigrationLeaseTest.java:59` | `26271531-74ea-4bc9-a992-8f950aa78bc8` | Reliability HIGH | CRITICAL |
| 9 | `java:S5783`, `MigrationLeaseTest.java:60` | `c2e2d57a-d585-4f20-bece-ba3240916e36` | Reliability HIGH | CRITICAL |
| 10 | `java:S5783`, `MigrationLeaseTest.java:56` | `219c67c0-59d5-41d2-89bf-076bab3b455f` | Reliability HIGH | CRITICAL |
| 11 | `java:S5783`, `MigrationLeasePersistenceCheck.java:90` | `68b77d17-45a1-4110-9670-daf8ef6fe90c` | Reliability HIGH | CRITICAL |
| 12 | `java:S2699`, `MigrationLeaseTest.java:50` | `7f51fcac-e75e-4a32-ae27-8003deb50ebd` | Maintainability BLOCKER | BLOCKER |

### Baseline'dan kalan 9 bulgu

| Sıra | Bulgu | Sonar derecesi | Gerçek risk | Not | Kim |
| --- | --- | --- | --- | --- | --- |
| 1 | `java:S4502` CSRF koruması kapalı, `AuthenticationSecurity.java:32` | Security, **yüksek** | Düşük, bugünkü tasarımda | Oturum çerezi yok, token `Authorization` başlığında. **Çereze geçilirse risk yükselir** | Arda |
| 2 | `java:S2077`, `RuntimeLookupService.java:43`, `EnrollmentStateReader.java:37,40` | Security, orta | Düşük | HTTP üzerinden ulaşılıyor, ama eklenen metin sabit | Arda |
| 3 | `typescript:S9011`, `Management.tsx:113,125,162` | Reliability, orta | Düşük | `type="submit"` yazmak yeterli | Mert, Azra |
| 4 | `css:S4656`, `auth.css:70,71` | Reliability, orta | Düşük | Görünüm değişmeden silinebilir | Azra |

### Hazırlanan düzeltmeler (27 Aralık)

Mert/Codex altı yama grubu [paylaştı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8107967354). Bu bölümdeki tablo o devir anını gösterir; bugünkü durum aşağıda, "`148f648` ara analizi ve `02d3a9fc` kararı" başlığında. **`84f42c6` için sonuç değişmedi:** 21 bulgu, Quality Gate **FAIL**.

| Grup | İçerik | Kapatması beklenen bulgu | İnceleyen |
| --- | --- | --- | --- |
| 01 | Test hazırlığının lambda dışına alınması | 5 yeni (8–12. sıra) | Ahmet |
| 02 | Backend SQL metinlerinin sabitlenmesi | 5 yeni (1. ve 3–6. sıra), 3 eski | Arda, Ahmet |
| 03 | `gradeClient.ts` regex'i yerine döngü | 1 yeni (7. sıra) | Ahmet |
| 04 | Not ekranları için testler | Yok; coverage için | Ahmet |
| 05 | `type="submit"` | 3 eski | Ahmet |
| 06 | Çerez ve bearer sınırı testi | Yok; `java:S4502` açık kalır | Arda, Ahmet |

**Barış'ın denetimi:** Altı yamanın SHA-256 değeri yorumdakiyle aynı. Hepsi #120'nin `405a49de31ef53df4eb2eca3df31e90a1ed39d96` HEAD'ine tek tek ve birlikte çakışmadan uygulanıyor. Bulgu kimlikleri dökümle eşleşiyor: 17 bulgu için yama var, 4 bulgu açık. Devir anında yamalı kaynakta test ve Sonar analizi çalıştırılmamıştı; sonradan `148f648` üzerinde yapıldı.

**Devir anında yaması olmayan 4 bulgu:**

- `java:S2077`, `DemoAdminV7Locks.java:18` (`02d3a9fc…`): **yeni kod sayıldığı için, açık kaldıkça coverage %80'e çıksa da backend Quality Gate FAIL kalır.** Düzeltmesi sonradan #121 olarak açıldı; ayrıntı aşağıda.
- `java:S4502`, `AuthenticationSecurity.java:32`: eski kod, Arda'nın kararı.
- `css:S4656`, `auth.css:70,71`: eski kod. Düzeltmesi #84'te, o PR bu kapanışın dışında.

### `148f648` ara analizi ve `02d3a9fc` kararı (27 Aralık)

**Ara analiz.** Yamaları içeren inceleme adayı `148f6487ac01c039df4509a630385977ea53448f` [ölçüldü](https://github.com/mert494/student-information-system/pull/91#issuecomment-8119691230): önceki 21 bulgunun 17'si giderildi, #120'nin testinde 2 yeni bulgu çıktı. Frontend kapısı PASS, backend kapısı **FAIL**; tek neden 3 yeni bulgu. Bu aday nihai sürüm değildir.

**Karar.** Arda, rolü `select set_config('role', :role, true)` ile geri yüklemeyi [mimari yön olarak kabul etti](https://github.com/mert494/student-information-system/pull/91#issuecomment-8124080587) ve altı doğrulama istedi. Bu, exact-HEAD onayı veya bulgunun kapandığı beyanı değildir. Düzeltme Mert/Codex'in [#121](https://github.com/mert494/student-information-system/pull/121) PR'ında: `ee57ba1ab4ead4ca8705ce7b47a6fa146ce4e449`, ürün kodunda tek satır. Aşağıdaki durumlar Barış'ın değerlendirmesidir; kabul kararı Arda'nındır.

| Arda'nın istediği | Durum | Dayanak |
| --- | --- | --- |
| 1. Java/JDBC ile gerçek PostgreSQL 18.7 | Karşılandı | `DemoAdminV7RoleRestoreCheck` 8/8: Mert, Ahmet (Windows) ve Barış (Linux) ayrı ayrı çalıştırdı |
| 2. Normal, tırnaklı, boşluklu, SQL'e benzeyen ve üyelik dışı rol | Karşılandı | Aynı test; üyelik dışı rol `42501` ile reddediliyor |
| 3. Önceki rolün kaydı, COMMIT ve ROLLBACK | Karşılandı | Aynı test |
| 4. Yetkisiz geçişin reddi, yeni üyelik olmaması | Karşılandı | Aynı test; Barış'ın yerel denemesinde provisioning öncesi ve sonrası üyelikler aynı |
| 5. E6 lease, 12 kilit, provisioning ve hata yolları | **Kısmen** | Kilitler, provisioning ve rollback geçti. Yeni iki hesapla lease ve provisioning birlikte kanıtlanmadı: güvenlik testleri 78/79 **FAIL** (F120-1) |
| 6. Tam kaynakta Sonar analizi | **Deneme yapıldı** | Bulgu `ee57ba1` üzerinde kapandı; resmî projede nihai SHA ile tekrarlanacak |

**Onaylı rol şartı.** `DemoAdminV7Locks.acquire` rol adını kendisi denetlemiyor; denetimi aynı transaction içinde `DemoAdminV7Guard` yapıyor, hem kilitlerden önce hem de rol geri yüklendikten sonra. #121'de bunu provisioning yolunda gösteren test yok. Barış geçici bir kopyada denedi, 13/13 PASS:

| Deneme | Sonuç |
| --- | --- |
| Provisioning onaysız bir rolle başlıyor | Kilitlerden önce reddedildi, kayıt yazılmadı |
| Rol ilk denetimden sonra değişiyor, `acquire` onaysız rolü geri yüklüyor (iki farklı rol) | İkinci denetim reddetti, kayıt yazılmadı |
| Boş değer, var olmayan rol, sonuna SQL eklenmiş ad | PostgreSQL reddetti (`22023`) |
| Üyesi olunmayan rol | PostgreSQL reddetti (`42501`) |
| `none` | **Kabul edildi**, oturum hesabına döndü. Bu ad PostgreSQL'de ayrılmış olduğundan `current_user` değeri olamaz; yani `acquire` bunu üretemez |

Arda'dan beklenen: denetimin yalnızca `DemoAdminV7Guard` içinde olması yeterli mi, yoksa `acquire` da onaylı rolü ayrıca denetlesin mi? İlk iki denemenin #121'e test olarak eklenmesi önerilir.

**Sonar denemesi.** Resmî `sis-backend` projesine değil, ayrı kontrol projesine yazıldı. Kontrol projesinde `02d3a9fc` bulgusunun karşılığı `591ee12d-9f9e-431a-8e55-2a90de52f67c`.

| Kaynak | `DemoAdminV7Locks.java` | Yeni bulgu | Kontrol projesinde kapı |
| --- | --- | --- | --- |
| `ee57ba1` (tam SHA) | Bulgu CLOSED/FIXED | 2 (`java:S5783`, #120'nin testi) | FAIL |
| `ee57ba1` + #120'deki `0f9bde6` test düzeltmesi (yayımlanmamış birleşim) | CLOSED/FIXED | 0 | OK |

İkinci satır **nihai PASS değildir**: kaynak yayımlanmış bir SHA değil, coverage verisi `148f648` analizinden geliyor ve 78/79 FAIL olan güvenlik testlerini içeriyor, kontrol projesinin yeni kod başlangıcı da farklı. Yalnızca, bu iki düzeltme birleşince backend'de yeni bulgu kalmadığını gösterir. Resmî kayıtta `02d3a9fc` hâlâ OPEN.

### Teknik borç: coverage

Mert'in kararıyla teknik borç olarak kaydedildi. Güvenlik düzeltmelerinden sonra süre kalırsa anlamlı testler yazılır; yalnızca yüzdeyi yükseltmek için test yazılmaz.

| Sıra | Eksik | Coverage | Durum | Önerilen test |
| --- | --- | --- | --- | --- |
| 1 | `GradeEntryPanel.tsx` | 22/72 satır | Gerçek eksik | 409 ve 428 sonrası kilit, düzeltme gerekçesi, 0–100 ve iki ondalık sınırı |
| 2 | `InstructorGradesWorkspace.tsx` | 1/86 satır | Gerçek eksik | Ders ve öğrenci seçimi, 403 ve boş liste |
| 3 | `StudentGradesView.tsx` | 1/27 satır | Gerçek eksik | Yayımlanmış not, boş liste, hata |
| 4 | `GradeService.java` | 0/85 satır | Ölçüm eksiği | PostgreSQL testleri bu kodu çalıştırıyor ve CI'da geçti; o job coverage üretmiyor. Yeni test değil, coverage kaydı gerekiyor |

İlk üç ekranı şu an yalnızca Playwright senaryoları deniyor; yerelde geçtiler, hosted koşu **NOT RUN**.

### Sınıflandırmanın sınırları

- Kod okunarak yapıldı; sızma testi yapılmadı. "Düşük" demek, bulgunun kapatıldığı anlamına gelmez.
- Sonar'da hiçbir bulgu elle kapatılmadı veya "kabul edildi" olarak işaretlenmedi. Bu PR uygulama kodunu değiştirmez.
- Sonuçlar yalnızca `84f42c6` için geçerlidir. Aday SHA değişirse SonarQube analizi ve etkilenen Docker kontrolleri yeni kaynakta tekrarlanır. Yeni nihai SHA henüz seçilmedi. [Daha önce bildirilen](https://github.com/mert494/student-information-system/pull/91#issuecomment-8100740920) yerel aday `66c2965` yayımlanmadı ve ölçülmedi; içerdiği #84, #85 ve #97 [bu kapanışın dışında](https://github.com/mert494/student-information-system/pull/117#issuecomment-8103566036).

## 6. Docker derlemesi

Temiz bir klondan, `docker compose build --no-cache` ile yapıldı. Yalnızca Maven ve npm indirme cache'i kullanıldı.

| İmaj | ID | Boyut | Kullanıcı |
| --- | --- | --- | --- |
| Backend | `sha256:7ec2ac574e0aaab59c0f543290bb8c16284d91270efb3b26e24e45cdb5c5e85d` | 158 MB | 10001 |
| Frontend | `sha256:be591b0a59bfa2c2bd5d21930b38acaa0fb235a882e2e5145e8f4903f46a137b` | 29 MB | 101 |

- Backend derlemesinde 655 unit test ve 13 sözleşme testi geçti, atlanan yok. Coverage kapısı geçti.
- Frontend derlemesinde 114 test geçti, `nginx -t` başarılı.

**İlk deneme başarısızdı.** Kaynağı `umask 077` ile hazırlamıştım; `nginx.conf` 600 izinle kopyalandı ve root olmayan nginx dosyayı okuyamadı. Normal izinlerle (644) aynı SHA sorunsuz derlendi. Dockerfile kaynak dosyanın iznine bağlı kalıyor; `COPY --chmod=0644` bunu giderir. Öneridir, uygulanmadı.

## 7. Docker çalışma testi

Adayın kendi `compose.yaml` dosyası kullanıldı; yalnızca imaj adları değiştirildi. Ayrı proje, boş volume ve sentetik veriyle, istekler frontend portundan gönderildi. **52/52 PASS.**

| Alan | Sonuç |
| --- | --- |
| Açılış | Üç container da healthy; çalışan imajlar bölüm 6'dakilerle aynı; V1–V7 uygulandı |
| Proxy ve başlıklar | Güvenlik başlıkları birer kez; bilinmeyen yol 404; 1 MiB üstü istek 413 |
| Kimlik ve yetki | Beş sentetik hesap giriş yaptı; yanlış parola ve kimliksiz istek 401; yetkisiz rol 403 |
| Kayıtlar | Ders ve öğrenci oluşturma, öğrenci güncelleme, derse kayıt; tekrarlar 409 |
| Notlar | Taslak, yayımlama, düzeltme; öğrenci yalnızca yayımlanan notu görüyor; eski sürüm 409, sürümsüz istek 428 |
| INACTIVE ders | Dört işlem de 403 ve veritabanı değişmedi; yayımlanmış not görünmeye devam etti |
| Kalıcılık | Backend yeniden başlatma, bütün container'ları yeniden oluşturma ve veritabanı kesintisi sonrası veri aynı |
| Güvenlik | Root olmayan kullanıcı, salt okunur dosya sistemi, yalnızca `127.0.0.1` portları; loglarda ve imajlarda parola, anahtar veya token yok |

## 8. Sınırlar

- **Compose varsayılanı uygulamayı superuser hesapla çalıştırıyor** ve PostgreSQL portunu `127.0.0.1`'de açıyor. Onaylanan iki hesaplı düzen ([envanter](S4-04_Resource_Inventory.md), bölüm 10) bu imajlarla denenmedi.
- Hesaplar, dönem, ders açılışı ve iki ders kaydı SQL ile eklendi; provisioning CLI kapalı.
- Tarayıcı testi değildir. Hosted Playwright **NOT RUN**.
- Tek makinede yapıldı. PostgreSQL entegrasyon testleri burada tekrarlanmadı; CI'da geçti.
- Kural profili dar ve bağımlılık açıkları taranmadı. Az bulgu, kodun sorunsuz olduğunu göstermez.

**Kanıt:** Barış'ın makinesinde `sis-final-evidence-84f42c6-20261226` (59 dosya ve `SHA256SUMS`; depoda değil). Parola ve token taraması temiz. Test container'ları ve volume'u silindi, iki imaj saklandı; önceki container ve volume'lar değişmedi.
