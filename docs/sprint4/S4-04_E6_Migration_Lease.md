# S4-04 E6: Migration kilidi

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 23 Aralık 2026
**Durum:** Aday. Arda'nın teknik onayı ve Ahmet'in bağımsız QA tekrarı bekleniyor. Provisioning CLI kapalıdır; bu değişiklik onu açmaz.
**Dayanak:** Arda'nın [PR #92 incelemesi](https://github.com/mert494/student-information-system/pull/92), E6. Uygulama için ayrı Issue: [TODO]

## Amaç

Migration ile admin provisioning aynı anda çalışmamalı. Migration'ın bağlantısı koparsa kilit, çalışan bir DDL varken açılmamalı.

## Tasarım

1. Flyway kendi bağlantılarını açar, uygulama havuzunu kullanmaz.
2. Her Flyway bağlantısı, başka komut çalıştırmadan önce `(0x534953,1)` üzerinde **paylaşımlı oturum kilidi** alır.
3. Provisioning aynı anahtarda **özel transaction kilidi** alır (`InitialAdminBootstrap`, değişmedi). İkisi birbirini dışlar.
4. Kilit, DDL'i çalıştıran oturuma aittir. Oturum koparsa hem DDL geri alınır hem kilit bırakılır; ayrı bir "kilit bağlantısı" yoktur.

**Arda'nın onaylaması gereken yorum:** E6 "session-level advisory lock" istiyor. Tek bir özel kilit yerine her Flyway bağlantısında paylaşımlı kilit kullandım, çünkü Flyway iki bağlantı açıyor. Tek bağlantı kilidi tutsaydı, o koptuğunda diğeri DDL'e kilitsiz devam edebilirdi. İki migration'ın birbirini beklemesini Flyway'in kendi kilidi sağlar.

## Kilide katılmayanlar

[require_migration_lease.sql](../../scripts/require_migration_lease.sql), kilidi tutmayan oturumların DDL komutlarını veritabanında reddeder. Kendiliğinden kurulmaz; superuser izole S4-04 veritabanına, ilk migration'dan sonra kurar.

Bu koruma tek başına yetmez:

- Superuser korumayı kapatabilir. Uygulama hesabı superuser olmamalı.
- Kilidi bilerek alan bir oturum DDL çalıştırabilir. Parola ve ağ erişimi sınırlı kalmalı; PostgreSQL portu dışarı açılmamalı.
- DML kapsam dışıdır; onu provisioning'in dokuz tablo kilidi durdurur.
- Script `public` şemasına bir fonksiyon ekler ve fingerprint'i değiştirir. Fingerprint buna göre kararlaştırılmalı.

## Testler

`MigrationLeasePersistenceCheck`, gerçek PostgreSQL 18.7 ve gerçek uygulama ayarlarıyla:

| Senaryo | Beklenen |
| --- | --- |
| Migration sürerken provisioning | Kilidi alamaz; bitince alır, geride kilit kalmaz |
| Provisioning sürerken migration | Bekler, hiçbir tablo oluşmaz; sonra tamamlanır |
| DDL oturumu öldürülür | Uygulama hata koduyla kapanır, DDL geri alınır, kilit açılır, yeniden deneme çalışır |
| Flyway'in diğer oturumu öldürülür | DDL sürdükçe kilit kapalı kalır; uygulama kapanır, geride yarım migration kalmaz |
| Uygulama süreci `SIGKILL` ile öldürülür | DDL oturumu bitene kadar kilit kapalı kalır; DDL geri alınır |
| Provisioning kuyrukta beklerken migration | Provisioning 5 saniyede vazgeçer, migration tamamlanır |
| Kilitsiz DDL, koruma kuruluyken | `42501` ile reddedilir; Flyway çalışmaya devam eder |

## Sınırlar

- İstemci makinesi ağdan koparsa oturum PostgreSQL'de bir süre açık kalabilir. Bu sürede kilit kapalıdır: güvenli taraftadır, ama provisioning bekler.
- Migration kilidi 30 saniyede alamazsa uygulama açılmaz.
- Test henüz hosted CI envanterinde değil. PR #90, #94 ve #100 aynı dosyayı değiştiriyor; sıra kararlaştırılınca eklenecek.
- Testler V1–V6 ve deneme migration'ı ile çalıştı; V7 ile denenmedi.
