# Home Famiglia

Una Home per Android TV, pensata per le Philips su piattaforma `org.droidtv`: uno sfondo sobrio a tema
con il periodo dell'anno, che cambia con l'ora e il meteo, l'orologio, e sotto le righe che servono davvero.

- **Stagioni in automatico:** Natale dal 1° dicembre al 6 gennaio, Pasqua dal lunedì santo a Pasquetta, Halloween dal 15 al 31 ottobre, e nel
  resto dell'anno i colori della stagione. Ogni periodo ha i suoi motivi leggeri e il suo effetto: luci e
  qualche fiocco a Natale, neve d'inverno, petali in primavera e a Pasqua, lucciole d'estate, foglie
  d'autunno, pipistrelli ad Halloween. Giorno e notte seguono il sole; le cornici delle feste restano.
  Lo stesso sfondo c'è nel salvaschermo, con l'orologio.
- **Meteo:** pioggia animata se piove, nebbia se c'è nebbia (e d'inverno in pianura). Neve solo a 0 °C o meno. Dati da Open-Meteo, ogni 30 minuti.
  In **Personalizza → Meteo** si scelgono °C o °F e la soglia della neve (da +3 a −3 °C); valgono per tutte le TV.
- **Ultimi contenuti:** quello che stavi guardando, con locandina e avanzamento; OK riapre il titolo.
  Per le app che non pubblicano i titoli (molte italiane) compare almeno l'app usata di recente.
  Con il NAS del FRITZ!Box la riga è **condivisa tra tutte le TV di casa**.
- **Jarvis Casa:** se sulla TV c'è anche Jarvis, la riga Casa ha un quarto riquadro con la casa adesso
  (temperatura media, luci accese, finestre aperte, solare e batteria); OK apre Jarvis e Indietro torna qui.
  I numeri li dà Jarvis, solo alle app firmate con la stessa chiave: il token di Home Assistant resta in Jarvis.
- **App preferite**, fino a 6.
- **Canali live**, con anteprima del canale selezionato.
- **Ingressi HDMI** con nome e icona a scelta.
- **Personalizza**, direttamente dalla TV: preferite e loro ordine, righe e loro ordine, nomi HDMI, e la
  condivisione tra le TV tramite il NAS.

## Provato su

Philips TPM191E (`PH9M_EA_5599`, Android TV 12) e 65PUS8506/12 (`PH1M_EA_9970A`, Android TV 11). Lista dei
canali e anteprima usano componenti Philips: su altre TV quella riga semplicemente non compare.

## Installazione

Serve un computer sulla stessa rete con `adb`, JDK 17 e Android SDK 34 (`ANDROID_HOME`), e sulla TV il
debug USB attivo.

```sh
cp cosy.defaults.properties cosy.properties   # città, preferite, soglia della neve
TV_HOST=192.168.1.50 ./install.sh
```

