# S4-04 E6: Migration kilidi (V7)

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 24 Aralık 2026
**Durum:** Aday. Arda'nın bu HEAD için teknik incelemesi ve Ahmet'in bağımsız QA tekrarı bekleniyor. Provisioning CLI kapalıdır; bu değişiklik onu açmaz.
**Taban:** PR #94 (`0103785`), V1–V7
**Dayanak:** Arda'nın [PR #92 incelemesindeki](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019) E6 maddesi ve kesinleşen sözleşme. Kesin kararı Mert 24 Aralık'ta aktardı; Arda'nın yazılı karar bağlantısı: [TODO]
**Uygulama Issue'su:** [TODO]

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

## Yapılmayanlar

- Ağ kesintisi (istemci makinesinin sessizce kaybolması) denenmedi. Bunun için TCP keepalive ayarlandı.
- Bütün V1–V7, superuser olmayan bir migration hesabıyla uygulama üzerinden çalıştırılmadı.
- PR #101 ile birleşik ağaçta test edilmedi.
- E3 ve E5 kimlik kanıtları bu değişikliğin parçası değil.
