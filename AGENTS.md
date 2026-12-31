# AGENTS.md – RollingBall

Plan și reguli de lucru pentru oricine (om sau agent AI) modifică proiectul.

## 1. Scop

Joc Android pentru telefon, în portret: o bilă aflată în partea de jos a ecranului înaintează
pe un drum. La intervale aleatorii apar ramificații la stânga, la dreapta sau în ambele părți.
Jucătorul poate intra pe o ramificație și continuă pe ea, unde apar alte ramificații, la nesfârșit.

## 2. Regulile jocului (versiunea 1)

| Regulă | Comportament |
|---|---|
| Mișcare | Bila înaintează singură, cu viteză constantă (3 lățimi de drum pe secundă). |
| Ramificații | La fiecare 5–9 lățimi de drum; 40% stânga, 40% dreapta, 20% ambele. |
| Alegere | Glisare stânga/dreapta, sau atingere pe jumătatea stângă/dreaptă, înainte de intersecție. |
| Fără comandă | Bila continuă drept. |
| Comandă spre o parte inexistentă | Se ignoră la următoarea intersecție. |
| Comandă întârziată | Se acceptă dacă bila a trecut cu cel mult 0,5 lățimi de drum de intersecție. |
| Viraj | Ramificația devine drumul principal; camera se rotește 90° în 0,35 s. |
| Scor | Distanța parcursă și numărul de ramificații luate. |
| Final | Nu există „game over”; drumul este infinit. |

## 3. Arhitectură

```
MainActivity  ->  GameView (desen, atingere, buclă de cadre)  ->  Game (reguli)
```

- `Game.kt` este Kotlin pur, **fără importuri `android.*`**, ca să poată fi testat cu JUnit.
  Poziția bilei se măsoară de-a lungul drumului curent, în lățimi de drum. La viraj, originea
  se mută în intersecție, deci nu sunt necesare coordonate globale.
- `GameView.kt` desenează cu `Canvas`, fără motor de joc și fără imagini. Bila stă mereu la
  80% din înălțime; drumul se mișcă sub ea. La viraj, lumea este rotită în jurul bilei, așa că
  ramificația aleasă pornește din aceeași poziție de pe ecran și se rotește lin în sus.
- `MainActivity.kt` gestionează ecranul complet și pauza/reluarea.

## 4. Structura proiectului

```
settings.gradle, build.gradle, gradle.properties, codemagic.yaml, .gitignore
app/build.gradle
app/src/main/AndroidManifest.xml
app/src/main/java/com/example/rollingball/{MainActivity,GameView,Game}.kt
app/src/main/res/{values/strings.xml, drawable/ic_launcher.xml}
app/src/test/java/com/example/rollingball/GameTest.kt
```

## 5. Versiuni (nu se schimbă fără acordul proprietarului)

- Android Gradle plugin 8.1.0, Kotlin 1.9.0, Java 17 (`jvmTarget '17'`)
- compileSdk 34, targetSdk 34, minSdk 24
- `androidx.core:core:1.12.0`, `androidx.appcompat:appcompat:1.6.1`, `junit:junit:4.13.2`
- `kotlin-bom:1.9.0` (evită erorile de clase duplicate)

## 6. Build și publicare

- **Nu se face build local.** Codul se urcă pe GitHub și se compilează pe Codemagic.
- Repository: `https://github.com/ursulicadelia-art/RollingBall.git` (public), ramura `main`.
- Codemagic: `mac_mini_m1`, `gradle` preinstalat. Nu se adaugă fișiere Gradle wrapper.
- Dacă versiunea Gradle preinstalată strică build-ul, se descarcă Gradle 8.14.1 în scriptul de
  build; versiunile proiectului nu se schimbă.
- Rezultat: `app/build/outputs/apk/debug/app-debug.apk`.
- Fiecare build debug are altă cheie de semnare: dezinstalează aplicația veche înainte de instalare.

Prima configurare: creează un repository gol (fără README și `.gitignore`), fă push la `main`,
apoi în Codemagic alege **Add application**, selectează repository-ul și pornește workflow-ul
`Android Debug Build`.

## 7. Reguli de cod

- Textele afișate stau în `strings.xml`, în limba română.
- Regulile noi merg în `Game.kt` și primesc un test în `GameTest.kt`.
- În `onDraw` nu se creează obiecte `Paint`, `Path` sau `Shader`.
- Fără permisiuni și fără servicii în fundal, decât dacă proprietarul cere.
- Fără tokenuri, parole sau chei în fișiere (repository-ul este public).

## 8. Verificare

Automat (Codemagic): `gradle testDebugUnitTest assembleDebug`.

Manual, pe telefon:

- [ ] Aplicația pornește pe tot ecranul, cu bila jos, și drumul se mișcă.
- [ ] Glisarea și atingerea intră pe ramificația corectă, cu rotire lină.
- [ ] Fără comandă, bila merge drept.
- [ ] Pe drumul nou apar alte ramificații.
- [ ] După trimiterea în fundal, jocul reia din același loc.

## 9. Plan pe etape

- [x] **Etapa 1 – prototip:** drum infinit, ramificații, viraje, scor, iconiță, teste, Codemagic.
- [ ] **Etapa 2 – verificare:** primul build verde și testarea pe telefon; reglarea vitezei,
  a distanței dintre ramificații și a sensibilității la glisare.
- [ ] **Etapa 3 – provocare (de confirmat):** viteză crescătoare, obstacole sau capăt de drum,
  „game over”, cel mai bun scor salvat.
- [ ] **Etapa 4 – aspect (de confirmat):** perspectivă, decor, sunet, vibrație, buton de pauză.
- [ ] **Etapa 5 – distribuție (opțional):** APK semnat cu cheie proprie; pentru Google Play
  este nevoie de un targetSdk mai nou (se actualizează tot setul de versiuni).
