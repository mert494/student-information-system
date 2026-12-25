# Sprint 4: SonarQube Community Build kurulum ve coverage aktarım planı

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 18 Aralık 2026
**Durum:** Plan, 19 Aralık'ta Mert'in, 23 Aralık'ta Arda'nın kararlarıyla güncellendi. İmajlar indirildi ve coverage kaynakları korundu (bölüm 9). Arda S3 ve S5'i [karara bağladı](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800); kurulum çakışma kontrolünden sonra yapılabilir. Kurulum henüz yapılmadı, container başlatılmadı, sistem ayarı değiştirilmedi; analiz **NOT RUN**. Bölüm 3'teki makine değerleri salt okunur kontrollerle alındı.
**İlgili Issue:** [TODO] (SonarQube için açık bir Issue bulamadım)

## 1. Kapsam ve karar sınırları

Mert'in 17 ve 18 Aralık'taki kararları:

- Ders teyidi gelene kadar **Community Build** esas alınır. Bu plan, SonarQube Cloud'un ders şartını karşılayıp karşılamadığı konusunda bir şey söylemez (K3 açık).
- Token kaynak dosyalarına, loglara ve ekip mesajlarına yazılmaz.
- Şimdilik yeni CI tekrarı ve merge yapılmaz.

Bu plan şunları değiştirmez: `pom.xml`, `package.json`, `ci.yml`, mevcut %50 coverage kapıları, uygulama kodu ve var olan veritabanları. Scanner'lar komut satırından çağrılır, projeye bağımlılık eklenmez.

Kararlar:

| No | Karar | Kim | Önerim | Durum (23 Aralık) |
| --- | --- | --- | --- | --- |
| S1 | Kuruluma başlanabilir mi? İmajlar indirilecek (bölüm 2) | Mert, Barış | Evet | **Karar verildi.** Mert digest ile sabitlenmiş Sonar ve scanner imajlarının indirilmesini, Arda izole yerel kurulumu ve bilgi amaçlı ilk analizi onayladı |
| S2 | Hangi commit analiz edilecek? | Mert | `v0.3.0-mvp` (`f50d76f`, bugünkü `develop`) | **Karar verildi.** Baseline `v0.3.0-mvp` (`f50d76f`). Analiz final Sprint 4 SHA'sında tekrarlanacak |
| S3 | Sonar yapılandırması depoya girecek mi? | Arda | Önce yerelde; ilk rapordan sonra karar | **Karar verildi (Arda).** İlk analizde Compose, env ve scanner yapılandırması Git dışında kalır. İlk rapordan sonra yalnızca en küçük, tekrarlanabilir ve sır içermeyen yapılandırma ayrı incelemeye sunulur |
| S4 | Sonar sonucu bir kapı olacak mı? | Ekip | Hayır; ilk raporlar bilgi amaçlı | **Karar verildi (Mert).** İlk analiz bilgi amaçlı; Quality Gate CI'da zorunlu yapılmaz |
| S5 | Sonar'ın kendi veritabanı | Barış, Arda | Ayrı ve geçici bir PostgreSQL container'ı; H2 değil | **Karar verildi (Arda).** Yalnızca Sonar'a ait geçici PostgreSQL 18.7; H2 değil. Sınırlar aşağıda |

Mert'in 19 Aralık sınırları: mevcut SIS veritabanlarına ve volume'larına dokunulmaz, host ayarları değiştirilmez, coverage artifact'lerinin özgün kopyaları ve provenance bilgileri süreleri dolmadan korunur.

