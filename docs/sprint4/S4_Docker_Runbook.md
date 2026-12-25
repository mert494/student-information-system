# Sprint 4: Docker runbook

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026
**Durum:** Taslak. Compose dosyaları PR #78 ve #83'te; `develop`'a **merge edilmedi**.
**İlgili Issue:** [#65](https://github.com/mert494/student-information-system/issues/65)

Build ayrıntıları ve tasarım gerekçeleri PR #78'deki `docs/sprint4/S4-03_RUNTIME.md` belgesindedir. Bu runbook günlük işletim adımlarını, yedeklemeyi ve geri yüklemeyi toplar. Komutlar WSL Ubuntu içinde, `bash` ile çalışır.

## 1. Kurallar

- Her çalışma yeni bir proje adı, kendi volume'u ve kendi ağıyla yapılır. Aynı adda kaynak varsa **durulur**.
- `down -v`, `prune`, volume silme, Flyway `clean`/`repair` kullanılmaz.
- Aynı anda tek proje 18080 portunu kullanır.
- Özel env dosyası depo dışında durur. `docker compose config` çıktısı (`--quiet` olmadan), `docker inspect` çıktısındaki environment bölümü ve env dosyası paylaşılmaz.
- Beklenmeyen bir sonuçta servisler durdurulur, volume ve loglar saklanır.

## 2. Hazırlık

Temiz bir clone içinde, onaylı SHA'da:

```bash
SHA=$(git rev-parse HEAD)
P=sis-local-${SHA:0:7}
ENVF=$HOME/sis-private/$P.env
TOOLS=docs/sprint4/tools

git status --short
docker ps -aq --filter "label=com.docker.compose.project=$P"
docker volume ls -q --filter "label=com.docker.compose.project=$P"
ss -ltn | grep -E ':(18080|15432)\b'
```

Son dört komutun hiçbiri çıktı vermemelidir. WSL yalnızca kendi portlarını gösterir; Windows tarafındaki portlar için PowerShell'de:

```powershell
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in 18080,15432
```

Yedekleme araçları bu belgeyle aynı branch'te; #78 ve #83 branch'lerinde yok. `develop`'a girene kadar `TOOLS`, bu branch'in checkout'undaki `docs/sprint4/tools` klasörünü göstermelidir.

Özel env dosyası bir kez oluşturulur. Değerler ekrana yazılmaz, var olan dosyanın üzerine yazılmaz:

```bash
(
  umask 077; set -o noclobber; mkdir -p "$(dirname "$ENVF")"
  printf 'POSTGRES_DB=sis_candidate\nPOSTGRES_USER=sis_local\nPOSTGRES_PORT=15432\nSIS_HTTP_PORT=18080\nPOSTGRES_PASSWORD=%s\nSIS_AUTH_JWT_SECRET_BASE64=%s\n' \
    "$(openssl rand -hex 24)" "$(openssl rand -base64 48 | tr -d '\n')" > "$ENVF"
)
docker compose -p "$P" --env-file "$ENVF" config --quiet && echo "config OK"
```

## 3. Başlatma ve kontrol

```bash
docker compose -p "$P" --env-file "$ENVF" up --build --wait --wait-timeout 180 -d
docker compose -p "$P" --env-file "$ENVF" ps

curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18080/healthz
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18080/api/health
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18080/api/v1/enrollments
```

Beklenen: üç servis `healthy`; yanıtlar sırasıyla 200, 200, 401.

**`/api/health` veritabanını izlemez.** Veritabanı kapalıyken de 200 döner. Veritabanı yolunu görmek için var olmayan bir hesapla giriş denenir; 401 yolun çalıştığını, 500 veritabanına ulaşılamadığını gösterir.

## 4. Durdurma, yeniden başlatma ve loglar

```bash
docker compose -p "$P" --env-file "$ENVF" stop
docker compose -p "$P" --env-file "$ENVF" up --wait --wait-timeout 180 -d
docker compose -p "$P" --env-file "$ENVF" restart backend
docker compose -p "$P" --env-file "$ENVF" logs --tail 100 backend
```

`stop` veriyi korur. Sadece backend yenilenirse frontend'i yeniden başlatmak gerekmez; 17 Aralık'ta API yaklaşık 6 saniyede geri geldi.

## 5. Yedekleme

Araç: [sis_backup.sh](tools/sis_backup.sh). Backend çalışırken kullanılabilir; dump ve doğrulama özeti aynı veritabanı anından alınır.

```bash
B=$HOME/sis-backups/$P

bash "$TOOLS/sis_backup.sh" backup "$P" "$B"
bash "$TOOLS/sis_backup.sh" age "$B"
```

- Her yedek kendi klasörüne yazılır: `sis.dump`, `manifest.txt`, `constraints.txt`, `access.txt`, `meta.txt`, `SHA256SUMS`. `access.txt`; sahipleri, yetkileri, rolleri, fonksiyonları, trigger ve event trigger'ları kaydeder.
- `age`, son **geçerli** yedeğin yaşını gösterir. 12 saatten eskiyse uyarır, 24 saatten eskiyse hata verir.
- Araç yedek silmez. Yedek parola hash'leri ve kişisel veri içerir; depoya, PR'a veya CI artifact'ine konmaz.
- **Sıklık:** [PO kararı](https://github.com/mert494/student-information-system/issues/65#issuecomment-7964012330) günlük yedek ve RPO ≤ 24 saat. Yalnızca 24 saatte bir yedek, kesinti bir sonraki yedekten hemen önce olursa hedefi yedek süresi kadar aşar. Bu yüzden plan **12 saatte birdir**; PO bunu [uygun buldu](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822). Saatler, sorumlu ve kayıt şablonu [backup/restore planının](S4-14_Backup_Restore_Plan.md) #106'daki sürümünde, bölüm 12.

## 6. Geri yükleme

1. Yazmayı durdur ve hedef adı seç:

   ```bash
   docker compose -p "$P" --env-file "$ENVF" stop frontend backend
   K=$(ls -d "$B"/*Z | tail -1)
   NEWDB=sis_restore_$(date -u +%Y%m%d_%H%M)
   ```

2. Yeni bir veritabanına yükle. Araç önce yedeği doğrular; sonra satır sayılarını, içerik hash'lerini, kısıtları, sahipleri, yetkileri, trigger ve event trigger'ları ve kimlik sayaçlarını karşılaştırır. Var olan veritabanının üzerine yazmaz.

   ```bash
   export SIS_RESTORE_CHECK_ROOT=$HOME/sis-check   # #113'ün checkout'u; yalnızca bu dosyalar aynı branch'te değilse
   bash "$TOOLS/sis_backup.sh" restore "$P" "$K" "$NEWDB"
   ```

   **Son adım, güvenilir manifest denetimi:** `python3` ve [#113](https://github.com/mert494/student-information-system/pull/113)'ün onaylanmış dosyaları gerekir. Klasör `5d9f7ddf31df9dcf8ec38a42395f84493986cc91` commit'inden, tercihen WSL içinde alınır. Windows'ta `core.autocrlf=false` ve `core.eol=lf` gerekir, yoksa CRLF'e dönen dosyalar reddedilir. Git Bash'teki `python3` Microsoft Store yönlendirmesi olmamalıdır; aksi hâlde araç yüklemeden durur. Denetim çalışamayacaksa araç hiçbir şey yüklemeden durur. Şema, roller veya yetkiler manifestten farklıysa araç farkları yazar ve hata verir; o veritabanı **kullanılmaz**. Bugün V6 veritabanları ve `sis_local` kullanıcısıyla kurulan Compose projeleri bu yüzden kabul edilmez ([S4-14 planı](S4-14_Backup_Restore_Plan.md), bölüm 9).

   **Grade şeması (V7) varsa:** PostgreSQL rolleri sunucuya aittir ve yedekte gelmez. Yeni bir sunucuda gereken bir rol (örneğin `sis_grade_runtime`) yoksa araç yüklemeden durur ve beklenen özellikleri yazar. Rolleri ve üyelikleri araç oluşturmaz; bunu yetkili kişi yapar. Beklenen değerler `access.txt` içindeki `role|`, `member|` ve `setting|` satırlarındadır.

   **DDL koruması (E6) varsa:** Yedekle birlikte geri gelir, script yeniden çalıştırılmaz. Yükleme superuser ister.

3. Env dosyasındaki `SIS_AUTH_JWT_SECRET_BASE64` değerini **yeni bir anahtarla** değiştir (`openssl rand -base64 48`). Değişmezse yedekten sonra çıkış yapmış oturumlar, token süreleri dolana kadar yeniden geçerli olur.

4. Backend'i yeni veritabanıyla aç:

   ```bash
   printf 'services:\n  backend:\n    environment:\n      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/%s\n' "$NEWDB" > "$HOME/sis-private/$P.restore.yaml"
   docker compose -p "$P" --env-file "$ENVF" -f compose.yaml -f "$HOME/sis-private/$P.restore.yaml" up --wait --wait-timeout 180 -d
   ```

5. Doğrula: bölüm 3'teki 200, 200, 401 ve backend logunda `Successfully validated 6 migrations` (Grade migration'ı `develop`'a girince 7) ile `No migration necessary`.

Eski veritabanı silinmez. Bundan sonraki bütün Compose komutlarında aynı iki `-f` dosyası kullanılmalıdır; yoksa backend eski veritabanına döner. Yedeklemede de veritabanı adı verilir: `sis_backup.sh backup "$P" "$B" "$NEWDB"`.

**PostgreSQL imajı değişirse:** [known_check_rewrites.tsv](tools/known_check_rewrites.tsv) PostgreSQL 18.7'nin yazdığı metinleri içerir. Sürüm yükseltilirse metinler farklı olabilir ve araç geri yüklemeyi durdurur. Yeni sürüm kullanılmadan önce dosya izole bir provayla yeniden doğrulanmalıdır.

**Hata olursa:** bozuk yedek yükleme başlamadan reddedilir. Yükleme yarıda kalırsa geri alınır. Karşılaştırma hata verirse veritabanı yüklenmiş olarak kalır ama **kullanılmaz**. Bir önceki geçerli yedekle, yeni bir veritabanı adıyla tekrar denenir.

## 7. Sık görülen durumlar

| Belirti | Neden | Yapılacak |
| --- | --- | --- |
| Container'lar kendiliğinden durmuş | WSL boşta kalınca kapanıyor, Docker da duruyor | Bölüm 4'teki `up` komutu; veri kaybolmaz |
| Compose eksik değişken hatası veriyor | Env dosyası verilmemiş | `--env-file` ekle |
| Parola hatası | Env dosyası başka bir volume'a ait | Dur. Parola sıfırlama; doğru env dosyasını bul |
| Port kullanımda | Başka proje açık | Kendi başlattığın projeyi `stop` ile durdur |
| Kısa süreli 502 | Backend yeniden başlıyor | Birkaç saniye bekle |
| 413 | İstek 1 MiB'den büyük | Beklenen davranış |

## 8. Neler denendi?

| Bölüm | Durum |
| --- | --- |
| 2: env dosyası ve `config --quiet` | 22 Aralık'ta geçici bir proje adıyla denendi, container açılmadı |
| 3 ve 4 | 17 Aralık (`05090da`) ve 18 Aralık (`56fd54a`) S4-03-B testlerinde çalıştırıldı |
| 5 ve 6: araç | 22 Aralık'ta iki koşu, her birinde 16/16; QA düzeltmelerinden sonra 23 Aralık'ta 14/14 ([S4-14 planı](S4-14_Backup_Restore_Plan.md), bölüm 9) |
| 6, adım 1–5 | 25 Aralık'ta tüm sistemle, sentetik hesaplarla denendi: durdurmadan nginx üzerinden doğrulanmış girişe 26,2 sn. İmajlar U1 düzeltmesiyle derlendi ([deployment belgesi](S4_Deployment_Readiness.md), bölüm 4) |
| Gerçek (provisioning ile açılmış) hesapla giriş ve kayıt okuma | **NOT RUN**, S4-04 bekleniyor |
| Zamanlanmış yedek ve makine dışı kopya | **NOT RUN**, B-K2 ve B-K4 bekleniyor |
