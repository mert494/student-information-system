# S4-04 E6: Migration kilidi (V7)

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 24 Aralık 2026
**Durum:** Aday. Arda'nın bu HEAD için teknik incelemesi ve Ahmet'in bağımsız QA tekrarı bekleniyor. Provisioning CLI kapalıdır; bu değişiklik onu açmaz.
**Taban:** PR #94 (`865133d`), V1–V7
**Dayanak:** Arda'nın [E6 kararı](https://github.com/mert494/student-information-system/pull/103#issuecomment-8009809362) ve [V7 kararının](https://github.com/mert494/student-information-system/pull/101#issuecomment-8009235995) 4. bölümü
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
- İstemci kaybolursa PostgreSQL bunu komut bitmeden fark eder (`client_connection_check_interval` 1 saniye). Windows'taki sunucu bunu desteklemez; aşağıdaki bölüme bakın.
- Flyway'e havuzdan bağlantı verilirse uygulama açılmaz; havuza dönen bağlantı kilidi tutmaya devam ederdi.

PR #102'deki paylaşımlı kilit tasarımı bu belgeyle geçersizdir.

## Windows'ta çalışan PostgreSQL (F103-1)

**Durum:** Aday. Arda'nın teknik kararı bekleniyor.

`client_connection_check_interval`, PostgreSQL'in kapanan istemciyi görebildiği platformlarda çalışır. Windows'taki sunucu `0` dışındaki değeri `22023` koduyla reddeder. Önceki sürüm bu yüzden Windows PostgreSQL'iyle hiç açılmıyordu ([Ahmet'in bulgusu](https://github.com/mert494/student-information-system/pull/103#pullrequestreview-6488367798)).

Artık yalnızca bu ayardaki `22023` kabul edilir ve loga uyarı yazılır. Başka her hata, bağlantı kaybı veya beklenmeyen ayar değeri migration'ı başlatmadan durdurur.

| Konu | Ayar varken (Linux) | Ayar yokken (Windows) |
| --- | --- | --- |
| Exclusive lease ve tek bağlantı | Var | Aynı |
| Flyway'in yeniden bağlanması | Olmaz | Aynı |
| Sıra: DDL biter, geri alınır, sonra kilit açılır | Var | Aynı |
| Süreç ölünce kilidin açılması | Birkaç saniye | Çalışan komut bitince |

Kilit bu yüzden Windows'ta daha geç açılabilir, ama erken açılmaz. Bekleyen provisioning veya migration en fazla 30 saniye bekler, sonra hata verip durur. Uzun süren bir komut beklenmek istenmezse yetkili kişi o PostgreSQL oturumunu sonlandırır.

Windows `tcp_keepalives_count` ayarını da uygulamaz; PostgreSQL bunu hata saymaz.

## Migration yarıda kalırsa

- **Transaction içindeki migration:** Tamamı geri alınır, geçmişe başarı kaydı yazılmaz. V1–V7 böyledir.
- **Daha önce tamamlanmış migration'lar:** Geri alınmaz. Yeniden deneme kaldığı yerden devam eder.
- **Transaction dışında çalışan migration** (örneğin `CREATE INDEX CONCURRENTLY`): Tamamlanan komutlar kalıcıdır, geri alınmaz. Böyle bir migration eklenirse ayrıca incelenmelidir. Şu an yoktur.

## DDL koruması

Kendiliğinden kurulmaz. Superuser, izole S4-04 veritabanına V1–V7'den **sonra** kurar; önce kurulursa Flyway boş olmayan şemada durur. Kurulumdan sonraki migration'lar çalışmaya devam eder.

Fingerprint v2 için kapsama girmesi gereken nesneler:

- event trigger `sis_require_migration_lease` (`ddl_command_start`, durumu `O`)
- fonksiyon `public.require_migration_lease()`, `PUBLIC` yetkisi kaldırılmış
- ikisinin sahibi

Bu nesneler PR #101'in v2 aday fingerprint'ini değiştirir. Fingerprint, koruma kurulduktan sonra üretilmeli. PR #101'in dosyalarına dokunulmadı.

Korumanın sınırları:

- Superuser korumayı kapatabilir; bu yüzden uygulama ve migration hesapları superuser olmamalı.
- Kilidi bilerek alan bir oturum DDL çalıştırabilir. Buna `pg_advisory_xact_lock(0x534953,1)` alan transaction da dahildir; provisioning bu kilidi alır ama DDL çalıştırmaz. Parolalar ve ağ erişimi sınırlı kalmalı.
- Geçici tablolar da reddedilir. Şu anki backend geçici tablo kullanmıyor.
- Superuser olmayan migration hesabının `CREATEROLE` yetkisi olmalı, çünkü V7 `sis_grade_runtime` rolünü oluşturur.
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
| `killedProcessAbortsItsDdlBeforeTheLeaseOpens` | Süreç öldürülünce DDL erken kesiliyor, geri alınıyor, sonra kilit açılıyor. Windows'ta kilidin komut bitene kadar kapalı kaldığını kontrol eder; Linux'ta erken kesilme zorunludur |
| `withoutEarlyDetectionTheLeaseStaysHeldUntilTheDdlOfAKilledProcessEnds` | Erken fark etme kapalıyken kilit, komut bitene kadar kapalı. Sırada bekleyen katılımcı kilidi aldığında eski DDL bitmiş ve geri alınmış; yeniden deneme çalışıyor. Her platformda çalışır |
| `twoDeploymentsMigrateOneAfterTheOther` | İki uygulama sırayla geçiyor, migration bir kez uygulanıyor |
| `queuedProvisionerGivesUpAndMigrationStillCompletes` | Sıradaki provisioning zaman aşımına uğruyor, migration tamamlanıyor |
| `databaseGuardRefusesDdlWithoutTheLeaseAndFlywayStillMigrates` | Kilitsiz ve paylaşımlı kilitli DDL `42501` ile reddediliyor; Flyway çalışıyor |
| `nonSuperuserOwnerCannotSwitchTheGuardOff` | Superuser olmayan veritabanı sahibi korumayı kapatamıyor. Reddin korumadan mı yetkiden mi geldiği hata metninden ayrılıyor |

`MigrationLeaseTest`: havuz bağlantısının reddi, kilit bağlantısının değiştirilememesi ve desteklenmeyen ayar dışında hiçbir hatanın kabul edilmemesi (12 unit test).

## Yapılmayanlar

- Ağ kesintisi (istemci makinesinin sessizce kaybolması) denenmedi. Bunun için TCP keepalive ayarlandı.
- Superuser olmayan hesapla V1–V7'yi Ahmet kendi incelemesinde denedi (A1–A4); bu testlerin parçası değildir.
- #101 birleşik adayı `0742d27` sürümünü içerir. Bu düzeltme orada henüz yok.
- E3 ve E5 kimlik kanıtları bu değişikliğin parçası değil.