[Arda'nın 23 Aralık sınırları](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800):

- Ayrı `sis-sonar` projesi, kendi volume'ları ve ağı, yalnızca bu kuruluma ait rastgele parolalar. Hiçbir SIS projesi, veritabanı veya volume'u kullanılmaz.
- PostgreSQL yalnızca Sonar'ın ağından erişilir; arayüz yalnızca `127.0.0.1:9000`.
- İmajlar digest ile sabitlenir; veritabanı UTF-8 ve SCRAM kullanır. `nofile` 131072 container'da verilir, host `sysctl` ayarları değişmez.
- `down -v` kullanılmaz; durdurulduğunda volume'lar korunur.
- CI, Maven/npm bağımlılıkları, coverage kapıları ve Quality Gate zorunluluğu değişmez.
- Backend ve frontend ayrı Sonar projeleridir. Yalnızca analiz edilen SHA'nın doğrulanmış CI unit coverage artifact'leri kullanılır.
- Bir önkoşul farklı çıkarsa, host ayarı veya depo yapılandırması değiştirilmeden önce durulur ve sorulur.

## 2. Sürümler

18 Aralık'ta Docker Hub ve Sonar belgelerinden doğrulandı. Hepsi digest ile sabitlenir.

| Bileşen | Sürüm | Not |
| --- | --- | --- |
| SonarQube Community Build | `sonarqube:26.12.0.136340-community`, index `sha256:823d10b1fb7b1524c9abd339f13caefbe52a5d1e26f5b3d436099b0aa7e941dc` | 8 Aralık sürümü; `community` ve `latest` aynı imajı gösteriyor. 26.10 ve öncesi güvenliği ihlal edilmiş eMudhra sertifikalarına güveniyor, bu yüzden en az 26.11 gerekiyor. amd64 sıkıştırılmış boyutu yaklaşık 1 GB |
| Sonar veritabanı | `postgres:18.7`, PR #78 ile aynı digest | Community Build 26.8'den beri PostgreSQL 15–18 destekleniyor; UTF-8 zorunlu. İmaj makinede var |
| Maven scanner | `org.sonarsource.scanner.maven:sonar-maven-plugin:5.9.0.7382` | Java 21 veya üstü gerekiyor. `pom.xml`'e eklenmez, tam koordinatla çağrılır |
| Maven scanner için JDK | `eclipse-temurin:21-jdk-jammy`, `backend/Dockerfile` ile aynı digest | Backend imajının build aşamasıyla aynı ortam |
| SonarScanner CLI (frontend) | `sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0`, `sha256:8bb84373f00346f9a579adb7ccb2999f8cd050ab7167fa9ae08a16069de03c84` | CLI 8.5. JS/TS çözümleyicisi Linux x64'te Node.js'i kendisi sağlıyor. Yaklaşık 394 MB |

## 3. Önkoşullar ve makinedeki durum

Kontrol 18 Aralık'ta Barış'ın makinesinde (WSL2 Ubuntu 24.04, Docker 29.1.3) salt okunur yapıldı.

| Gereksinim | Sonar'ın istediği | Makinede | Durum |
| --- | --- | --- | --- |
| Mimari | 64 bit, Docker için amd64 veya arm64 | amd64 | Tamam |
| RAM | Küçük kurulum için 4 GB; JS/TS analizi için en az 4 GB öneriliyor | 23 GB, 22 GB boş | Tamam |
| CPU | 2 çekirdek | 12 | Tamam |
| Disk | Yaklaşık 30 GB boş alan | 941 GB boş | Tamam |
| `vm.max_map_count` | En az 524288, host'ta | 1048576 (Ubuntu'nun `10-map-count.conf` ayarı) | Tamam, değişiklik gerekmiyor |
| `fs.file-max` | En az 131072, host'ta | Sınırsıza yakın | Tamam |
| Açık dosya (`nofile`) | En az 131072 | Container varsayılanı 1024 (sert sınır 1048576) | **Eksik.** Sonar servisine `ulimits: nofile: 131072` verilir; bu değer denendi ve uygulanıyor. Host ayarı değişmez |
| Thread (`nproc`) | En az 8192 | Container'da sınırsız | Tamam |
| Port | Web arayüzü 9000 | 9000 WSL'de ve Windows'ta boş | Tamam; yalnızca `127.0.0.1:9000` açılır |
| Java ve Node | Scanner için Java 21+; JS/TS için Node | Container içinde geliyor | Tamam; host'a kurulum gerekmiyor |
| Mevcut Sonar kaynağı | Çakışma olmamalı | Sonar container'ı ve volume'u yok | Tamam |

