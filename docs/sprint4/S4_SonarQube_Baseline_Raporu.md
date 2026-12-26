# Sprint 4: SonarQube baseline raporu

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Analiz tarihi:** 23 Aralık 2026
**Kapsam:** `v0.3.0-mvp`, tam SHA `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69`
**Durum:** İlk, bilgi amaçlı analiz. Kapı değildir. Bulgu değerlendirmeleri Barış'ın ön incelemesidir; Arda ve kod sahipleri henüz onaylamadı.
**İlgili Issue:** [TODO]

## 1. Özet

| | Backend (`sis-backend`) | Frontend (`sis-frontend`) |
| --- | --- | --- |
| Kod satırı | 3030 | 1453 |
| Bulgu | 4 | 5 |
| Security | 1 yüksek, 3 orta | 0 |
| Reliability | 0 | 5 orta |
| Maintainability | 3 düşük (aynı 3 güvenlik bulgusu) | 0 |
| Notlar (Security / Reliability / Maintainability) | D / A / A | A / C / A |
| Security Hotspot | 0 | 0 |
| Tekrar eden kod | %0 | %0 |
| Tahmini düzeltme süresi | 65 dk | 8 dk |
| Maintainability borç oranı | %0,1 | %0 |

**Quality Gate: NOT MEASURED.** "Sonar way" yalnızca yeni kodu ölçer ve ilk analizde yeni kod yoktur; hiçbir koşul değerlendirilmedi. Sonar arayüzündeki durum etiketi PASS olarak kullanılmaz.

## 2. Coverage karşılaştırması

