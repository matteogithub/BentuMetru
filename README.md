# BentuMetru ⛵️

BentuMetru valuta la **propulsione a vela** ora per ora combinando vento, raffiche e moto ondoso per il tuo profilo e la tua barca.

**[Scarica BentuMetru 1.4.1 per Android](https://github.com/matteogithub/BentuMetru/releases/download/v1.4.1/BentuMetru.apk)** · [Tutte le release](https://github.com/matteogithub/BentuMetru/releases)

Nella 1.4.1 la vela e la scia disegnano la B di BentuMetru. Apri il menu **⋮** per vedere la versione installata accanto a **Info**. Tocca **Info** per leggere anche il numero di build.

## Semaforo V2

Un solo calcolo alimenta scheda oraria, grafico, mappa, fasce verdi, confronto fra preferiti, widget e avvisi. Il più basso fra **spinta**, **controllo** e **mare** determina il colore. Un temporale impone il rosso. Il grafico riporta le ore per colore e segnala le ore senza valutazione.

| Propulsione | Punteggio | Solo spinta, profilo Crociera |
|---|---|---|
| 🔴 Bassa | sotto 40 | meno di 3,5 kn |
| 🟠 Mediocre | da 40 a meno di 60 | da 3,5 a meno di 4,75 kn |
| 🟡 Discreta | da 60 a meno di 80 | da 4,75 a meno di 6 kn |
| 🟢 Ottima | da 80 | da 6 kn |

Il vento medio determina la spinta. Il vento eccessivo, le raffiche e il mare possono abbassare il risultato. Leggi la causa indicata sotto il colore per distinguere la bonaccia dal superamento delle soglie. La [nota metodologica](docs/metodo-v2.md) raccoglie formule, limiti, simulazione annuale a Cagliari e protocollo di validazione.

### Limiti d’uso

Il semaforo non valuta la sicurezza della navigazione. Consulta sempre i bollettini ufficiali. Rotta, velatura, caratteristiche dello scafo, esperienza dell’equipaggio e condizioni locali possono cambiare molto la resa reale. La taratura richiede ancora confronti con uscite in mare.

### Leggere le previsioni

- Il riepilogo apre con la fascia verde più lunga del giorno. Per impostazione iniziale include solo ore interamente di luce. Il comando **Includi la notte** cambia anche le fasce del widget e degli avvisi.
- Il grafico mostra vento e raffiche in nodi e onda in metri. Le barre sotto i giorni indicano la valutazione con il colore e l’altezza. Tocca una riga per leggere i dettagli e tornare allo stesso punto della lista.
- Vento e onde indicano la provenienza. La freccia mostra dove soffia il vento. Per distinguere vento da terra o dal mare indica verso quale settore si trova il largo. La distanza dalla cella meteo aiuta a interpretare situazioni sotto costa.
- Il profilo imposta le soglie. Il tipo di barca suggerisce una lunghezza al galleggiamento che puoi correggere. La lunghezza entra nel calcolo del mare. Il confronto con ItaliaMeteo è disponibile su parte del territorio e delle ore.
- Senza altezza dell’onda, raffica o codice meteo manca la valutazione. Se manca il periodo, il modello usa 4 secondi e lo segnala. La pioggia è separata dal punteggio.

### In banchina

Usa la ricerca, la posizione facoltativa o la mappa. Con la stella puoi salvare punti personalizzati. Nel menu **Confronta preferiti** scegli durata minima e fascia oraria, per esempio tre ore fra le 9 e le 18. Ogni località usa il proprio fuso. L’ora finale è esclusa.

L’app conserva l’ultima previsione sul dispositivo e mostra l’età dei dati. Il widget e gli avvisi facoltativi usano la copia locale. Gli avvisi segnalano cambi di stato osservati dal controllo periodico di Android. Possono arrivare in ritardo o saltare un intervallo. Non acquisiscono la posizione e non aggiornano le previsioni in background. Per dati nuovi apri l’app e aggiorna.

### Sviluppo e verifica

Apri il progetto in Android Studio con SDK 37. In `local.properties` configura `sdk.dir` e, per la mappa, `MAPS_API_KEY`. Senza chiave l’app nasconde la mappa.

- `./gradlew testDebugUnitTest lintRelease assembleRelease assembleDebugAndroidTest` controlla calcoli, flussi dati e build con R8. La release locale richiede firma separata.
- `./gradlew connectedDebugAndroidTest` esegue i test Compose su dispositivo o emulatore.
- `python3 tools/test_validate.py` verifica il calcolo del kappa pesato e il conteggio dei verdi giudicati rossi.
- Il [modello per GitHub Actions](docs/android-workflow.yml) contiene gli stessi controlli. Per attivarlo, spostalo in `.github/workflows/android.yml` con un account abilitato a modificare i workflow.

### Dati, privacy e licenze

Codice distribuito con [licenza MIT](LICENSE). Dati elaborati da [Open-Meteo](https://open-meteo.com/) e confronto con [ItaliaMeteo–ARPAE](https://open-meteo.com/en/docs/italia-meteo-arpae-api) tramite Open-Meteo, con attribuzione [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Il piano gratuito di Open-Meteo è riservato agli usi non commerciali e richiede meno di 10.000 chiamate al giorno, 5.000 all’ora e 600 al minuto. Verifica le [condizioni del servizio](https://open-meteo.com/en/terms) prima di distribuire una nuova versione. Ogni punto può richiedere tre chiamate per aggiornamento.

L’[informativa](PRIVACY_POLICY.md) descrive preferiti, ultima posizione salvata e condivisione. I collegamenti ai [bollettini ufficiali](https://www.meteoam.it/it/previsioni-testuali) sono disponibili nella scheda della previsione.

## Installa o aggiorna BentuMetru

**[Scarica BentuMetru per Android](https://github.com/matteogithub/BentuMetru/releases/latest/download/BentuMetru.apk)** · [Novità e versioni precedenti](https://github.com/matteogithub/BentuMetru/releases)

Apri il file `BentuMetru.apk` su Android 8 o successivo e segui le indicazioni del dispositivo. Se hai già installato la versione 1.4.0 da GitHub, scegli **Aggiorna** senza disinstallare l’app, così manterrai i preferiti e il profilo.

## Autore e Sviluppo
Architettura logica, design e formule matematiche ideati da Matteo Fraschini. L'implementazione del codice (Kotlin/Jetpack Compose) è stata realizzata con il supporto di strumenti di Intelligenza Artificiale (Gemini), costantemente revisionati, testati e validati dall'autore.
