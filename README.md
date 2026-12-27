[English →](README.en.md)

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/banner-it-dark.svg">
    <img src="docs/assets/banner-it-light.svg" alt="Trova il socio: chi è il socio segreto? Le probabilità, carta dopo carta." width="100%">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/DottorBooom/trova-il-socio-project/releases/latest"><img src="https://img.shields.io/github/v/release/DottorBooom/trova-il-socio-project?label=release&color=1F4A38" alt="Ultima versione"></a>
  <a href="https://github.com/DottorBooom/trova-il-socio-project/actions/workflows/build.yml"><img src="https://github.com/DottorBooom/trova-il-socio-project/actions/workflows/build.yml/badge.svg?branch=main" alt="Stato della CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licenza-MIT-B97D12" alt="Licenza MIT"></a>
  <img src="https://img.shields.io/badge/Android-9%2B-2B6A38" alt="Android 9 o successivo">
  <img src="https://img.shields.io/badge/permessi-zero-2B6A38" alt="Zero permessi">
  <a href="docs/benchmarks.md#replay"><img src="https://img.shields.io/badge/replayGames-exact-234C86" alt="Replay delle partite esatto al bit"></a>
</p>

<p align="center"><a href="#installazione">Installazione</a> · <a href="#come-si-usa-al-tavolo">Come si usa</a> · <a href="#aiutami-con-partite-reali">Partite reali</a> · <a href="#per-chi-vuole-contribuire-o-fare-un-fork">Docs</a></p>

# Trova il socio

**L'app Android per la briscola chiamata (briscola a 5) che calcola chi è il socio segreto.**

## Cos'è in 30 secondi

Uno chiama una carta, chi ce l'ha è il suo socio, e nessun altro lo sa. Tu tocchi le carte man mano che escono, e dopo ognuna l'app ti dice **quanto è probabile che ciascun giocatore sia il socio**.

Lo fa con una stima bayesiana: immagina migliaia di distribuzioni compatibili con le carte viste, e dà più peso a quelle in cui le giocate avrebbero avuto senso. Poi ti spiega **perché** una percentuale è salita o scesa.

- **È un aiuto a ragionare.** Vede solo quello che vedi tu, e decidi tu quanto fidarti.
- **Non è un trucco.** Niente telecamera e niente carte degli altri: le informazioni le inserisci tu. Usala solo se al tavolo siete d'accordo.
- **Resta tutto sul telefono.** Funziona offline, senza account, senza server e con zero permessi.

