# AGENTS.md – RollingBall

Plan și reguli de lucru pentru oricine (om sau agent AI) modifică proiectul.

## 1. Scop

Joc Android pentru telefon, în portret: **„Fugi de pisică”**. Un ghem de ață, aflat în partea de
jos a ecranului, înaintează pe un drum cu ramificații, urmărit de o pisică. Jucătorul virează la
stânga sau la dreapta ca să scape cât mai mult timp și să-și bată recordul.

## 2. Regulile jocului (versiunea 2)

| Regulă | Comportament |
|---|---|
| Mișcare | Ghemul înaintează singur; viteza crește de la 3 la 6 lățimi de drum pe secundă. |
| Ramificații | La fiecare 5–9 lățimi de drum; 40% stânga, 40% dreapta, 20% ambele. |
| Fundături | 35% dintre intersecții (nu primele două) au zid în față: trebuie virat. |
| Alegere | Glisare stânga/dreapta, sau atingere pe jumătatea stângă/dreaptă, înainte de intersecție. |
| Fără comandă | Merge drept; la o fundătură se lovește de zid. |
| Comandă spre o parte inexistentă | Se ignoră la următoarea intersecție. |
| Comandă întârziată | Se acceptă dacă a trecut cu cel mult 0,5 lățimi de drum de intersecție (la zid: până la lovire). |
| Pisica | Pornește la 2,4 lățimi în urmă și se apropie încet. Un viraj reușit o îndepărtează cu 0,4. |
| Lovire de zid | Ghemul ricoșează pe o ramificație, iar pisica se apropie cu 1; telefonul vibrează. |
| Viraj | Ramificația devine drumul principal; camera se rotește 90° în 0,35 s. |
| Final | Pisica prinde ghemul la distanța 0,6. O atingere pornește o rundă nouă. |
| Scor | Distanța parcursă; recordul se păstrează pe telefon. |
| Revenire în aplicație | Jocul așteaptă o atingere înainte să continue. |

## 3. Arhitectură

```
MainActivity  ->  GameView (desen, atingere, buclă de cadre)  ->  Game (reguli)
```

- `Game.kt` este Kotlin pur, **fără importuri `android.*`**, ca să poată fi testat cu JUnit.
  Poziția bilei se măsoară de-a lungul drumului curent, în lățimi de drum. La viraj, originea
  se mută în intersecție, deci nu sunt necesare coordonate globale.
- `GameView.kt` desenează cu `Canvas`, fără motor de joc și fără imagini. Bila stă mereu la
  66% din înălțime, ca pisica să aibă loc în spate; drumul se mișcă sub el. La viraj, lumea este rotită în jurul bilei, așa că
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

- [ ] Aplicația pornește pe tot ecranul, cu ghemul și pisica, iar drumul se mișcă.
- [ ] Glisarea și atingerea intră pe ramificația corectă, cu rotire lină; pisica ia și ea virajul.
- [ ] La o fundătură fără comandă, ghemul ricoșează, telefonul vibrează și pisica se apropie.
- [ ] Când pisica prinde ghemul apare ecranul final; o atingere pornește o rundă nouă.
- [ ] Recordul rămâne după închiderea aplicației.
- [ ] După trimiterea în fundal, jocul așteaptă o atingere și reia din același loc.

## 9. Plan pe etape

- [x] **Etapa 1 – prototip:** drum infinit, ramificații, viraje, iconiță, teste, Codemagic.
- [x] **Etapa 2 – „Fugi de pisică”:** urmărire, fundături, viteză crescătoare, record.
- [ ] **Etapa 3 – verificare:** build verde și testare pe telefon; reglarea dificultății.
- [ ] **Etapa 4 – distracție (de confirmat):** peștișori care opresc pisica, bălți, animații,
  sunet, iconiță cu pisică.
- [ ] **Etapa 5 – distribuție (opțional):** APK semnat cu cheie proprie; pentru Google Play
  este nevoie de un targetSdk mai nou (se actualizează tot setul de versiuni).
