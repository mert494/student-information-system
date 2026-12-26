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

Quality Gate CI'da zorunlu değildir (Mert, 19 Aralık). Sonuç yine de FAIL olarak raporlanır; kabul edilip edilmeyeceği ekip kararıdır.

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

## 5. Kalan bulgular, öncelik sırasıyla

Baseline'daki 9 bulgunun hepsi hâlâ açık. 12 yeni bulgu var.

| Öncelik | Konu | Yer | Ön değerlendirme | Kim |
| --- | --- | --- | --- | --- |
| 1 | Yeni Grade ekranlarında unit test eksik | `InstructorGradesWorkspace.tsx` 1/86, `GradeEntryPanel.tsx` 22/72, `StudentGradesView.tsx` 1/27 satır | Gerçek eksik. Bu ekranları şu an yalnızca Playwright senaryoları deniyor; hosted koşu **NOT RUN** | Mert, Ahmet |
| 1 | Grade servisinin coverage'ı ölçülmüyor | `GradeService.java` 0/85 satır | PostgreSQL testleri (`grade-persistence-it`) bu kodu çalıştırıyor ve CI'da geçti, ama o job coverage üretmiyor. Ölçüm eksikliği, test yokluğu değil | Barış, Arda |
| 2 | `java:S4502` CSRF kapalı (yüksek), 1 bulgu | `AuthenticationSecurity.java:32` | Oturum çerezi yok, token `Authorization` başlığında. Çereze geçilirse yeniden açılmalı | Arda |
| 2 | `java:S2077` birleştirilen SQL (orta), 9 bulgu | `InitialAdminBootstrap.java:65,70,73`, `DemoAdminV7Locks.java:17,18`, `GradeService.java:45`, `RuntimeLookupService.java:43`, `EnrollmentStateReader.java:37,40` | Eklenen metin sabit tablo veya rol adı, sabit kilit ifadesi ya da tırnaklanmış `current_user`. Kullanıcı girdisi yolu görmedim | Arda |
| 3 | `java:S5783` 4, `java:S2699` 1 (test kodu) | `MigrationLeaseTest.java:50,56,59,60`, `MigrationLeasePersistenceCheck.java:90` | Ürünü etkilemez. 59 ve 60. satırlar yalnızca hata türüne bakıyor; test hazırlığındaki bir hata da testi geçirebilir. Düzeltilmeli | Barış |
| 3 | `typescript:S8786` yavaş regex (orta) | `gradeClient.ts:50` | Yalnızca `baseUrl` ayarına uygulanıyor, kullanıcı girdisine değil | Mert |
| 4 | `typescript:S9011` düğme türü, 3 bulgu | `Management.tsx:113,125,162` | `type="submit"` yazmak yeterli | Mert, Azra |
| 4 | `css:S4656` tekrar eden özellik, 2 bulgu | `auth.css:70,71` | Görünüm değişmeden silinebilir | Azra |

Sonar'da hiçbir bulgu kapatılmadı veya "kabul edildi" olarak işaretlenmedi. Düzeltme yapılırsa SHA değişir; bu rapordaki sonuçlar yalnızca `84f42c6` için geçerlidir.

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
