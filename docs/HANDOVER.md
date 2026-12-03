# Ages of Siege — Handover pentru lansare

## Ce intră în build

- **Campanie offline.** Sunt 18 misiuni în trei capitole. Fiecare victorie pe Normal are un episod de poveste, iar briefingul următor preia firul. Episoadele câștigate se pot reciti. Valurile din capitolele târzii se suprapun mai des, uneori din porți diferite. [Poveste](../core/src/main/kotlin/com/marian1x/agesofsiege/core/CampaignStory.kt) · [Misiuni](../core/src/main/kotlin/com/marian1x/agesofsiege/core/Levels.kt)
- **Royal Armory.** Prima victorie oferă 100 Crown Coins, iar fiecare stea nouă oferă 20. Stelele din profilurile existente sunt luate în calcul. Monedele deblochează șase skinuri și trei upgrade-uri de cont ale căror bonusuri se aplică în Offline Evolution. Glory rămâne moneda War Council. [Catalog](../core/src/main/kotlin/com/marian1x/agesofsiege/core/Armory.kt) · [Profil](../core/src/main/kotlin/com/marian1x/agesofsiege/core/Profile.kt)
- **Offline Evolution.** Keep-ul se poate îmbunătăți până la nivelul 5 și gestionează erele și Orbital Ark. Rivalul cercetează în ritm propriu, explorează, cucerește tabere, construiește baze și lansează raiduri din ele. Jucătorul poate recuceri bazele. Timpul se oprește în fundal. Marșurile și proprietatea se păstrează în salvare. [Simulare](../core/src/main/kotlin/com/marian1x/agesofsiege/core/Campaign.kt) · [Strategia rivalului](../core/src/main/kotlin/com/marian1x/agesofsiege/core/RivalStrategy.kt)
- **Cameră și recrutare.** Zoom-out-ul rămâne în bază, iar Realm se deschide prin buton. Rotația urmează sensul gestului pe ecran. Army afișează totalul, trupele la bază și trupele plecate pentru fiecare tip. Contorul de locuri libere rămâne vizibil în timpul derulării. [Cameră](../app/src/main/java/com/marian1x/agesofsiege/game/CameraController.kt) · [Army](../app/src/main/java/com/marian1x/agesofsiege/ui/ArmyPanel.kt)
- **Arcade și online.** Artillery Barrage, Gold Rush și Turbo Rampage sunt jucabile offline. Online Evolution are un prototip de economie persistentă cu atelier. Marșurile autoritative, alianțele și finalul Orbital Ark online sunt lucrări viitoare. [Roadmap](ROADMAP.md)

## Build și verificare

```powershell
.\gradlew.bat :core:test :gameserver:test :app:assembleDebug :app:assembleRelease --console=plain
```

Versiunea din GitHub folosește numărul de commituri. Workflow-ul rulează testele simulării și publică APK-ul semnat pentru testeri când cheia de release este configurată. [Workflow](../.github/workflows/build.yml) · [Release-uri APK](https://github.com/marian1x/towerdefence/releases)

Testele JVM acoperă continuitatea celor 18 episoade, monedele fără dublare, salvarea Keep-ului, rivalul care evoluează până în Cyberpunk, raidurile din baze și recrutarea în timpul expedițiilor. Pe emulator s-au verificat deschiderea magazinului cu un profil existent, reluarea unui episod, ecranul Keep, afișajul Army, intrarea în Realm prin buton și ambele săgeți de rotație. Mai sunt de verificat gesturile cu două degete și actualizarea de la APK-ul precedent pe telefoane reale. O pornire s-a blocat pe emulator și a mers după repornire. Reproduceți separat pornirea la rece pe telefon înainte de a trage concluzii despre cauză. [Teste de progres](../core/src/test/kotlin/com/marian1x/agesofsiege/core/CampaignProgressTest.kt) · [Teste de campanie și recrutare](../core/src/test/kotlin/com/marian1x/agesofsiege/core/CampaignTest.kt)

## Ordinea propusă înainte de lansare

| Prioritate | Schimbare | Cum verificăm |
| --- | --- | --- |
| 1 | Stabilitatea versiunii semnate | Pe un telefon modest și unul mediu, parcurgeți pornire la rece, instalare peste build-21, revenire din fundal și o sesiune continuă de 20 de minute. Verificați păstrarea stelelor, skinurilor, cetății și expedițiilor. Dacă apare un blocaj la pornire, măsurați separat inițializarea Filament și încărcarea scenei. |
| 2 | Controlul camerei și selecția clădirilor | Pe ecrane de dimensiuni diferite, testați zoom-out până la limită, rotirea în ambele sensuri și selectarea clădirilor lipite. Dacă se confundă țintele, accentuați conturul modelului și numele selecției înainte de a introduce un gest suplimentar. |
| 3 | Primele zece minute | Observați cinci jucători noi fără să le explicați meniul. Verificați dacă pot construi, câștiga prima luptă, găsi Armory și porni misiunea următoare. Începeți cu locul în care se blochează cei mai mulți. Încercați o trecere scurtă de la episodul de victorie la următoarea hartă. |
| 4 | Grafică și feedback în luptă | Prioritizați silueta turnurilor și a inamicilor, lizibilitatea proiectilelor și feedbackul de la impact. Testați aceleași cadre cu aglomerație mare în capitolul 3 și reduceți efectele care ascund ținta sau îngreunează controlul. |
| 5 | Balans și retenție | Comparați progresul în campanie și Offline Evolution pe mai multe semințe și dificultăți. Urmăriți unde abandonează jucătorii, câte încercări cere fiecare misiune și dacă primul raid al rivalului lasă timp să se pregătească. După testul închis, încercați un set cosmetic înaintea unui sezon online complet sau a acceleratoarelor plătite. |

## Candidatul pentru Google Play

- **Distribuție.** Pregătiți un AAB pentru Play și păstrați instalarea APK-urilor de pe GitHub în varianta de distribuție directă. Manifestul comun include acum `REQUEST_INSTALL_PACKAGES` pentru updaterul GitHub. Eliminați permisiunea și fluxul de autoinstalare din varianta Play și verificați manifestul rezultat. [Android App Bundle](https://developer.android.com/guide/app-bundle) · [Politica pentru instalarea pachetelor](https://support.google.com/googleplay/android-developer/answer/12085295)
- **Semnare și dispozitive.** Înainte de primul upload, decideți dacă testerii GitHub trebuie să poată instala versiunea Play peste APK-ul existent și probați această migrare cu semnarea aleasă. Proiectul țintește API 37. Verificați pachetul final pe dispozitive cu pagini de memorie de 16 KB, inclusiv bibliotecile native Filament. [Play App Signing](https://developer.android.com/studio/publish/app-signing) · [Compatibilitate 16 KB](https://developer.android.com/guide/practices/page-sizes)
- **Test închis și pagina magazinului.** Pregătiți capturi reale, clasificarea de conținut, politica de confidențialitate și Data safety pe baza fluxurilor active. Conturile personale create după 13 noiembrie 2023 au nevoie de minimum 12 testeri înscriși continuu timp de 14 zile înainte de cererea de acces la producție. [Cerințe de testare](https://support.google.com/googleplay/android-developer/answer/14151465) · [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)
