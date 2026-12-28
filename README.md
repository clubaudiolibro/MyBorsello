# MyBorsello

App Android personale per tenere entrate, uscite, voci periodiche e investimenti.
I dati restano sul telefono; l'unico invio possibile è il backup facoltativo sul tuo Google Drive.

## Installare l'app (dal telefono)

1. Apri la pagina [Releases](https://github.com/clubaudiolibro/MyBorsello/releases/latest) di questa repository.
2. Tocca il file `MyBorsello-vX.Y.Z.apk` per scaricarlo.
3. Aprilo dalle notifiche o dall'app **File**, cartella Download.
4. La prima volta Android chiede di permettere l'installazione da quella app (browser o File): tocca
   **Impostazioni**, attiva **Consenti da questa origine**, torna indietro e tocca **Installa**.
5. Apri MyBorsello e scrivi il saldo che hai in banca e la data.

Per aggiornare si fa allo stesso modo: l'app nuova si installa sopra la vecchia e i dati restano.
**Non disinstallarla** prima di aggiornare, altrimenti i dati si cancellano.

## Widget sulla Home

Tieni premuto un punto vuoto della Home, tocca **Widget**, cerca **MyBorsello** e trascina il widget **Investimenti** (4x1).
La percentuale è il guadagno sui soli tipi accesi tra fondi, Bitcoin e buoni; azioni e libretti non sono contati.
I prezzi si aggiornano da soli ogni 6 ore circa.

## Backup su Google Drive (una volta sola)

Google deve sapere che quest'app ha il permesso di scrivere sul tuo Drive. Si usa lo **stesso
progetto Google Cloud di FilmShelf**.

1. Apri [console.cloud.google.com](https://console.cloud.google.com/) e in alto scegli il progetto di FilmShelf.
2. Menu ☰ → **API e servizi** → **Libreria** → cerca **Google Drive API**: deve risultare **Abilitata**.
3. Menu ☰ → **Google Auth Platform** → **Client** → **Crea client**.
4. Compila così:
   - Tipo di applicazione: **Android**
   - Nome: `MyBorsello`
   - Nome del pacchetto: `it.clubaudiolibro.myborsello`
   - Impronta del certificato SHA-1: `42:E4:CC:E0:46:CF:93:26:60:1B:66:B7:C2:44:D4:BA:2C:A4:83:4B`
5. Tocca **Crea**. Non c'è niente da scaricare né da copiare nell'app.
6. Se in **Google Auth Platform → Pubblico** il progetto è in "Test", controlla che il tuo
   indirizzo Gmail sia tra gli **utenti di prova**.
7. Nell'app: **Altro** → **Copia settimanale**.

Il file su Drive **non è cifrato** (scelta voluta).

## La chiave di firma

L'APK è firmato con una chiave salvata solo nei secret della repository (`SIGNING_KEYSTORE` e
`SIGNING_PASSWORD`). Deve restare **sempre la stessa**, altrimenti gli aggiornamenti non si installano
sopra. GitHub non permette di rileggere i secret: conserva la tua copia del file
`MyBorsello-chiave-di-firma.txt` (per esempio in un gestore di password).

## Pubblicare una versione nuova

Si cambia `versione.txt`: nella prima riga il numero nuovo (`X.Y.Z`), sotto le novità. Appena la modifica
arriva su `main`, la Action **Release** compila l'APK firmato e crea da sola il tag e la Release.
Ogni pull request che cambia l'app deve aggiornarlo, così esce come versione nuova subito dopo il merge.
Creare a mano un tag `vX.Y.Z` o una Release dal sito funziona ancora. A ogni modifica su `main`
la Action **Compila e verifica** esegue i test e prova l'APK su un telefono simulato.

## Come è fatta

- `core/`: saldo, previsione, scadenze, buoni postali, prezzi, backup. Non dipende da Android.
- `app/`: schermate (Jetpack Compose), database (Room), Drive, blocco con impronta.
- Widget: `app/src/main/java/it/clubaudiolibro/myborsello/widget/`, regole in `core/` (`WidgetRules.kt`).
- Colori, caratteri e forme: `app/src/main/java/it/clubaudiolibro/myborsello/ui/theme/Theme.kt`.
- Ogni modifica al database richiede una migrazione (gli schemi stanno in `app/schemas/`).
- Negli esempi e nei test ci sono solo dati inventati.

## Licenze

Carattere [Sora](docs/LICENSE-Sora-OFL.txt), SIL Open Font License.
Il file `DriveBackup.kt` deriva da quello di FilmShelf (GPL-3.0-or-later).
