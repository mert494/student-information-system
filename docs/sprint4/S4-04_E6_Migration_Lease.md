# S4-04 E6: Migration kilidi (V7)

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 24 Aralık 2026
**Durum:** Aday. Arda'nın bu HEAD için teknik incelemesi ve Ahmet'in bağımsız QA tekrarı bekleniyor. Provisioning CLI kapalıdır; bu değişiklik onu açmaz.
**Taban:** PR #94 (`0103785`), V1–V7
**Dayanak:** Arda'nın [PR #92 incelemesi](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019) ve yayımlanmış [exclusive/same-session E6 kararı8009809362](https://github.com/mert494/student-information-system/pull/103#issuecomment-8009809362). Bu kayıt implementasyonu yetkilendirir; CLI aktivasyonu veya deployment onayı değildir.
**Uygulama Issue'su:** [TODO]

## Güncel birleşik aday notu (F101-1/2/3)

Aşağıdaki standalone kayıt #103 `0742d27` ve ilk #94 `0103785` tabanının tarihsel
kanıtıdır. Güncel birleşik #101, #103'ün exclusive/same-session MigrationLease bean'ini,
Flyway history kilidini ve E6 DDL fence kontrolünü içerir; E6 implementasyonu eksik değildir.
F101-2 için yeni yerel adayın parent'ı güncel #94 `865133d3bd641ef63ba5d90797a9b67a368df3b0`;
uzlaştırma commit'i eski #101'in tree'sini aynen korur, taşınmış Grade deltaları tekrarlanmaz.
Bu hazırlık ekip branch'lerini yeniden yazmaz ve merge/aktivasyon onayı değildir.

[İzole manifest ön koşulları ve PUBLIC TEMP farkı](S4-04_V7_SECURITY_REVIEW.md)
testten önce okunmalıdır. Native Windows PostgreSQL açılışındaki F103-1,
`client_connection_check_interval='1s'` nedeniyle devam ediyor; düzeltmesi Barış'ın
sorumluluğundadır ve henüz yayımlanmış sayılmaz. Bu takipte production GUC/kilit/kapanış
koduna dokunulmaz. CLI kapalı kalır.

## Sözleşme ve karşılığı

| Karar | Uygulama |
| --- | --- |
| Flyway exclusive oturum kilidi alır | `MigrationLease`, `pg_advisory_lock(0x534953,1)` |
| Provisioning aynı anahtarda exclusive transaction kilidi alır | `InitialAdminBootstrap`, değişmedi |
| Lease ve migration aynı fiziksel bağlantıda | Flyway'e yalnızca kilidi tutan bağlantı verilir; yeni bağlantı açamaz |
| Lease kaybında abort ve fencing | Bağlantı koparsa PostgreSQL açık transaction'ı geri alır, sonra kilidi bırakır. Flyway yeniden bağlanamaz, uygulama açılmaz |
| Flyway schema-history kilidi korunur | Aynı bağlantıda oturum kilidi olarak alınır (`transactional-lock=false`) |
| Kilide katılmayan DDL engellenir | [require_migration_lease.sql](../../scripts/require_migration_lease.sql) event trigger'ı |

Ek davranışlar:

- Kilit 30 saniyede alınamazsa uygulama açılmaz.
- İstemci kaybolursa PostgreSQL bunu komut bitmeden fark eder (`client_connection_check_interval` 1 saniye).
- Flyway'e havuzdan bağlantı verilirse uygulama açılmaz; havuza dönen bağlantı kilidi tutmaya devam ederdi.

PR #102'deki paylaşımlı kilit tasarımı bu belgeyle geçersizdir.

## DDL koruması

Kendiliğinden kurulmaz. Superuser, izole S4-04 veritabanına V1–V7'den **sonra** kurar; önce kurulursa Flyway boş olmayan şemada durur. Kurulumdan sonraki migration'lar çalışmaya devam eder.

Fingerprint v2 için kapsama girmesi gereken nesneler:

- event trigger `sis_require_migration_lease` (`ddl_command_start`, durumu `O`)
- fonksiyon `public.require_migration_lease()`, `PUBLIC` yetkisi kaldırılmış
- ikisinin sahibi

Bu nesneler PR #101'in v2 aday fingerprint'ini değiştirir. Fingerprint, koruma kurulduktan sonra üretilmeli. PR #101'in dosyalarına dokunulmadı.

Korumanın sınırları:

- Superuser korumayı kapatabilir; bu yüzden uygulama ve migration hesapları superuser olmamalı.
- Kilidi bilerek alan bir oturum DDL çalıştırabilir. Parolalar ve ağ erişimi sınırlı kalmalı.
- Rol ve veritabanı komutları (`CREATE ROLE`, `ALTER DATABASE`) event trigger kapsamında değildir.
- DML'i bu koruma değil, provisioning'in tablo kilitleri durdurur.

## Testler

`MigrationLeasePersistenceCheck`: gerçek PostgreSQL 18.7, V1–V7 ve uygulamanın kendi ayarları. CI profili `migration-lease-persistence-it`.

| Test | Doğruladığı |
| --- | --- |
| `leaseHistoryLockAndMigrationShareOneSession` | Tek bağlantı var; exclusive lease, history kilidi ve DDL onda. Sonunda kilit kalmıyor |
| `realProvisioningWaitsForTheMigrationAndThenSucceeds` | Gerçek admin oluşturma migration'ı bekliyor, sonra tamamlanıyor |
| `migrationWaitsWhileProvisioningHoldsTheLock` | Provisioning sürerken hiçbir tablo oluşmuyor |
| `lostSessionStopsTheApplicationProcessAndRollsBack` | Bağlantı öldürülünce süreç kod 1 ile kapanıyor, DDL geri alınıyor, yeniden deneme çalışıyor |
| `lostSessionLeavesNoLeaseEvenIfTheProcessSurvives` | Süreç yaşasa da bağlantı ve kilit kalmıyor |
| `killedProcessAbortsItsDdlBeforeTheLeaseOpens` | `SIGKILL` sonrası DDL erken kesiliyor, geri alınıyor, sonra kilit açılıyor |
| `twoDeploymentsMigrateOneAfterTheOther` | İki uygulama sırayla geçiyor, migration bir kez uygulanıyor |
| `queuedProvisionerGivesUpAndMigrationStillCompletes` | Sıradaki provisioning zaman aşımına uğruyor, migration tamamlanıyor |
| `databaseGuardRefusesDdlWithoutTheLeaseAndFlywayStillMigrates` | Kilitsiz ve paylaşımlı kilitli DDL `42501` ile reddediliyor; Flyway çalışıyor |
| `nonSuperuserOwnerCannotSwitchTheGuardOff` | Superuser olmayan veritabanı sahibi korumayı kapatamıyor |

`MigrationLeaseTest`: havuz bağlantısının reddi ve kilit bağlantısının değiştirilememesi (2 unit test).

## İlk standalone #103 kaydında yapılmayanlar (tarihsel)

- Ağ kesintisi (istemci makinesinin sessizce kaybolması) denenmedi. Bunun için TCP keepalive ayarlandı.
- Bütün V1–V7, superuser olmayan bir migration hesabıyla uygulama üzerinden çalıştırılmadı.
- İlk standalone koşuda PR #101 birleşik ağacı test edilmemişti. Birleşik kaynak artık bu entegrasyonu ve ayrı güvenlik/lease testlerini içeriyor; yeni takip koşularının sonuçları ayrı raporlanır.
- E3 ve E5 kimlik kanıtları bu değişikliğin parçası değil.