İndirilecekler: SonarQube imajı (yaklaşık 1 GB), SonarScanner CLI imajı (yaklaşık 394 MB) ve gerekirse sabitlenmiş Temurin imajı. Maven, scanner eklentisini Maven Central'dan indirir. SonarQube ve SonarScanner CLI imajları 19 Aralık'ta indirildi (bölüm 9). Temurin imajı indirilmedi; ilk analizde gerekirse ayrıca bakılır.

## 4. Kurulum

S4-03-B'deki gibi izole kaynaklarla çalışılır. Aşağıdaki taslakta ağ ayrıca tanımlanmadı; Compose projeye özel `sis-sonar_default` ağını kendisi oluşturur ve `sonar-db` dışarıya port açmaz.

1. **Çakışma kontrolü.** `sis-sonar` projesi, volume'ları ve 9000 portu yeniden kontrol edilir. Var olan container, volume ve network listesi kaydedilir. Herhangi bir çakışmada durulur.
2. **Özel dosyalar.** WSL'de `~/sis-sonar/` (izin 700) altında compose dosyası ve bir env dosyası (izin 600) tutulur. Veritabanı parolası rastgele üretilir ve ekrana yazılmaz. Depoya hiçbir şey eklenmez (S3).
3. **Servisler.** Aşağıdaki taslak kullanılır. Bu taslağı henüz çalıştırmadım.
4. **İlk açılış.** `api/system/status` yanıtı `UP` olana kadar beklenir. Varsayılan admin parolasını Barış arayüzden kendisi değiştirir ve analiz token'ını kendisi oluşturur. Token yalnızca özel env dosyasında durur ve scanner'lara `SONAR_TOKEN` ortam değişkeniyle geçer; komut satırına yazılmaz.
5. **Bitiş.** `docker compose stop` ile durdurulur, volume'lar korunur. `down -v` kullanılmaz.

```yaml
# ~/sis-sonar/compose.yaml (taslak, depoda değil)
name: sis-sonar
services:
  sonar-db:
    image: postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328
    environment:
      POSTGRES_DB: sonarqube
      POSTGRES_USER: sonar
      POSTGRES_PASSWORD: ${SONAR_DB_PASSWORD:?private value required}
      POSTGRES_INITDB_ARGS: --encoding=UTF8 --auth-host=scram-sha-256
    volumes:
      - sonar_db:/var/lib/postgresql
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U sonar -d sonarqube"]
      interval: 5s
      retries: 12
  sonarqube:
    image: sonarqube:26.12.0.136340-community@sha256:823d10b1fb7b1524c9abd339f13caefbe52a5d1e26f5b3d436099b0aa7e941dc
    depends_on:
      sonar-db:
        condition: service_healthy
    environment:
      SONAR_JDBC_URL: jdbc:postgresql://sonar-db:5432/sonarqube
      SONAR_JDBC_USERNAME: sonar
      SONAR_JDBC_PASSWORD: ${SONAR_DB_PASSWORD:?private value required}
    ulimits:
      nofile:
        soft: 131072
        hard: 131072
    ports:
      - "127.0.0.1:9000:9000"
    volumes:
      - sonarqube_data:/opt/sonarqube/data
      - sonarqube_extensions:/opt/sonarqube/extensions
      - sonarqube_logs:/opt/sonarqube/logs
volumes:
  sonar_db: {}
  sonarqube_data: {}
  sonarqube_extensions: {}
  sonarqube_logs: {}
```

## 5. JaCoCo ve LCOV çıktılarının aktarımı

**İlke:** Testler yeniden çalıştırılmaz. Analiz edilen commit'in CI'da zaten üretilmiş unit coverage raporları kullanılır. Backend ve frontend iki ayrı Sonar projesidir. Böylece #54'teki "iki bileşen ayrı ölçülür, ortalama alınmaz" kuralı korunur. HTTP sözleşme coverage'ı (`jacoco-http-contract`) ve PostgreSQL entegrasyon testleri aktarılmaz.

### Kaynak çıktılar

18 Aralık'ta indirildi, digest'leri GitHub'ın verdiği değerle aynı. Analiz günü yeniden indirilip tekrar doğrulanır.