Testler yeniden çalıştırılmadı. [CI çalışması 49369324115](https://github.com/mert494/student-information-system/actions/runs/49369324115) içindeki unit coverage dosyaları kullanıldı; digest'leri analiz günü yeniden doğrulandı.

| | CI raporu | Sonar | Sonuç |
| --- | --- | --- | --- |
| Backend satır | 961/1137, %84,52 | 961/1137, %84,5 | Aynı |
| Backend dal | 424/557, %76,12 | 424/557, %76,1 | Aynı |
| Frontend satır | 385/402, %95,77 | 432/449, %96,2 | **Farklı, nedeni bulundu** |
| Frontend dal | 355/404, %87,87 | 355/404, %87,9 | Aynı |

**Frontend farkı:** `lcov.info` içinde 402 satır kaydı var. 47 satırda yalnızca dal kaydı bulunuyor ve Sonar bunları da sayıyor: 402 + 47 = 449. Dosya bazında bütün değerler bu hesapla aynı. Kapsanmayan satır sayısı iki tarafta da 17. Plandaki "değerler aynı olmalı" ölçütü bu satırda harfiyen sağlanmadı; hariç tutmalar değiştirilmedi. Ekip kapısı için CI'daki %95,77 geçerlidir.

## 3. Finding envanteri

**Değerlendirme durumu, dokuz bulgunun hepsi için aynı:** Barış ön incelemeyi yaptı, sorumlu incelemesi bekliyor. Sonar'daki durumları açık (`OPEN`).

| No | Severity | Kategori | Kural | Kaynak dosya | Ön değerlendirme | İnceleyecek |
| --- | --- | --- | --- | --- | --- | --- |
| B1 | Yüksek | Security | `java:S4502` CSRF koruması kapalı | `backend/src/main/java/com/example/sis/auth/AuthenticationSecurity.java:32` | API oturum çerezi kullanmıyor; istemci token'ı `Authorization: Bearer` başlığıyla ve `credentials: 'omit'` ile gönderiyor. Değişiklik önermiyorum. Çerezle oturuma geçilirse yeniden açılmalı | Arda |
| B2 | Orta | Security (ayrıca Maintainability, düşük) | `java:S2077` birleştirilen SQL | `backend/src/main/java/com/example/sis/api/http/RuntimeLookupService.java:41` | Tablo adı yalnızca iki sabit değer (`academic_term`, `instructor`). Kullanıcı girdisiyle SQL injection yolu görmedim. İki sabit sorguya ayrılırsa bulgu kapanır | Arda |
| B3 | Orta | Security (ayrıca Maintainability, düşük) | `java:S2077` birleştirilen SQL | `backend/src/main/java/com/example/sis/enrollment/persistence/EnrollmentStateReader.java:37` | Eklenen metin sabit ` for share` veya boş; değerler parametreyle veriliyor | Arda |
| B4 | Orta | Security (ayrıca Maintainability, düşük) | `java:S2077` birleştirilen SQL | `backend/src/main/java/com/example/sis/enrollment/persistence/EnrollmentStateReader.java:40` | B3 ile aynı | Arda |
| F1 | Orta | Reliability | `typescript:S9011` düğme türü yazılmamış | `frontend/src/mvp/Management.tsx:113` | Form içindeki düğmenin varsayılanı zaten `submit`. `type="submit"` yazmak yeterli, davranış değişmez | Mert, Azra |
| F2 | Orta | Reliability | `typescript:S9011` düğme türü yazılmamış | `frontend/src/mvp/Management.tsx:125` | F1 ile aynı | Mert, Azra |
| F3 | Orta | Reliability | `typescript:S9011` düğme türü yazılmamış | `frontend/src/mvp/Management.tsx:162` | F1 ile aynı | Mert, Azra |
| F4 | Orta | Reliability | `css:S4656` tekrar eden özellik | `frontend/src/auth/auth.css:70` | `background` aynı blokta iki kez, aynı değerle. Tekrar silinebilir, görünüm değişmez | Azra |
| F5 | Orta | Reliability | `css:S4656` tekrar eden özellik | `frontend/src/auth/auth.css:71` | `color` aynı blokta iki kez, aynı değerle. Tekrar silinebilir | Azra |

Bulguların hiçbirini Sonar'da kapatmadım veya işaretlemedim. Uygulama kodu değişmedi. Bugünkü `develop` (`2df1fa1`) içinde backend ve frontend uygulama kaynakları baseline ile aynı olduğu için dokuz bulgu orada da geçerlidir.

## 4. Sınırlar

- **Kural profili dar.** Kurulu sürümün varsayılanı "Sonar way core": Java'da 263, TypeScript'te 199 kural. "Sonar way extended" (326 ve 252) ve "comprehensive" (608 ve 440) da var. Az bulgu çıkması kodun sorunsuz olduğunu göstermez. Daha geniş profil kullanılacaksa ayrı Sonar projesinde denenmeli; yoksa final karşılaştırması bozulur.
- PostgreSQL entegrasyon testleri ve HTTP sözleşme coverage'ı dahil değil.
- Grade ve Instructor kodu baseline'da yok. Nihai aday `84f42c6` 26 Aralık'ta aynı profille analiz edildi: [rapor](S4_Final_Candidate_Quality_Report.md). Bu belge yalnızca geçmiş kayıttır.
- Dependency analizi bu sürümde çalışmadı (`Dependency analysis skipped`); kütüphane açıkları bu raporda yok.

## 5. Ortam ve kanıt

| | |
| --- | --- |
| Sunucu | SonarQube Community Build 26.12.0.136340, MQR modu, yalnızca `127.0.0.1:9000` |
| Veritabanı | Sonar'a ait PostgreSQL 18.7; UTF-8, SCRAM, dışarı port yok |
| Backend scanner | `sonar-maven-plugin` 5.9.0.7382, yerelde bulunan `eclipse-temurin:21-jdk` (`sha256:c861c938…9656d0`). Planda `21-jdk-jammy` yazıyordu; yeni imaj indirmemek için bu kullanıldı |
| Frontend scanner | SonarScanner CLI 12.5.0.4351_8.5.0 |
| Sonuç | İki scanner da sıfır kodla bitti, analiz uyarısı yok |

Kanıt Barış'ın makinesinde: `sis-sonar-evidence/analysis-f50d76f-20261223` (depoda değil). API çıktıları, scanner logları ve SHA-256 listesi var; loglarda token veya parola yok. Yapılandırma, Arda'nın S3 kararına uygun olarak depoya eklenmedi. Volume'lar korunuyor.
