# Fahrwerk

App für ambitionierte Mountainbiker: Fahrwerkseinstellungen verstehen, einstellen und speichern.
Aktuell konfiguriert für ein Mondraker **Level RR** (Fox 38 GRIP X2 · Fox DHX2 · OnOff Pija),
aufgebaut so, dass weitere Bikes und Komponenten reine Datenpflege sind. Vision und Phasen:
[`docs/ROADMAP.md`](docs/ROADMAP.md). Anweisungen für Coding-Agents: [`CLAUDE.md`](CLAUDE.md).

Native Android-App: Kotlin + Jetpack Compose (Material 3), JSON-Dateien auf dem Gerät als
Speicher (siehe „Persistenz"). Keine Accounts, kein Tracking. Die GitHub-Variante nutzt Internet nur für die
Update-Prüfung; Berechtigungen für beide Varianten: Mitteilungen und Start nach
Neustart, nur für die Pflege-Erinnerungen.

## Screens

- **Setup** — Vorlagen (Basis, Downhill, Bikepark, Tour, Uphill und eigene) je Bike. Karte
  „Bedingungen": Fahrergewicht (mit Ausrüstung) und Fahrtemperatur (Basis 20 °C) gelten für alle
  Vorlagen. Beim Wechsel der Vorlage bleibt jede Zeile an ihrem Platz, damit man Werte vergleichen kann. Gabel und Dämpfer über die Gruppenüberschrift wählbar. Dämpfungskreise nutzen
  ↺/↻-Drehrichtungs-Buttons, Mengenwerte `+`/`−` (siehe „Drehrichtung"); Halten zählt weiter, Tippen
  auf die Zahl öffnet die Eingabe. Kennt die App keinen Druck, bleibt das Feld leer statt geraten.
- **Fahrtenbuch** (aus dem Setup) — Fahrt mit Strecke, Bewertung, Notiz und dem gefahrenen Setup
  (die Vorlage, aus der du es öffnest, ist vorgewählt);
  jedes frühere Setup lässt sich zurückholen. Vor Zurücksetzen, Teilewechsel und Zurückholen legt
  die App selbst eine Kopie an und bietet „Rückgängig".
- **Diagnose** (aus dem Setup, unter dem Fahrtenbuch) — Symptom-Suche mit Handlungsempfehlung, nur für
  Einsteller, die das Bike hat. Zeigt deine Werte in der gewählten Vorlage (hier
  umschaltbar, ohne dass Karten springen), den nächsten Wert zum
  Probieren und den Startwert des Fahrprofils (Downhill, Tour …); ein
  Vorschlag lässt sich direkt in die gewählte Vorlage übernehmen.
- **Pflege** — Wartungskalender, km-Stand und Erinnerungen je Bike.
- **Basics** — Referenzkarten, Sicherung (alles in eine Datei speichern / einspielen), App-Version,
  Updates, Sprache, Zurücksetzen.

## Woher die Zahlen kommen

| Wert | Quelle |
|---|---|
| Gabel-Luftdruck (Basis) | Fox-Drucktabelle (FLOAT-Spalte) für die Gewichtszeile des Fahrers, genau wie auf dem Casting-Aufkleber |
| Gabel-Zugstufe LSR/HSR (Basis) | Fox-Zugstufentabelle 36/38 GRIP X2 nach Fahrergewicht; bei selbst geändertem Luftdruck die Zeile mit dem nächstliegenden Druck (Fox: „Use your air pressure to find your rebound setting") |
| Gabel LSC 10 / HSC 5 (Basis) | Fox-Startempfehlung „Klicks ab zu" (Handbuch 2025, GRIP X2: „back them out … 5 clicks for High-speed and 10 clicks for Low-speed compression") |
| Abweichungsanzeige | „Fox-Empfehlung" / „Mondraker-Empfehlung" nur, wo der Startwert eine Herstellerangabe ist (Drucktabelle, Zugstufentabelle, LSC/HSC-Start, Spacer ab Werk, Serienfeder, Fox-Vorspannung); sonst „Startwert" |
| Spacer, Maximaldruck | Fox-Handbuch (38/180 mm: 1 ab Werk, max. 4, max. 140 psi). Widersprechen sich die Fox-Unterlagen (Maximaldruck 38 MY27, Spacer ab Werk 36 mit 150/160 mm ab MY26), nennt die App keine Zahl |
| Klickbereich „nicht veröffentlicht oder unklar" | Fox nennt für GRIP2 / GRIP X2 / DHX2 in den Handbüchern keine Gesamtzahl der Klicks (GRIP2: nur LSC 16 im Bild; HSC widersprüchlich, [#23](https://github.com/sunra-stardust/suspension-setup/issues/23)). Die Startklicks kommen trotzdem von Fox, begrenzt ist der Regler dann nur bei „ganz zu" |
| Szenario-Abweichungen (Bikepark +12 psi …) | Eigene Abstimmung des Besitzers (Spec §6), als Offsets auf den Herstellerwert |
| Federrate | Verbaute Feder (ab Werk 500 lbs, Gr. L/XL). Empfehlung im Hinweis per Faustregel, kalibriert auf diesen Rahmen (97,5 kg → 550 lbs, ±5 lbs/kg) — für Federraten gibt es keine Herstellertabelle, sie hängt vom Übersetzungsverhältnis des Rahmens ab |
| Dämpfer LSC/HSC/Zugstufe (eigener DHX2, „HSC · LSC · Rebound"; ein Zugstufenregler, dafür gilt Fox' LSR-Spalte) | Fox-DHX2-Tabelle 2026 nach **eingestellter Federrate** (500 lbs: LSR 7, LSC 9–10, HSC 4–5; 550 lbs: LSR 6, LSC 7–8, HSC 2–3). Bei Bereichen startet die App am offeneren Ende. Der Standard der Feder bleibt die Serienfeder, eigene Klicks bleiben als Abweichung erhalten |
| Luftdämpfer Fox Float X / Float X2: Startdruck | Fox: Druck in psi = Körpergewicht in lbs, danach Sag. Die App nimmt das eingestellte Gewicht (mit Ausrüstung), gerundet auf 5 psi, und nennt es deshalb „Startwert", nicht Fox-Wert. Maximaldruck: Float X 350, Float X2 bis 2025 300, ab 2026 350 psi |
| Luftdämpfer Fox Float X / Float X2: Klicks | Fox-Tabelle nach **eingestelltem Druck** (bei 20 °C). Bei Bereichen startet die App am offeneren Ende, ein Grenzwert (z. B. 120 psi) zählt zur unteren Zeile. Außerhalb der Tabelle steht kein Fox-Wert |
| Übrige Dämpfer-Klickwerte, Sag-Ziele | Eigene Startwerte des Besitzers (Fox' DHX2-Tabellen 2025 hängen vom Rahmen ab, im Katalog nicht enthalten). Klick-Maxima 16 (LSC/LSR) und 8 (HSC) stammen ebenfalls aus der eigenen Spezifikation; Mondraker's Tabelle für den Performance Elite reicht für leichte Fahrer bis LSC 20 / LSR 17 — Fox veröffentlicht keine Gesamtklicks |
| Dämpfer-Regler (welche es gibt) | Eigener Dämpfer: HSC + LSC + ein Rebound-Regler + Climb-Switch (am Rad geprüft bzw. eigene Spezifikation). Katalog: Factory = 4 Regler, Performance Elite = LSC/LSR (Fox-Handbuch 2025) |
| Temperatur, Luft (Gabel, Reifen) | Gasgesetz auf den **absoluten** Druck bei konstantem Volumen. Angezeigt wird der **Fülldruck bei 20 °C**, mit dem am Rad bei Fahrtemperatur der Zielwert (Fox-Tabelle / deine Reifenwerte) erreicht wird — z. B. Gabel 110 psi Ziel bei 0 °C → 119 psi bei 20 °C füllen. Wer draußen pumpt, nimmt den Zielwert (steht im Hinweis). Fox' Tabellen gelten für 21–24 °C |
| Temperatur, Öl (alle Klickkreise) | Kaltes Öl dämpft stärker → Klicks weiter auf, warm → weiter zu. Kalibriert an den früheren eigenen Kalt-/Warm-Setups (≈ −15 K: LSC +2, übrige +1; +10 K: LSC −1), linear, max. ±3 Klicks, skaliert auf kurze Dials (RockShox: 5 Klicks). Deckt sich mit veröffentlichten Empfehlungen: unter ca. 5 °C Druckstufe 1–3 Klicks öffnen, Zugstufe 1–2 schneller |

Alles sind Startwerte. Werksempfehlung der eigenen Einheit: 4-stellige ID auf ridefox.com.

Der Komponenten-Katalog liegt in [`catalog.json`](app/src/main/resources/catalog/catalog.json):
jeder Wert nennt seine Quelle (Dokument, Modelljahr, Abrufdatum). `owner` = am eigenen Rad geprüft,
`legacy` = noch keinem Dokument zugeordnet (z. B. Kletterhebel beim DHX2 Performance Elite).

**Quellen (Stand 2026):**
- [Fox 36/38 Handbuch 2025](https://tech.ridefox.com/bike/owners-manuals/2979/fork--2025-36mm-or-38mm) — Drucktabellen, Zugstufentabelle, Spacer, Maximaldruck, Klick-Anzahlen, Sag 15–20 %
- Fox 36/38 mit GRIP2, Handbücher [2021](https://tech.ridefox.com/bike/owners-manuals/1082/fork--2021-36mm-or-38mm), [2022](https://tech.ridefox.com/bike/owners-manuals/1144/fork--2022-36mm-or-38mm), [2023](https://tech.ridefox.com/bike/owners-manuals/2830/fork--2023-36mm-or-38mm), [2024](https://tech.ridefox.com/bike/owners-manuals/2930/fork--2024-36mm-or-38mm) — in allen vier Jahren dieselben Werte
- Fox 36 mit GRIP X2: [2026](https://tech.ridefox.com/bike/owners-manuals/3089/fork--2026-36mm), [2027](https://tech.ridefox.com/bike/owners-manuals/3164/fork--2027-36mm); Fox 38: [2026](https://tech.ridefox.com/bike/owners-manuals/3103/fork--2026-38mm), [2027](https://tech.ridefox.com/bike/owners-manuals/3166/fork--2027-38mm) — **2027 mit neuer, deutlich niedrigerer Drucktabelle** (54–104 statt 72–123 psi)
- Fox 40: [2021](https://tech.ridefox.com/bike/owners-manuals/1083/fork--2021-40mm), [2022](https://tech.ridefox.com/bike/owners-manuals/1145/fork--2022-40mm), [2023](https://tech.ridefox.com/bike/owners-manuals/2831/fork--2023-40mm), [2024](https://tech.ridefox.com/bike/owners-manuals/2929/fork--2024-40mm), [2025](https://tech.ridefox.com/bike/owners-manuals/2980/fork--2025-40mm), [2026](https://tech.ridefox.com/bike/owners-manuals/3102/fork--2026-40mm), [2027](https://tech.ridefox.com/bike/owners-manuals/3167/fork--2027-40mm) — Druck nur als Bereich für vier Gewichtsklassen, deshalb Hinweis statt Vorauswahl
- Fox Float X2, Handbücher [2021](https://tech.ridefox.com/bike/owners-manuals/1078/shock--2021-float-x2), [2022](https://tech.ridefox.com/bike/owners-manuals/1148/shock--2022-float-x2), [2023](https://tech.ridefox.com/bike/owners-manuals/2834/shock--2023-float-x2), [2024](https://tech.ridefox.com/bike/owners-manuals/2926/shock--2024-float-x2), [2025](https://tech.ridefox.com/bike/owners-manuals/2984/shock--2025-float-x2) — in allen fünf Jahren dieselben Werte; HSR 8 Klicks aus dem [Tuning Guide](https://serenity-foxfactory.asset.akeneo.cloud/fox_asset_family/media/605_00_253_FLOAT_X2_Tuning_Guide_revA.pdf)
- Fox Float X2 Factory 2026: [Handbuch](https://tech.ridefox.com/bike/owners-manuals/3023/shock--2026-float-x2), [Größen und Hebel](https://ridefox.com/products/float-x2-factory), [Klickzahlen](https://ridefox.com/pages/fox-float-x2)
- Fox Float X 2022–2026: Handbücher [2022](https://tech.ridefox.com/bike/owners-manuals/1147/shock--2022-float-dps-and-float-x), [2023](https://tech.ridefox.com/bike/owners-manuals/2833/shock--2023-float-dps-and-float-x), [2024](https://tech.ridefox.com/bike/owners-manuals/2927/shock--2024-float-sl-and-float-x), [2025](https://tech.ridefox.com/bike/owners-manuals/2983/shock--2025-float-sl-and-float-x), [2026](https://tech.ridefox.com/bike/owners-manuals/3098/shock--2026-float-sl-and-float-x); Größen aus der [Spacer-Tabelle „2022 and later"](https://tech.ridefox.com/img/help/page1147-Z52T/inline/605-01-321_REV_A%20Instruction%20FLOAT%20X%20Volume%20Spacer%20Installation_FINAL.pdf) — das ist eine Kompatibilitätsliste, keine Verkaufsliste
- Fox Float X 2027: [Handbuch](https://tech.ridefox.com/bike/owners-manuals/3173/shock--2027-float-sl-and-float-x), Größen und Klickzahlen [Factory](https://ridefox.com/products/fox-float-x-factory), [Performance Elite](https://ridefox.com/products/my27-fox-floatx-pse)
- [Fox Coil-Dämpfer 2025 (DHX2)](https://tech.ridefox.com/bike/owners-manuals/2981/shock--2025-all-coil-shocks-(dhx2-and-dhx-models)) — Factory vs. Performance Elite, Vorspannung (8 Klicks ab spielfrei, max. 2 Umdrehungen), Sag ~30 %
- [Fox DHX2 2026](https://tech.ridefox.com/bike/owners-manuals/3090/shock--2026-dhx2) — Klicktabelle nach Federrate, beim Factory mit HSR-Spalte
- [Mondraker Level RR](https://mondraker.com/us/en/level-rr1750250055) — 205×65, Federraten je Größe, OnOff Pija. Mondraker nennt ab Werk den DHX2 Performance Elite mit Klicks nur für LSC/LSR ([Setup-Guide 2026](https://mondraker.com/storage/resources/product_group/file/68b5a8ed56c17847278558-level-rr-2026-suspension-setup-guide.pdf)); Fox führt HSC und HSR im Handbuch als „Factory Series only". Der eigene Dämpfer des Besitzers hat aber am Rad geprüft **HSC + LSC und nur einen Rebound-Regler (kein HSR)** — dafür gibt es einen eigenen Katalogeintrag („Fox DHX2 (HSC · LSC · LSR)") als Standard, bewusst ohne Serienname. Factory (alle vier Regler) und Performance Elite (nur LSC/LSR) bleiben im Picker wählbar
- [Blister: Mondraker Level](https://blisterreview.com/gear-reviews/mondraker-level) — Flip-Chip: −5 mm Tretlager, −0,35°
- [OnOff Pija Anleitung](https://www.onoffcomponents.com/uploads/maintances/pija-seatpost-20211130093117-es.pdf) — 280–300 psi, nie über 300, alle 10 h prüfen
- [SRAM Charger 3 Setup](https://www.sram.com/en/rockshox/learn/charger-3-setup), [Super Deluxe Coil Ultimate](https://www.sram.com/en/rockshox/models/rs-sdlc-ult-b1), [Vivid Coil Ultimate](https://www.sram.com/en/rockshox/models/rs-vivc-ult-c1) — RockShox-Klicks und Hebel
- [Pinkbike: Temperatur und Fahrwerk](https://www.pinkbike.com/news/nerding-out-how-temperature-affects-your-suspension.html), [NSMB: Cold Weather Suspension](https://nsmb.com/articles/cold-weather-mountain-bike-suspension/), [Singletracks: Cold-Weather Tuning](https://www.singletracks.com/mtb-gear/tuning-your-mountain-bike-fork-and-shock-for-cold-weather-riding/) — Öl-Viskosität, Klick-Richtung, Druck bei Fahrtemperatur prüfen

Eine Gabel kommt in den Katalog, wenn der Hersteller ihre Regler belegt und Startwerte oder Bereiche
nennt. Fehlt die Gesamtzahl der Klicks, steht im Katalog `"value": null, "unpublished": true` und die
App zeigt „nicht veröffentlicht oder unklar" (Entscheidung 2026-12-27). Eine Drucktabelle ist optional: Ohne Tabelle in den Gewichtszeilen der App (z. B. Öhlins RXF38 – zwei
Kammern, Bereiche je 10 kg, kein Maximaldruck) gilt der Startdruck vom Aufkleber; die gedruckten
Bereiche stehen als Hinweis daneben und werden nie zu einem Einzelwert gemittelt. RockShox-**Gabeln**
sind noch nicht erfasst und laufen über „Eigenes Modell"; mit der Regel oben stünde die fehlende
Gesamtzahl der Rebound-Klicks nicht mehr im Weg.

**Katalog-Recherche 2026-09 (Stichprobe):** Öhlins RXF38 m.2 / m.3 Air 160 / 170 / 180
([m.2](https://www.ohlins.com/en-us/mountain-bike/front-forks/am-rxf38-m-2-air-ttx18-29-44-160),
[m.3](https://www.ohlins.com/en-us/mountain-bike/front-forks/am-rxf38-m-3-air-ttx18-29-44-160):
LSC 16, HSC 3 Positionen, Rebound 16; Druckbereiche je Fahrergewicht: Handbuch S. 9) und die Serienteile von Canyon Spectral CF 8 / Torque AL 8,
Santa Cruz Megatower 90, Trek Slash 9.8 XT Di2 Gen 6, Cube Stereo C:62 SLT und YT Capra MX Core 3 CF
(inkl. Federraten je Größe) — jeder Wert in zwei unabhängigen Durchgängen bestätigt, Details in
[`research/`](research/README.md). Float X Factory (Cube) und Float X Performance
Elite (Canyon) von 2027 sind mit dem Katalog verknüpft; die übrigen Dämpfer dieser Bikes werden als eigenes
Teil vorbefüllt.

**Katalog-Recherche 2027-01:** Serienteile von 17 Bikes ohne Motor: Mondraker Foxy Carbon RR / R 2026 und Summum R 2027,
Commencal Supreme DH V5.2, Clash V3, Meta SX V5 und T.E.M.P.O. V2 (2027), Radon JAB MX 2024 und JAB 2025 — Quelle ist jeweils die
Produktseite des Herstellers (Links in `catalog.json`), jeder Wert in zwei unabhängigen Durchgängen bestätigt. Federraten je Größe
beim Summum R und beim Supreme RockShox. Mit dem Katalog verknüpft sind nur Teile, die nach Modell, Jahr und Maß genau passen (Fox 36/38,
Float X2 bis 2025); die übrigen werden als eigenes Teil vorbefüllt.

**Husqvarna Mountain Cross MC2 2023** ([Herstellerseite, Spezifikationen](https://www.husqvarna-bicycles.com/de-at/models/offroad/mountain-cross/mountain-cross-mc22023.html), abgerufen 2026-10-02): RockShox 35 Gold RL (150 mm), RockShox Deluxe Select+ **Luft** 230×62,5 mm, Motor Shimano EP6. Bei den Bikes oben, deren Recherche-Notiz „Air shock" sagt, ist der Dämpfer jetzt als Luftdämpfer markiert.

**Luftdämpfer:** RockShox veröffentlicht keine Drucktabelle für Dämpfer — der Druck wird über den Sag eingestellt, Startpunkt ist der Rahmenhersteller ([RockShox Support](https://support.rockshox.com/hc/en-us/articles/4412440335643-How-much-air-should-I-have-in-my-RockShox-rear-shock-for-my-rider-weight)). Die App startet deshalb mit einer Faustregel (Fahrergewicht mit Ausrüstung in lbs, auf 5 psi gerundet, temperaturkorrigiert wie die Gabel) und zeigt das als „Startwert", nie als Herstellerwert.

## Drehrichtung (Change 01 — safety fix)

Der Klick-Zähler zählt vom geschlossenen Anschlag aus offen. `+` auf dem Bildschirm hieß früher
„mehr Klicks" (weniger Dämpfung), am Gabel-Dial bedeutet `+` aber mehr Dämpfung. Deshalb gilt eine
strikte Trennung: **Rotation** (↺/↻) nur für Dämpfungskreise, **Quantity** (`+`/`−`) für alles
andere. `↻` (zudrehen) senkt die Zahl, `↺` (aufdrehen) erhöht sie.

## Erweitern

Regeln für Agents und Menschen: [`CLAUDE.md`](CLAUDE.md) und die Skills unter `.claude/skills/`.

- **Neues Gabel-/Dämpfermodell oder Bike:** ein Eintrag in `app/src/main/resources/catalog/catalog.json`
  mit Quelle je Wert (Skill `catalog-data`). Nur verifizierte Herstellerdaten; was fehlt, bleibt leer —
  die App zeigt dann neutrale Hinweise statt erfundener Werte. `CatalogDataTest` sichert die Werte ab.
- **Rahmenspezifisches** (Flip-Chip, Sattelstütze, Federregel): `data/BikeProfile.kt`.
- **Texte:** `res/values/strings.xml` (Englisch) und `res/values-de/strings.xml` (Deutsch), Skill `ui-text`.

## Toolchain

| | Version |
|---|---|
| Android SDK | API **36** |
| AGP | **9.2.0** (built-in Kotlin, KGP **2.2.10**) |
| Gradle | **9.4.1** (Wrapper eingecheckt) |
| Compose | BOM 2026.06.00 |

## Bauen & Testen

```powershell
.\scripts\verify.ps1   # = gradlew verify: Unit- + UI-Tests (Robolectric), Android Lint, beide Varianten, Debug-APKs
```

Varianten: `github` (Sideload, eigener Updater) und `play` (Google Play, ohne Updater — Play
verbietet Selbst-Updates).

## Release, Updates, Rollback

**Jeder Push auf `main` oder `claude/*` ist ein Release** (`.github/workflows/ship.yml`):
Tests → signierte APK → Emulator-Test (Update von der letzten Version + Neuinstallation, je 500
Zufalls-Taps) → GitHub-Release mit APK und `latest.json`. Cloud-Agents pushen ihren
`claude/…`-Branch; der Workflow schiebt ihn nach bestandenen Tests auf `main` und löscht ihn.
Version = `versionBase` (`version.properties`) + Commit-Anzahl, z. B. `0.6.27`. Reine
Doku-/Agent-Änderungen landen auf `main`, erzeugen aber kein Release.

Die App prüft höchstens alle 12 h (oder per „Nach Updates suchen") und bietet neue Versionen
oben an; der Download wird per SHA-256 geprüft, installiert wird über den Android-Installer.
Alle Versionen sind mit demselben Schlüssel signiert.

**Rollback:** GitHub-App → Actions → *Rollback* → *Run workflow* (Feld leer = vorige Version).
Android installiert keine älteren Versionen über neuere, deshalb veröffentlicht der Workflow den
alten App-Code als **neue** Version. Stürzt die App zweimal in 10 Minuten ab, startet sie im
Notfall-Modus mit Update-Prüfung. Details: `.claude/skills/ship/SKILL.md`.

## Cloud-Agent (einmalig einrichten)

1. Claude GitHub App auf diesem Repo installieren: <https://github.com/apps/claude>
2. claude.ai/code → Umgebung bearbeiten → Netzwerk *Custom*: `dl.google.com` hinzufügen und
   „Default-Liste einschließen" anhaken. Setup-Skript:
   `curl -fsSL https://raw.githubusercontent.com/sunra-stardust/suspension-setup/main/scripts/cloud-setup.sh | FORCE_ANDROID_SDK=1 bash`
3. Neue Session im Repo starten und die Änderung beschreiben — sie landet nach grünen Tests
   automatisch als Update auf dem Handy.

## Persistenz

Alles liegt auf dem Gerät: `files/garage.json` (Bikes, Vorlagen, Bedingungen, eigene Werte),
`files/care.json` (Pflege), `files/history.json` (Fahrtenbuch). Geschrieben wird atomar; dazu gibt es
eine Kopie vom letzten Start. Geht etwas schief, sagt die App es, statt still neu anzufangen.

Eigene Änderungen werden **relativ zum Startwert** gespeichert („+12 psi"): Gewicht und Temperatur
verschieben den Startwert, die eigene Abweichung bleibt. Der alte Speicher (vor `garage.json`) wird
beim allerersten Start einmal übernommen und danach nie mehr geschrieben oder gelöscht.

## Lizenzen

Barlow und Barlow Condensed (SIL Open Font License), siehe `licenses/`.