| | Backend | Frontend |
| --- | --- | --- |
| CI çalışması | [49369324115](https://github.com/mert494/student-information-system/actions/runs/49369324115), `develop` push, `f50d76f`, başarılı | Aynı çalışma |
| Artifact | `backend-unit-49369324115-1`, `sha256:0c08fb16…7500672` | `frontend-unit-49369324115-1`, `sha256:4f7b4674…8587f4a` |
| Rapor | `target/site/jacoco/jacoco.xml` | `coverage/unit/lcov.info` |
| İçerik | 20 paket, 101 kaynak dosyası | 23 dosya; yollar `frontend/` köküne göre göreli (`src/App.tsx`), mutlak yol yok |
| Satır coverage'ı | 961/1137, %84,52 | 385/402, %95,77 |
| Dal coverage'ı | 424/557, %76,12 | 355/404, %87,87 |
| Saklama süresi | 13 Ocak 2027'de siliniyor (30 gün) | Aynı |

Artifact'ler silinirse coverage aynı commit'te, CI'daki komutlarla yeniden üretilir. Bu durumda "testler yeniden çalıştırılmaz" ilkesi bozulduğu için ayrıca not edilir.

### Adımlar

1. **Kaynak.** WSL'de `f50d76f` için tam bir clone açılır. Shallow clone ve worktree kullanılmaz, çünkü Sonar satır geçmişini (blame) git'ten okuyor. `git rev-parse HEAD` değeri, artifact'i üreten çalışmanın commit'iyle aynı olmalı.
2. **Backend.** Temurin 21 container'ında önce `./mvnw -B -ntp -DskipTests test-compile` çalışır; bu adım testleri çalıştırmaz, scanner'ın istediği derlenmiş sınıfları üretir. Wrapper'ın `unzip`'e ihtiyacı var (`backend/Dockerfile`'daki nota bakın), container bunu önce kurar. Ardından CI'daki `jacoco.xml` dosyası `backend/target/site/jacoco/` altına kopyalanır ve scanner çağrılır:

   ```bash
   ./mvnw -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:5.9.0.7382:sonar \
     -Dsonar.projectKey=sis-backend \
     -Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml
   # SONAR_HOST_URL=http://sonarqube:9000 ve SONAR_TOKEN ortamdan gelir
   ```

3. **Frontend.** CI'daki `lcov.info` dosyası `frontend/coverage/unit/` altına kopyalanır. SonarScanner CLI `frontend/` klasörünü proje kökü kabul eder:

   ```bash
   sonar-scanner \
     -Dsonar.projectKey=sis-frontend \
     -Dsonar.sources=src -Dsonar.tests=src \
     -Dsonar.test.inclusions='src/**/*.test.ts,src/**/*.test.tsx,src/**/*.spec.ts,src/**/*.spec.tsx' \
     -Dsonar.exclusions='src/**/*.test.ts,src/**/*.test.tsx,src/**/*.spec.ts,src/**/*.spec.tsx,src/test/**' \
     -Dsonar.coverage.exclusions='src/**/*.d.ts,src/test/**' \
     -Dsonar.javascript.lcov.reportPaths=coverage/unit/lcov.info
   ```

   Coverage hariç tutmaları `frontend/vitest.config.ts` ile birebir aynıdır. Sonar'ın ölçtüğü dosya kümesi, kapımızın ölçtüğüyle aynı olmalı.
4. **Ağ.** Scanner container'ları `sis-sonar` ağına bağlanır ve sunucuya `http://sonarqube:9000` adresinden ulaşır. Dışarıya port açılmaz.

### Kabul ölçütleri

- İki scanner da sıfır kodla biter.
- Scanner logunda "Could not resolve N file paths" veya "No coverage report can be found" uyarısı yoktur.
- Sonar'daki **satır coverage'ı** ve **kapsanacak satır** değerleri raporlarla aynıdır: backend %84,5 ve 1137, frontend %95,8 ve 402. Sonar'ın tek başına "Coverage" diye gösterdiği değer satır ve dal coverage'ını birleştirir, o yüzden bizim satır kapımızla doğrudan karşılaştırılmaz.
- Değerler tutmazsa durulur ve fark kaydedilir. Hariç tutmalar ekip incelemesi olmadan değiştirilmez.

### Saklanacak kanıtlar

Arda'nın istediği kayıtlar, her analiz için: analiz edilen tam SHA, artifact'lerin kaynağı ve digest'leri, scanner logları, proje ölçümleri ve backend ile frontend için ayrı raporlar. Loglar paylaşılmadan önce token ve parola için kontrol edilir.

## 6. Teknik borç raporu

İlk analizden sonra her proje için ayrı hazırlanır:

- Kod büyüklüğü, bulgular (önem ve kalite boyutuna göre), düzeltme süresi olarak teknik borç ve borç oranı, tekrar oranı, gözden geçirilecek Security Hotspot'lar, satır ve dal coverage'ı.
- Değerler Sonar'ın web API'sinden token ile alınır ve yerelde saklanır. Metrik anahtarları kurulu sürümün `api/metrics/search` listesinden seçilir, çünkü Sonar'ın Standard ve MQR modlarında adlar farklı.
- **Quality gate:** Varsayılan "Sonar way" yalnızca yeni kodu ölçer ve dört koşulu var: yeni bulgu olmaması, yeni Security Hotspot'ların tamamının gözden geçirilmesi, yeni kodda en az %80 coverage ve en fazla %3 tekrar. İlk analiz başlangıç değeri olduğu için ölçülecek "yeni kod" olmaz. Community Build özel quality gate oluşturmaya izin veriyor, ama hangi koşulların kullanılacağı ekip kararı (S4).
- Rapor Markdown tablo olarak hazırlanır. Ekran görüntüsünde kişisel veri veya token görünmez.

## 7. Riskler ve sınırlar

- **CI bağlantısı yok.** GitHub Actions yerel sunucuya ulaşamıyor. Analiz elle yapılır ve tek bir commit'in anlık görüntüsüdür; PR'larda otomatik çalışmaz.
- **Tek branch.** Community Build'de branch ve PR analizi yerleşik değil; bunu ekleyen eklenti üçüncü taraf. Başka branch'leri analiz etmek ana projenin geçmişinin üstüne yazar. Bu yüzden yalnızca S2'de seçilen commit analiz edilir.
- **Artifact süresi.** `f50d76f` raporları 13 Ocak 2027'de GitHub'dan siliniyor; özgün kopyalar yerelde korunuyor (bölüm 9).
- **İki ölçüm.** Final Sprint 4 SHA'sı aynı Sonar projelerinde analiz edildiğinde baseline'ın üstüne yeni bir analiz olarak yazılır. Baseline değerleri, ikinci analizden önce bölüm 6'daki raporda yerel olarak saklanmalı. Final SHA'nın coverage artifact'leri de aynı şekilde korunur.
- **Lisans.** Community Build LGPL-3.0, çözümleyiciler ise Sonar Source-Available License altında.
- **Ders teyidi.** Ders Cloud'u kabul ederse proje anahtarları, hariç tutmalar ve rapor yolları aynen taşınır; yalnızca sunucu değişir.
- **Doğrulanmamış varsayımlar.** `-DskipTests test-compile` adımının ek dosya istemeden çalışması ve JS/TS çözümleyicisinin scanner imajında Node'u kendisi bulması ilk çalıştırmada görülecek.

## 8. Adımlar ve tahmini süre

| Adım | Tahmini süre | Önkoşul |
| --- | --- | --- |
| Çakışma kontrolü, kurulum ve ilk açılış | 1–1,5 saat | S1, S5 (karar verildi) |
| Admin parolası ve token | 10 dakika | Barış kendisi yapar |
| Artifact'leri indirme, doğrulama ve iki analiz | 1–2 saat | S2 |
| Teknik borç raporu | 2–3 saat | İlk analiz |
| **Toplam** | **4–6,5 saat** | |

## 9. 19 Aralık'ta yapılanlar

**Coverage kaynakları korundu.** `backend-unit-49369324115-1` ve `frontend-unit-49369324115-1` özgün zip olarak indirildi. Zip'lerin SHA-256 değerleri GitHub'ın verdiği digest'lerle aynı. Artifact'ler run'ın 1. denemesinden; o denemede iki unit job'ı başarılı, üç PostgreSQL job'ı başarısızdı. 2. deneme yalnızca başarısız job'ları yeniden çalıştırdı ve run `success` ile bitti. Çıkarılan raporların satır ve dal değerleri bölüm 5'teki tabloyla aynı. Konum: Barış'ın makinesinde `sis-sonar-evidence/baseline-f50d76f` (depoda değil). Klasörde `PROVENANCE.md` ve `SHA256SUMS` var.

**İmajlar indirildi.** Öncesinde WSL'de Sonar adlı container veya volume olmadığı kontrol edildi.

| İmaj | Digest | Yerel boyut |
| --- | --- | --- |
| `sonarqube:26.12.0.136340-community` | `sha256:823d10b1…7e941dc` | 2,4 GB |
| `sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0` | `sha256:8bb84373…de03c84` | 1,44 GB |

**Yapılmayanlar:** compose dosyası ve özel env oluşturulmadı, container ve volume açılmadı, analiz yapılmadı. Sıradaki adım bölüm 4'teki kurulum; S5 onayı 23 Aralık'ta verildi.

## 10. Durum, 23 Aralık 2026

**SonarQube analizi: NOT RUN.** Sunucu kurulmadı; bu yüzden paylaşılabilecek Sonar bulgusu, Quality Gate sonucu veya güvenlik bulgusu yok.

| İstenen | Durum | Doğrulama |
| --- | --- | --- |
| Finding'ler (bug, code smell, tekrar, teknik borç) | **NOT RUN** | Sonar container'ı ve volume'u yok |
| Quality Gate | **NOT RUN.** "Geçti" veya "kaldı" denemez | Aynı |
| Sonar güvenlik bulguları ve Security Hotspot'lar | **NOT RUN** | Aynı |
| GitHub code scanning | Analiz bulunmuyor | API: `no analysis found` |
| GitHub Dependabot uyarıları | Depoda kapalı | API: `alerts are disabled` |
| GitHub secret scanning | Bu hesapla görülemiyor | API: 404 |
| Coverage (Sonar'dan değil, CI'dan) | Backend satır %84,52, frontend satır %95,77 | `f50d76f`, bölüm 5 ve 9 |

Bulgu olmaması kodun temiz olduğunu göstermez; henüz tarama yapılmadı. S3 ve S5 kararları bir bulgu veya Quality Gate sonucu değildir. Sıradaki adım, çakışma kontrolünden sonra yerel kurulum ve `f50d76f` için bilgi amaçlı ilk analiz.

## Kaynaklar

- [SonarQube Community Build sürüm notları](https://docs.sonarsource.com/sonarqube-community-build/server-update-and-maintenance/release-notes)
- [Community Build 26.12.0.136340 duyurusu](https://community.sonarsource.com/t/sonarqube-community-build-26-12-0-136340-released/192653)
- [Sunucu gereksinimleri](https://docs.sonarsource.com/sonarqube-community-build/server-installation/server-host-requirements)
- [Linux host ayarları](https://docs.sonarsource.com/sonarqube-community-build/server-installation/pre-installation/linux)
- [Veritabanı kurulumu](https://docs.sonarsource.com/sonarqube-community-build/server-installation/installing-the-database)
- [Docker container kurulumu](https://docs.sonarsource.com/sonarqube-community-build/server-installation/from-docker-image/set-up-and-start-container)
- [SonarScanner for Maven](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/scanners/sonarscanner-for-maven)
- [SonarScanner CLI](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/scanners/sonarscanner)
- [Java test coverage](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/test-coverage/java-test-coverage)
- [JavaScript/TypeScript test coverage](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/test-coverage/javascript-typescript-test-coverage)
- [JavaScript/TypeScript çözümleyicisi](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/languages/javascript-typescript-css)
- [Quality gate'ler](https://docs.sonarsource.com/sonarqube-community-build/quality-standards-administration/managing-quality-gates/introduction-to-quality-gates)
- [SonarQube Docker Hub etiketleri](https://hub.docker.com/_/sonarqube/tags)
- [SonarScanner CLI Docker sürümleri](https://github.com/SonarSource/sonar-scanner-cli-docker/releases)
- [Community Build'e branch ve PR analizi ekleyen üçüncü taraf eklenti](https://github.com/mc1arke/sonarqube-community-branch-plugin)