**Quanto ci prende?** Finora è stata misurata solo contro giocatori simulati. Dopo la quarta presa, con la tua mano inserita e la carta chiamata ancora nascosta, mette il socio vero al primo posto tra il 58% e il 65% delle volte; tirando a caso sarebbe il 33%. Con persone vere non lo sappiamo ancora: [ci servono partite](#aiutami-con-partite-reali).

## Anteprima

<p align="center">
  <img src="docs/assets/demo.gif" width="320" alt="Si gioca l'asso di denari, le percentuali cambiano, si apre Perché e poi l'Archivio">
  <br>
  <sub>Paolo carica l'asso sulla presa di chi ha chiamato: passa dal 35% al 73%. Poi "Perché" e l'Archivio.</sub>
</p>

<table align="center">
  <tr>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/it/01-call.png"><img src="docs/assets/screenshots/it/01-call.png" width="180" alt="La chiamata, e il globo per cambiare lingua"></a><br><sub>La chiamata, e il globo per cambiare lingua</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/it/02-table.png"><img src="docs/assets/screenshots/it/02-table.png" width="180" alt="Le probabilità dopo ogni carta"></a><br><sub>Le probabilità dopo ogni carta</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/it/03-called-card.png"><img src="docs/assets/screenshots/it/03-called-card.png" width="180" alt="Non ho la carta chiamata"></a><br><sub>"Non ho la carta chiamata"</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/it/04-why.png"><img src="docs/assets/screenshots/it/04-why.png" width="180" alt="Perché: che cosa ha pesato"></a><br><sub>"Perché": che cosa ha pesato</sub></td>
    <td align="center" valign="top" width="20%"><a href="docs/assets/screenshots/it/05-archive.png"><img src="docs/assets/screenshots/it/05-archive.png" width="180" alt="L'archivio, da condividere o salvare"></a><br><sub>L'archivio, da condividere o salvare</sub></td>
  </tr>
</table>

## Come si usa al tavolo

1. **Inserisci i nomi e la chiamata.** I nomi vanno nell'ordine in cui siete seduti, in senso orario. Poi chi sei, chi ha chiamato, quale carta e chi apre. Se inserisci anche le tue otto carte, la stima migliora molto.
2. **Tocca le carte man mano che escono.** L'app sa a chi tocca e aggiorna le percentuali. Se sbagli, usa **Annulla**, o tocca una carta sul tavolo per correggere chi l'ha giocata.
3. **Non hai la carta chiamata?** Se non hai inserito la mano, puoi dirlo all'app con **Non ho…**: ti esclude dai possibili soci, e resta tra te e lei. Con la prima presa al buio te lo chiede dopo che è stato dichiarato il seme.
4. **Tocca Perché** per vedere quali giocate hanno pesato di più su ogni giocatore.
5. **Tocca Nuova per chiudere.** Se la carta chiamata non è uscita, l'app ti chiede chi era il socio. La partita finisce nell'**Archivio**, che conserva le ultime 200.

In **Regole** trovi ciò che cambia da tavolo a tavolo: senso di gioco, punti oltre 61 e prima presa al buio.

## Installazione

1. Dal telefono, **[scarica l'APK](https://github.com/DottorBooom/trova-il-socio-project/releases/latest/download/trova-il-socio-latest.apk)**, oppure sceglilo dalla [pagina dell'ultima versione](https://github.com/DottorBooom/trova-il-socio-project/releases/latest).
2. Apri il file. La prima volta Android ti chiede di consentire al browser di **installare app sconosciute**: consenti e torna indietro.
3. Tocca **Installa**. Se Play Protect avvisa che non conosce lo sviluppatore, scegli di installare comunque.

Serve Android 9 o successivo. L'app **non chiede nessun permesso**.

- **Samsung:** se il *Blocco automatico* (Auto Blocker) impedisce l'installazione, disattivalo in *Impostazioni > Sicurezza e privacy*, installa l'app e riattivalo.
- **Aggiornamenti:** installa la nuova versione sopra la vecchia, senza disinstallare. Partita in corso e archivio restano.
- **Cambio telefono:** prima esporta l'archivio con **Archivio → Salva tutto**. Contiene i nomi dei giocatori, quindi è escluso apposta dai backup e dal trasferimento di Android.

<details>
<summary>Verificare il file scaricato (facoltativo)</summary>

Scarica anche [`trova-il-socio-latest.apk.sha256`](https://github.com/DottorBooom/trova-il-socio-project/releases/latest/download/trova-il-socio-latest.apk.sha256) nella stessa cartella, poi:

```sh
sha256sum -c trova-il-socio-latest.apk.sha256
```

Su Windows, in PowerShell, confronta il codice a mano con `Get-FileHash trova-il-socio-latest.apk`.

</details>

## Ultima versione

**`v1.3.0`**

- **Italiano e inglese.** Segue la lingua del telefono, e il globo in alto a destra la cambia anche a metà partita.

Dalle versioni 1.2:

- **"Non ho la carta chiamata",** anche dopo una prima presa al buio.
- **"Perché" più chiaro:** separa l'effetto di avere una carta in meno da quello della carta scelta.
- **Archivio** delle ultime 200 partite, da esportare in JSON o `.zip` senza nomi.
- **Calcolo verificabile:** una partita esportata si ripete su un PC con gli stessi identici numeri (`diff = 0`).

## Aiutami con partite reali

L'app ha giocato migliaia di partite contro bot, ma **la sua accuratezza con persone vere non è mai stata misurata**. Le tue partite servono, in quest'ordine:

1. **a misurare** quanto ci prende davvero, e a tarare il modello probabilistico di oggi;
2. **solo con abbastanza partite pulite,** eventualmente affiancate a simulazioni, a sperimentare modelli di machine learning o reti neurali.

### Come mandarle

1. Gioca con l'app tenendo spento **Partita di prova**, e alla fine indica chi era il socio, se lo sai.
2. Apri **Archivio**. **Condividi tutto** manda uno `.zip` con tutte le partite; toccandone una puoi condividere il suo file JSON.
3. Invia il file a **`dademarti999@gmail.com`** con oggetto **`[Dataset] Briscola a 5`**.

> Inviando il file acconsenti all'uso anonimo del dataset a fini di ricerca/miglioramento del modello (CC0).

### Che cosa c'è nel file

- **Nessun nome e nessun ID del dispositivo.** I giocatori sono `G1`-`G5`, e `G1` è chi apre la prima presa. Ci sono le carte, le regole, le stime e l'orario della partita.
- **Un limite da conoscere.** Il file dice qual era il tuo posto (`userSeat`). Se il tavolo non cambia mai posto, gli altri si possono riconoscere da una partita all'altra dalla distanza da te in senso orario: non si sa chi sono, ma si capisce che sono gli stessi.
- **L'email** mostra il tuo indirizzo a chi la riceve, ma non entra nel dataset.

### Regole supportate

Briscola a 5 con 40 carte, 8 a testa; si chiama il valore e poi il seme, e ci si può chiamare da soli. Il file registra queste varianti:

| Campo in `rules` | Che cosa dice |
|---|---|
| `direction` | gioco in senso antiorario o orario |
| `raiseOnlyOnTwo` | si va oltre 61 solo chiamando il 2 |
| `blindFirstTrick` | prima presa al buio: mai, con il 2 da un certo punteggio, sempre |
| `blindMinTarget` | da quanti punti, con il 2 |
| `trumpCountsInBlindTrick` | se la briscola vale anche nella presa al buio |

Al tuo tavolo si gioca in un altro modo? [Raccontamelo in una issue](https://github.com/DottorBooom/trova-il-socio-project/issues/new?template=model_or_rules.yml).

### Come vengono usate

I doppioni si tolgono con `gameId`. Le partite di prova (`isTest: true`) si scartano, e quelle con correzioni (`hasCorrections: true`) si tengono a parte. Ogni file si controlla con `replayGames`. Tutti i campi sono descritti nel [formato dei file](docs/game-format.md).

## Per chi vuole contribuire o fare un fork

La documentazione tecnica è in inglese:

| Documento | Che cosa spiega |
|---|---|
| [Algorithm](docs/algorithm.md) | il modello probabilistico, il campionamento, i parametri e le idee per il machine learning |
| [Architecture](docs/architecture.md) | i moduli, le scelte di progetto, come fare un fork o provare un altro modello |
| [Benchmarks](docs/benchmarks.md) | tempi su PC, emulatore e telefono, accuratezza contro i bot |
| [Game format](docs/game-format.md) | il formato JSON delle partite esportate |
| [Contributing](CONTRIBUTING.md) | come compilare, provare e proporre modifiche |

Hai trovato un errore o vuoi proporre qualcosa? [Apri una issue](https://github.com/DottorBooom/trova-il-socio-project/issues/new/choose), anche in italiano.

Il codice è distribuito con licenza [MIT](LICENSE).
