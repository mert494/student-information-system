# Sprint 4: Playwright için hosted runner değerlendirmesi (PR #81)

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026, 24 Aralık'ta güncellendi
**Durum:** Değerlendirme ve tasarım. **Hosted Playwright koşusu: NOT RUN.** `ci.yml` değiştirilmedi, workflow eklenmedi.
**İncelenen kod:** PR #81, `4c996468c5be4cb6f2d9eb6bdbd5b0c49d8cb09a`. Yerine geçen [#95](https://github.com/mert494/student-information-system/pull/95) (`24b0de3`) aynı yedi dosyayı birebir içerir; bu yüzden bölüm 2–6 #95 için de geçerlidir. Ürün testleri (#98, #105) bölüm 9'dadır
**İlgili Issue:** [#64](https://github.com/mert494/student-information-system/issues/64)

Arda 21 Aralık'ta yalnızca sentetik harness'ı onayladı; CI entegrasyonunu ve gerçek ürün E2E testlerini onaylamadı. Bu belge, istediği ayrı ortam değerlendirmesidir.

## 1. Sonuç

GitHub'ın `ubuntu-24.04` runner'ı uygun görünüyor; bilinen bir engel bulmadım. Öneri: tarayıcıyı her koşuda kurmak, cache kullanmamak ve önce `ci.yml`'den **ayrı** bir workflow ile pilot yapmak. Uygunluk ancak pilot koşuyla kanıtlanır.

## 2. Runner uyumluluğu

| Konu | Gereken | Hosted runner'da | Değerlendirme |
| --- | --- | --- | --- |
| İşletim sistemi | Playwright 1.66.0'ın desteklediği bir Linux | `ubuntu-24.04`, mevcut CI'daki tüm job'lar bunu kullanıyor | Uygun; Playwright'ın bağımlılık listesinde `ubuntu24.04-x64` var |
| Node.js | `>=24.13.1 <25` | `develop` koşusunda `node-version: '24'` → 24.22.3 | Uygun |
| Tarayıcı | Chromium headless shell 1259 (160.0.8195.19) | Hazır Chrome ve Chromium 158 | Hazır tarayıcı **kullanılmaz**; sürümü farklı. Playwright kendi sürümünü kurar |
| Sistem kütüphaneleri | 21 paket | `sudo apt-get` kullanılabiliyor (PostgreSQL job'ları kullanıyor) | `--with-deps` ile kurulur |
| Süre sınırı | Playwright `globalTimeout` 90 sn | Job sınırı ayrıca verilir | Job sınırı daha uzun olmalı; yoksa rapor yazılmadan kesilir |

## 3. Tarayıcı kurulumu ve cache

`frontend` klasöründe, `npm ci` sonrasında:

```bash
npx --no-install playwright install --with-deps --only-shell chromium
```

`--no-install`, `package-lock.json`'daki sürümden başka bir Playwright'ın indirilmesini engeller.

**Tarayıcı cache'i önermiyorum.** Playwright'ın kendi belgesi de önermiyor: cache'i geri yüklemek yaklaşık indirme kadar sürüyor ve Linux sistem paketleri cache'lenemiyor. npm cache'i mevcut yöntemle kalır. Pilotta kurulum beklenenden uzun sürerse karar yeniden ele alınır; o durumda anahtar işletim sistemi ve Playwright sürümünü içermelidir.

**Dikkat:** #81 belgesindeki Windows komutları tarayıcıyı `_local/s4-06/browsers` altına kuruyor. CI'da `PLAYWRIGHT_BROWSERS_PATH` ayarlanmamalı; yoksa tarayıcı dosyaları da artifact'e girer.

## 4. Tekrarlanabilirlik

| Sabit | Sabit değil |
| --- | --- |
| Playwright 1.66.0 ve bağımlılıkları (`package-lock.json`) | Runner imajı; GitHub düzenli güncelliyor (son `develop` koşusunda `20261129.29.1`) |
| Tarayıcı revizyonu (Playwright sürümüne bağlı) | apt paketlerinin sürümü |
| Action'lar (tam commit SHA) | Node 24'ün yama sürümü |
| 1 worker, 0 retry, `forbidOnly` | |

Bu düzey sentetik harness için yeterli. Sabit olmayan değerler loga yazılır. Daha sıkısı gerekirse resmî `mcr.microsoft.com/playwright:v1.66.0-noble` imajı digest ile kullanılabilir; içindeki Node sürümü #81'in aralığına uyuyor mu doğrulanmadı.

**Run ID:** #81 var olan kanıt klasörünü reddediyor. `github.run_id` ile `github.run_attempt` birlikte kullanılırsa "Re-run" da yeni bir klasör alır.

## 5. Artifact'ler

| Konu | Öneri |
| --- | --- |
| İçerik | JUnit, JSON, HTML raporu; hata olursa trace ve ekran görüntüsü |
| Ad | `browser-harness-<run_id>-<run_attempt>` |
| Saklama | 30 gün, diğer job'larla aynı |
| Dosya yoksa | Job hata verir |
| Gizli veri | Harness yalnızca sentetik HTML kullanıyor. **Gerçek ürün testlerinde bu geçerli değil:** trace dosyaları parola ve token içerebilir. O aşamada ayrı karar gerekir |

## 6. Önerilen job (taslak)

Ayrı dosya: `.github/workflows/browser-harness.yml`. Mevcut `CI result` kapısına bağlanmaz ve zorunlu kontrol olmaz.

```yaml
name: Browser harness (synthetic)

on:
  pull_request:
    paths:
      - frontend/e2e/**
      - frontend/playwright.config.ts
      - frontend/tsconfig.e2e.json
      - frontend/package.json
      - frontend/package-lock.json
      - .github/workflows/browser-harness.yml

permissions:
  contents: read

concurrency:
  group: browser-harness-${{ github.ref }}
  cancel-in-progress: true

jobs:
  harness:
    name: Synthetic Chromium harness (not product E2E)
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    defaults:
      run:
        shell: bash
        working-directory: frontend
    env:
      RUN_KEY: gha-${{ github.run_id }}-${{ github.run_attempt }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false
      - uses: actions/setup-node@949feb2413d6458794dcd2491c4babbbce0c15c1 # v7.1.0
        with:
          node-version: '24'
          cache: npm
          cache-dependency-path: frontend/package-lock.json
      - name: Install locked dependencies
        run: npm ci --no-fund --no-audit
      - name: Install the pinned headless Chromium and its system packages
        run: npx --no-install playwright install --with-deps --only-shell chromium
      - name: Record versions
        run: node --version && npx --no-install playwright --version && echo "image $ImageOS $ImageVersion"
      - name: Type check
        run: npm run test:e2e:typecheck
      - name: Positive run
        run: SIS_E2E_RUN_ID="$RUN_KEY-pass" npm run test:e2e
      - name: Negative control must fail with exit code 1
        run: |
          code=0
          SIS_E2E_RUN_ID="$RUN_KEY-fail" SIS_E2E_NEGATIVE_CONTROL=ASSERTION_FAILURE npm run test:e2e || code=$?
          test "$code" -eq 1
      - name: Reject missing or inconsistent reports
        run: |
          python3 - <<'PY'
          import json, os, pathlib, xml.etree.ElementTree as ET
          base = pathlib.Path("../_local/s4-06")
          for suffix, passed, failed in (("pass", 1, 0), ("fail", 0, 1)):
              run = base / f"{os.environ['RUN_KEY']}-{suffix}"
              stats = json.loads((run / "results.json").read_text())["stats"]
              seen = [stats[k] for k in ("expected", "unexpected", "flaky", "skipped")]
              assert seen == [passed, failed, 0, 0], (suffix, seen)
              root = ET.parse(run / "junit.xml").getroot()
              assert len(root.findall(".//testcase")) == 1, suffix
              assert len(root.findall(".//testcase/failure")) == failed, suffix
              assert (run / "html" / "index.html").stat().st_size > 0, suffix
          PY
      - name: Retain reports
        if: always()
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: browser-harness-${{ github.run_id }}-${{ github.run_attempt }}
          path: _local/s4-06/
          retention-days: 30
          if-no-files-found: error
```

Taslağın YAML yapısı ve rapor kontrolü yerelde, elle hazırlanmış örnek raporlarla denendi. Gerçek Playwright çıktısıyla ve GitHub üzerinde çalıştırılmadı.

**Neden ayrı dosya?** Mevcut `ci.yml` ve `CI result` kontrolü değişmez. Tarayıcı kurulumundaki bir ağ hatası backend ve PostgreSQL sonuçlarını etkilemez.

## 7. Pilot ve kabul

Pilot için #95'in (`24b0de3`) üstünde ayrı, merge edilmeyecek bir Draft PR yeterli (#77'deki yöntem). #81 ve #95'in kodu değişmez.

Kabul ölçütleri:

1. Olumlu koşu geçer, olumsuz kontrol 1 koduyla biter.
2. JUnit, JSON ve HTML raporları artifact'te var ve birbiriyle tutarlı; retry 0.
3. "Re-run" yeni klasör ve yeni artifact üretir.
4. Mevcut CI'daki 12 job'ın sonucu değişmez.
5. Kurulum ve toplam süre kaydedilir.

## 8. Bekleyen kararlar

| No | Karar | Kim |
| --- | --- | --- |
| P1 | Pilot için ayrı Draft PR ve workflow dosyası | Mert 23 Aralık'ta izin verdi (mesaj; GitHub kaydı [TODO]). Arda: yapılandırma |
| P2 | Tarayıcı cache'i kullanılmaması | Arda |
| P3 | Pilot sonrası job'ın kalıcı olması; zorunlu kontrol olup olmaması | Mert, Arda |
| P4 | Raporların bağımsız doğrulanması | Ahmet |

## 9. Ürün testleri için hazırlık (#98, #105)

Bu bölüm kod okunarak yazıldı. **Hosted koşu: NOT RUN.** Arda CI entegrasyonunu henüz onaylamadı.

| PR | Senaryo | Ek ihtiyaç |
| --- | --- | --- |
| [#98](https://github.com/mert494/student-information-system/pull/98) `22c36ed` | 2 anonim giriş senaryosu | JDK 21, backend build'i, Docker, Python 3 |
| [#105](https://github.com/mert494/student-information-system/pull/105) `e4f88b3` | 5 Grade senaryosu | Yukarıdakiler ve #101, #104 ile Mert'in arayüz düzeltmesi |

Hosted job yazılırken dikkat edilecekler:

1. **SHA:** `actions/checkout` PR'larda varsayılan olarak geçici merge commit'ini alır. Test aracı kanıta bulduğu SHA'yı yazar. Kanıtın PR'ın kendi SHA'sına ait olması için `ref: ${{ github.event.pull_request.head.sha }}` verilmelidir.
2. **Temiz çalışma klasörü:** Araç, commit edilmemiş dosya görürse durur. Build çıktıları `.gitignore` içinde; job başka dosya oluşturmamalı.
3. **PostgreSQL:** Araç kendi container'ını açıp durdurur. Workflow'a ayrıca `services: postgres` eklenmemeli.
4. **Kanıt klasörü:** `_local/product-e2e/<run id>`. En çok 40 küçük harf, rakam veya tire; `gha-<run_id>-<run_attempt>` uygun.
5. **Gizli veri:** Parola ve JWT anahtarı koşuda rastgele üretilir. Trace, video ve ekran görüntüsü kapalı. Klasör artifact yapılmadan önce loglar da gizli bilgi için taranmalı.
6. **Cache:** #98 ve #105 başka bir özellik branch'ine açıktır ve `develop`'un Maven cache'ini göremez. İlk koşu her şeyi indirir.

**#105 şu an hosted'da çalışamaz:** ihtiyaç duyduğu #101 ve #104 kodu kendi branch'inde yok. Önce bu PR'lar tek bir tabanda birleşmeli. Sıra önerisi: önce #95 pilotu, sonra #98, en son #105.

## Kaynaklar

- [Playwright 1.66.0 CI belgesi](https://github.com/microsoft/playwright/blob/v1.66.0/docs/src/ci.md)
- [Playwright 1.66.0 tarayıcı sürümleri](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/browsers.json)
- [Playwright 1.66.0 sistem bağımlılıkları](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright-core/src/server/registry/nativeDeps.ts)
- [GitHub Ubuntu 24.04 runner içeriği](https://github.com/actions/runner-images/blob/main/images/ubuntu/Ubuntu2404-Readme.md)
- [`develop` CI koşusu 50857024573](https://github.com/mert494/student-information-system/actions/runs/50857024573)