Lo script compila, installa, concede il permesso per gli ultimi contenuti e imposta la Home. Il launcher
di serie ha la precedenza finché è attivo: va disattivato a parte (`pm disable-user --user 0
com.google.android.tvlauncher`), dopo aver controllato che la nuova Home parta. Per alleggerire la TV in
sicurezza e con un ripristino, vedi [cleanyourtv](https://github.com/Gathin23/cleanyourtv). Dopo il cambio
di Home può servire un riavvio perché il tasto Home la apra.

Al termine spegni il debug sulla TV: la porta 5555 non è cifrata.

## Aggiornamenti dalla TV

Dopo la prima installazione non serve più il Mac. A ogni modifica GitHub compila Home Famiglia (vedi
`.github/workflows/build.yml`); ogni versione che arriva su `main` diventa una *release* con l'APK. Le TV
controllano due volte al giorno e propongono «Aggiornamento disponibile»: **Aggiorna**, conferma
sull'installatore di Android, e la Home si riapre nuova. Si può anche controllare subito da
**Personalizza → Aggiornamenti**.

Una TV accetta solo un aggiornamento firmato con la stessa chiave con cui è stata installata. Le TV installate
da un Mac con `install.sh` usano la chiave di debug di quel Mac: va data una volta a GitHub, come segreto.

1. Sul Mac:

```sh
base64 -i ~/.android/debug.keystore | pbcopy
```

2. Su GitHub: il repository → **Settings → Secrets and variables → Actions → New repository secret**, nome
   `SIGNING_KEYSTORE_B64`, valore: incolla (Cmd+V). Le password della chiave di debug sono quelle standard e
   non servono altri segreti.

Da quel momento le build di GitHub sono firmate come le TV. Senza il segreto la build funziona lo stesso ma
non pubblica release, e le TV non vedono aggiornamenti. `install.sh` concede a Home Famiglia il permesso di
installare i propri aggiornamenti; Android chiede comunque conferma sullo schermo.

## Impostazioni

`cosy.defaults.properties` contiene tutte le chiavi; le tue vanno in `cosy.properties`, che git ignora.
La tua città resta quindi fuori dal repository.

| Chiave | Cosa fa |
|---|---|
| `location.name`, `location.latitude`, `location.longitude` | Città per meteo, alba, tramonto e paesaggio. Si può anche impostare sulla TV, in Personalizza → Posizione, cercando il comune: vale più di questo file |
| `snow_at_or_below` | Temperatura (°C) a cui o sotto cui nevica, predefinita 0. Personalizza → Meteo vale più di questo file |
| `channels_count` | Quanti canali mostrare, predefinito 6 |
| `dock` | Preferite iniziali, poi modificabili dalla TV |
| `hidden` | App mai mostrate |
| `sync.ftp_host`, `sync.ftp_user`, `sync.ftp_password`, `sync.ftp_dir` | NAS per condividere gli ultimi contenuti, vedi sotto. Vuoto: ogni TV tiene i suoi |
| `sync.tv_name` | Come le altre TV chiamano questa. Vuoto: il nome della TV nelle sue impostazioni |
| `update_repo` | Il repository GitHub da cui le TV prendono gli aggiornamenti. Vuoto: nessun controllo |

Per vedere una scena senza aspettare la data giusta:

```sh
adb shell am start -n com.famiglia.home/com.cosyhome.tv.HomeActivity --es season christmas --es fx snow --es phase night
```

Valori: `season` christmas, easter, halloween, spring, summer, autumn, winter; `fx` clear, rain, snow, fog; `land`
hills, mountains, sea, plains, lake; `phase` dawn,
day, dusk, night. `auto` torna al comportamento normale.

## Salvaschermo

Quando la TV resta ferma parte il salvaschermo di Home Famiglia (lo imposta `install.sh`; si può cambiare in
Impostazioni → Preferenze dispositivo → Salvaschermo). In **Personalizza → Salvaschermo** si sceglie:

- **le foto 4K di paesaggi** da Wikimedia Commons (scelta di partenza): foto in evidenza, libere, prese dalla
  categoria "Featured pictures of landscapes". Ogni giorno la TV ne sceglie una trentina nuove, ne mostra una ogni
  20 secondi con dissolvenza, e in basso a destra scrive titolo, autore e licenza. Le ultime 40 restano salvate
  sulla TV, così senza internet il salvaschermo va avanti con quelle;
- **lo sfondo della stagione**, con meteo e ora vere, e un piccolo orologio;
- **le foto di famiglia** dalla cartella `Foto` dentro la cartella condivisa del NAS (per esempio
  `HomeFamiglia/Foto`): una ogni 20 secondi, in ordine casuale, con dissolvenza e un lento movimento.
  A Natale, Halloween e Pasqua la Home, il salvaschermo e le foto hanno una cornice a tema: ghirlanda di abete con palline e lucine
  che brillano; ragnatele, pipistrelli in volo e zucche accese; fiori di primavera, uova dipinte e una farfalla.
  JPG, PNG o WebP; quelle scattate in verticale col telefono vengono raddrizzate. Basta copiarle nella
  cartella dal Mac (Finder → Vai → Connessione al server → `smb://fritz.box`) o dall'app del FRITZ!Box.

L'orologio si sposta di poco ogni minuto, per non segnare gli schermi OLED.

## Foto al posto del disegno

Per il mare il paesaggio è una **fotografia**, una per momento del giorno (alba, giorno, tramonto, notte, e la
notte di Natale), sempre con la stessa inquadratura; sopra, l'app anima il mare che luccica sotto il sole o la
luna, le finestre e le luci di Natale che tremolano con i loro riflessi, le stelle, pioggia, neve e nebbia. Le luci
e le stelle le trova da sola nella foto. Gli altri paesaggi restano disegnati finché non hanno le loro foto: come
farle è spiegato in `art/README.md`.

## Paesaggio

Al primo avvio, se è impostata una posizione, la TV chiede a Open-Meteo (lo stesso servizio del meteo) l'altitudine
del punto e di 24 punti intorno, a 2,5, 6 e 12 km. Basta per capire il territorio:

- **mare** se alcuni punti sono a quota 0;
- **lago** se più punti hanno esattamente la stessa quota, la superficie piatta dell'acqua, in mezzo a terreno
  mosso;
- **montagna** se il punto è alto o il dislivello intorno è forte;
- **pianura** se il terreno quasi non cambia;
- **colline** in tutti gli altri casi.

Provato sui dati veri: Genova e Rimini mare, Bellagio e Salò lago, Cortina, Bolzano e Lecco montagna, Milano
pianura, Siena, Firenze e Roma colline (vedi `TerrainTest`). Il risultato resta salvato finché non cambia la
posizione; se Open-Meteo non risponde la TV riprova più tardi e intanto mostra le colline. In
**Personalizza → Paesaggio** si vede cosa ha scelto e si può fissarne uno a mano.

## Ultimi contenuti

La riga mette insieme, dal più recente:

1. i titoli che le app pubblicano nella tabella «Watch Next» di Android (Netflix, Prime Video, YouTube,
   Disney+ e altre), con locandina e punto a cui eri arrivato;
2. i titoli già iniziati nelle righe che le app pubblicano per la Home, per chi aggiorna quelle e non
   Watch Next;
3. se resta posto, le app di streaming usate di recente (almeno 10 minuti nelle ultime due settimane),
   per le app che non pubblicano nulla: si riaprono, ma senza il titolo.

Android non permette di sapere altro: la cronologia interna di ogni app resta sua. I permessi per 1–2
(`READ_TV_LISTINGS`) e per 3 (accesso ai dati di utilizzo) li concede `install.sh`.

## Ultimi contenuti su tutte le TV (NAS del FRITZ!Box)

Ogni TV scrive in una cartella del NAS **solo il proprio file**, `recent-<id>.json`, e legge quelli delle
altre. Due TV non scrivono mai lo stesso file, quindi niente conflitti. Ogni file è un piccolo JSON:

```json
{"version": 1, "tv": "Camera", "updated": 1794221726742,
 "items": [{"pkg": "com.netflix.ninja", "title": "La casa sul lago", "detail": "S2 E4",
            "poster": "https://…", "intent": "intent:…", "engaged": 1794221726242, "progress": 0.42}]}
```

Ogni TV unisce i propri titoli a quelli delle altre; se due TV hanno lo stesso titolo vince la visione
più recente. I titoli arrivati da un'altra TV portano la scritta «su Camera». Compaiono solo i titoli di
app installate anche su questa TV, e OK li apre nella stessa app. Da dove riprendere lo decide l'app con
il tuo account, come sempre. Il file si aggiorna quando la lista cambia; la TV passa dal NAS al massimo
ogni 2 minuti, mentre la Home è aperta. Se il NAS non risponde, la TV mostra i suoi titoli e l'ultima
lista ricevuta.

Sul FRITZ!Box (i nomi dei menu possono cambiare un po' tra le versioni di FRITZ!OS):

1. collega una chiavetta o un disco USB, oppure usa la memoria interna;
2. in **Rete domestica → Memoria (NAS)** attiva l'accesso alla memoria e l'**accesso via FTP**;
3. in **Sistema → Utenti FRITZ!Box** crea un utente, per esempio `famiglia`, con **accesso ai contenuti
   NAS** in lettura e scrittura;
4. sulla TV, **Personalizza → Condivisione tra le TV (NAS)**: server (`fritz.box`), utente, password,
   cartella e, se vuoi, il nome della TV. **Prova connessione** controlla tutto e dice quali altre TV
   ha trovato; **Salva** la attiva. La pagina mostra anche com'è andato l'ultimo scambio. In alternativa,
   per non doverlo scrivere su ogni TV, gli stessi valori in `cosy.properties` diventano i predefiniti:

```properties
sync.ftp_host=fritz.box
sync.ftp_user=famiglia
sync.ftp_password=…
# La cartella parte dal nome del disco come lo mostra la radice FTP (apri ftp://fritz.box dal computer)
sync.ftp_dir=NomeDelDisco/HomeFamiglia
```

5. `./install.sh` su ogni TV. Quello che scrivi nella pagina sulla TV vale più di `cosy.properties`.

Lo stesso APK va su tutte le TV: ognuna si riconosce dal suo identificativo Android e si presenta con il
nome che ha nelle sue impostazioni (Impostazioni → Info → Nome dispositivo), o con quello scritto nella
pagina. L'FTP non è cifrato, e la password resta nella memoria privata dell'app (e nell'APK, se la metti
in `cosy.properties`): va bene dentro casa, non esporre l'FTP del FRITZ!Box su Internet.

## La riga «Casa»

Sotto gli ultimi contenuti, tre riquadri affiancati:

- **un messaggio per tutta la famiglia**: il testo di `messaggio.txt` nella cartella condivisa del NAS. Compare
  su tutte le TV entro un paio di minuti; per toglierlo, svuota o cancella il file. Se l'ultima riga comincia
  con un trattino (`— Mamma`), compare sotto il messaggio come firma;
- **i prossimi impegni e compleanni** dei prossimi 14 giorni (i primi due nel riquadro), dal calendario il cui indirizzo iCal è scritto in
  `calendario.txt` (uno o più indirizzi, uno per riga). Con Google Calendar: Impostazioni del calendario →
  «Indirizzo segreto in formato iCal». Si aggiornano ogni ora;
- **le previsioni** di oggi e dei due giorni dopo, con la massima.

Accanto alla data, in alto, ci sono l'ora dell'alba e del tramonto nel posto impostato.

OK su un riquadro mostra il testo per intero, con le minime e tutti gli impegni. La riga si sposta o si nasconde come le altre, da Personalizza.
I file sul NAS si scrivono dal Mac (Finder → Vai → Connessione al server → `smb://fritz.box`) o con l'app del
FRITZ!Box sul telefono.

## Profilo bambini

Su una TV, **Personalizza → Profilo bambini**: si sceglie un PIN di 4 cifre, poi le app permesse e se mostrare
canali TV e ingressi HDMI/USB. Con il profilo attivo:

- la Home mostra solo le app permesse, anche negli ultimi contenuti e nel pannello di tutte le app;
- Personalizza e le Impostazioni della TV chiedono il PIN; la pressione lunga su un'app non apre più la sua
  scheda;
- con un'**ora di dormire** impostata, da quell'ora fino alle 7 la Home mostra solo l'orologio sul paesaggio e
  «È ora di dormire», senza app.

Il profilo cambia la Home, non blocca la TV: le app si possono ancora aprire con la voce o con i tasti delle
app sul telecomando. Vale per una sola TV e non passa alle altre.

## Impostazioni uguali su tutte le TV

Con la condivisione attiva, le TV si passano attraverso il NAS (file `impostazioni.json` nella stessa cartella)
le preferite e il loro ordine, le righe, la posizione, il paesaggio e il salvaschermo: cambi su una TV, le altre
si adeguano al loro prossimo scambio. Se due TV cambiano qualcosa, vince la modifica più recente. Ogni TV tiene i
propri nomi HDMI, i dati del NAS e il profilo bambini.

Per partire, sulla TV già sistemata: **Personalizza → Condivisione tra le TV → Usa questa TV come modello**.
Una TV che non vuole seguire le altre: **Impostazioni solo di questa TV** nella stessa pagina.

## Cosa esce dalla TV

Ogni 30 minuti una richiesta a `api.open-meteo.com` con la posizione arrotondata a circa un chilometro, una
volta sola la richiesta delle quote intorno alla posizione per il paesaggio, e le
locandine degli ultimi contenuti scaricate dai server delle rispettive app. Con la condivisione attiva, i
titoli degli ultimi contenuti vanno al NAS di casa, e solo lì. Nessun account e nessuna analisi.

Permessi: internet, `READ_TV_LISTINGS` per leggere gli ultimi contenuti, e l'accesso ai dati di utilizzo
per sapere quali app di streaming hai usato; questi due si concedono via ADB.

## Anteprime sul computer

```sh
./gradlew :app:testDebugUnitTest
```

disegna la Home come su una TV 1080p, con app, titoli e canali di esempio, in `app/build/previews`: tutte le
stagioni, il giorno e la notte, il pannello delle app. Serve per vedere una modifica grafica senza
installarla.

## Tornare indietro

```sh
adb shell am broadcast -f 32 -n com.famiglia.home/com.cosyhome.tv.HomeSwitch -a com.famiglia.home.HOME --ez on false
adb shell pm enable com.google.android.tvlauncher
```

## Crediti

- Basata su [Cosy Home](https://github.com/oliverjwroberts/cosy-home-tv) di Oliver Roberts, a sua volta nata
  da [cleanyourtv](https://github.com/Gathin23/cleanyourtv) di Gathin (MIT, vedi `LICENSE`).
- La lettura degli ultimi contenuti segue il metodo di [SferaDev/android-tv](https://github.com/SferaDev/android-tv) (MIT).
- Carattere [Outfit](https://github.com/Outfitio/Outfit-Fonts), SIL Open Font License (`FONT-LICENSE-OFL.txt`).
- Dati meteo di [Open-Meteo.com](https://open-meteo.com), CC BY 4.0.
