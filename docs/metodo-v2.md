# BentuMetru · Semaforo V2

**29 dicembre 2026 · Versione 1.4.0**

Il semaforo stima la propulsione a vela. Non valuta la sicurezza. Tutte le funzioni usano lo stesso modello, anche quando si ricalcolano i dati conservati sul dispositivo.

## Dati e orari

Una riga delle 15 copre l’intervallo dalle 15 incluse alle 16 escluse, nel fuso della località. L’app usa le chiavi temporali UTC, anche quando si ripete un’ora locale. Vento, direzione, aria e onde si riferiscono all’inizio. Raffica massima, probabilità di precipitazione e codice dei fenomeni si riferiscono all’ora appena trascorsa al termine dell’intervallo. Il [codice WMO di Open-Meteo](https://open-meteo.com/en/docs) è misto. Nubi e nebbia sono istantanee, mentre qui si usa il codice di fine ora per rilevare temporali (95, 96, 99). Se manca l’istante finale, la riga conserva le misure disponibili e resta senza valutazione.

L’app chiede di preferire una cella marina e calcola con la formula di Haversine la distanza dalla posizione scelta alle coordinate restituite da ciascun servizio. Il punto restituito può differire dalla posizione e non garantisce che ogni modello risolva la costa. Un golfo o una brezza locale possono restare invisibili. Un confronto di prova a Cagliari ha restituito celle diverse per terra e mare. Una singola richiesta non dimostra un miglioramento statistico.

Le fasce richiedono ore verdi consecutive dello stesso giorno. Per impostazione iniziale contano intervalli interamente tra alba e tramonto. In assenza di questi estremi, si richiede luce a entrambe le estremità. Se manca la conferma, serve il filtro che include la notte. A parità prevale il primo intervallo. La prima ora può essere già iniziata.

L’accordo confronta la previsione automatica e [ItaliaMeteo–ARPAE ICON-2I](https://open-meteo.com/en/docs/italia-meteo-arpae-api) sullo stesso mare, con lo stesso profilo e la stessa lunghezza. La seconda richiesta è limitata al riquadro 34–49° N e 4–21° E. Copertura, intervalli mancanti o guasti del servizio possono impedire il confronto. Le fonti possono condividere modelli e l’accordo non è una probabilità calibrata. Per la direzione dell’onda si usa la provenienza da [Open-Meteo Marine](https://open-meteo.com/en/docs/marine-weather-api). L’app segnala opposizione da 135° di differenza. Per classificare la provenienza del vento rispetto alla costa, l’utente indica il settore verso il largo. Uno scarto fino a 67° indica mare, da 113° terra, altrimenti direzione parallela. Sono convenzioni geometriche.

## Soglie per profilo

Il vento minimo indica l’inizio della fascia arancione per la spinta. Il massimo di vento sostenuto, il massimo di raffica e il massimo di altezza d’onda impongono il rosso se superati. Il parametro s regola la sensibilità del punteggio di moto.

| Profilo | Vento min / max (kn) | Ideale (kn) | Raffica max (kn) | H max (m) | s (m/s²) |
|---|---:|---:|---:|---:|---:|
| Prudente | 4 / 14 | 6–12 | 16 | 0,8 | 0,06 |
| Crociera | 3,5 / 18 | 6–16 | 20 | 1,5 | 0,08 |
| Sportivo | 3 / 22 | 5–20 | 28 | 2 | 0,12 |

## Calcolo

Le curve sono ipotesi da verificare sul campo. U è il vento a 10 metri in nodi, G è la raffica, H l’altezza significativa in metri, T il periodo medio in secondi, L la lunghezza al galleggiamento in metri. Il tipo suggerisce un valore modificabile di L (deriva 4 m, cabinato 9 m, multiscafo 11 m). Nessun moltiplicatore per tipo ha ancora una giustificazione empirica.

Sia c(x) il valore limitato tra 0 e 1. Le lettere m, b, a, g, h e s rappresentano minimo del vento, estremi dell’intervallo ideale, limite di raffica, altezza massima e parametro di moto del profilo.

- **Spinta** = 40 × U/m sotto il minimo m. Da m in poi vale min(100, 40 + 40 × (U − m)/(b − m)). La spinta raggiunge 40 al minimo, 60 a metà tra minimo e ideale, 80 all’inizio della fascia ideale. Con Crociera i passaggi avvengono a 3,5, 4,75 e 6 kn.
- **Controllo** = minimo tra 100 − 70 × c((G − a)/(g − a)) e max(0, 100 − 30 × max(0, G/max(U, 0,1) − 1,5)). Diventa 0 oltre il limite di vento sostenuto o raffica.
- **Mare** usa A = min(π² H/T², 9,81 H/(2L)). L’indice è il minimo tra max(0, 100 − 100 × max(0, A − 0,315)/(π²s)) e 100 − 50 × (H/h)². Diventa 0 oltre h. Il filtro non ricostruisce rollio, rotta o risposta reale dello scafo.
- **Colore** determinato dal minimo dei tre indici, con precedenza al temporale. Verde da 80, giallo da 60, arancione da 40, rosso sotto 40. Si usano valori non arrotondati. La causa mostrata dà precedenza al temporale e ai superamenti delle soglie massime, anche in caso di vento debole.

## Esempi

Profilo Crociera, lunghezza 9 m, nessun temporale. Verifica automatica in `ModelV2Test.fiveDemonstrationCases`.

| Vento / raffica (kn) | Altezza / periodo | Colore | Motivo |
|---|---|---|---|
| 4 / 7 | Calmo | Arancione | Vento debole |
| 5 / 15 | Calmo | Arancione | Raffiche |
| 14 / 18,2 | Calmo | Giallo | Raffiche |
| 10 / 12 | 0,2 m / 1,8 s | Verde | — |
| 12 / 14 | 1,5 m / 9 s | Arancione | Mare formato |

## Simulazione annuale a Cagliari

Punto predefinito 39,21° N, 9,11° E, lunghezza 9 m. Dal 29 dicembre 2025 al 28 dicembre 2026 inclusi, fuso Europe/Rome. Sono state ricalcolate le stesse 8.760 ore con la curva di sviluppo e quella pubblicata. La spinta di sviluppo era 100 × c((U − m)/(b − m))^1,3. La colonna dei salti conta i passaggi diretti fra rosso e verde in entrambe le direzioni fra ore consecutive.

| Profilo e curva | Rosso | Arancione | Giallo | Verde | Intermedi | Salti |
|---|---:|---:|---:|---:|---:|---:|
| Prudente, sviluppo | 5.551 | 753 | 785 | 1.671 | 17,6% | 412 |
| Prudente, 1.4.0 | 4.746 | 1.261 | 1.254 | 1.499 | 28,7% | 174 |
| Crociera, sviluppo | 4.394 | 571 | 608 | 3.187 | 13,5% | 467 |
| Crociera, 1.4.0 | 3.215 | 1.464 | 1.087 | 2.994 | 29,1% | 196 |
| Sportivo, sviluppo | 2.919 | 546 | 662 | 4.633 | 13,8% | 481 |
| Sportivo, 1.4.0 | 2.000 | 1.123 | 1.184 | 4.453 | 26,3% | 219 |

Dati elaborati da [Open-Meteo Historical Forecast](https://open-meteo.com/en/docs/historical-forecast-api) e [Marine](https://open-meteo.com/en/docs/marine-weather-api), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), scaricati il 29 dicembre 2026 con selezione della cella marina. La richiesta include anche il 29 per completare l’ultimo intervallo. Le serie modellistiche possono cambiare. Questa simulazione misura la frequenza dei colori. Per valutare l’accuratezza servono giudizi indipendenti e misure sul campo.

## Protocollo di validazione

1. Eseguire i test di soglia, monotonia, orari, persistenza e dati mancanti. Il riferimento `wind_only` applica le stesse curve al solo vento medio, con raffica uguale al vento, mare calmo e nessun temporale. Il CSV riporta anche il colore `v2`, i tre indici, la causa e la versione.
2. Prima dell’uscita scegliere **Esporta dati per validazione** nel menu. Conservare il CSV come archivio immutato. Associare a ogni uscita una posizione di misura e una stagione. Raccogliere su un foglio separato il giudizio al rientro, senza consultare il pronostico. Usare un solo intervallo di riferimento prestabilito per uscita. Riportare i dati in una copia di [osservazioni.csv](osservazioni.csv) con un codice per sito, stagione, gruppo train o test, giudizio RED, ORANGE, YELLOW o GREEN ed eventuali misure indipendenti di vento, raffica e onda nelle unità indicate. Il campo file contiene il nome del CSV esportato. Le ore sono UTC.
3. Controllare le previsioni con boe e stazioni costiere, per ora di anticipo e settore. L’anticipo qui è misurato dal download. Confrontare la spinta con le polari della barca per andatura e vento reale a 6, 8, 10, 12, 14, 16 e 20 kn. Confrontare A con l’accelerazione verticale efficace rilevata da uno strumento fissato allo scafo, annotando velocità e direzione relativa. Ricalcolare separatamente i due modelli sugli ingressi osservati per distinguere gli errori degli ingressi da quelli delle formule.
4. Separare località e stagioni prima della taratura. Eseguire `python3 tools/validate.py percorso/osservazioni.csv`. Il programma riporta conteggi, kappa di Cohen con pesi lineari, verdi giudicati rossi sul totale dei verdi e scarti medi assoluti per settore e anticipo. Un kappa indefinito o l’assenza di verdi non equivalgono a un successo.

Per valutare le revisioni confrontare versioni distinte sullo stesso campione indipendente. Verificare anche la frequenza dei verdi giudicati rossi e gli intervalli di confidenza per uscita. Evitare di scegliere una taratura in base alla sola distribuzione dei colori.
