# Zeus — assistente locale per elettricisti

Zeus è un'app Android nativa, pensata prima di tutto per smartphone, che unisce un tutor tecnico offline e un editor visuale di schemi elettrici.

## Funzioni
- **Zeus Tutor**: chat con un modello linguistico eseguito localmente tramite Google LiteRT-LM. Le conversazioni non vengono inviate a un server AI.
- **Scelta intelligente del modello**: rileva modello del telefono, RAM, spazio libero, ABI e versione Android. Suggerisce un modello compatibile.
- **Catalogo scaricabile**: Qwen2 0.5B (circa 647 MB) e Qwen2.5 1.5B quantizzato (circa 1.6 GB), entrambi in formato LiteRT-LM e con licenza Apache 2.0.
- **Zeus Schemi**: crea e modifica schemi, aggiunge simboli elettrici, trascina i componenti, li rinomina, li collega e salva i progetti sul telefono.
- **Comandi vocali**: aggiunge, elimina, rinomina e collega componenti con frasi in italiano.
- **Esportazione PDF**: genera un PDF dello schema e permette di salvarlo o condividerlo.

## Tecnologia
- Kotlin + Jetpack Compose / Material 3
- LiteRT-LM Android (Google AI Edge)
- Android SpeechRecognizer per dettatura e comandi vocali
- Android PdfDocument per l'esportazione
- File JSON locali per i progetti e Download Manager per i modelli

## Requisiti
- Android 8.0 (API 26) o superiore
- 4 GB RAM consigliati per il modello compatto; almeno 6–8 GB consigliati per quello più grande
- Spazio libero per il file del modello e per la memoria temporanea dell'inferenza
- Connessione internet per scaricare i modelli e, se necessario, per il riconoscimento vocale. Chat AI e progetti funzionano localmente dopo la preparazione.

## Build
Aprire il progetto con Android Studio (JDK 17) oppure eseguire gradle assembleDebug. L'APK debug è prodotto in app/build/outputs/apk/debug/app-debug.apk.

## Note importanti
- La raccomandazione del modello è una stima basata sulle risorse rilevate; carico, temperatura e firmware possono cambiare le prestazioni.
- Il modello compatto è il punto di partenza. Qwen2.5 1.5B necessita di più RAM e spazio; non viene consigliato sui telefoni con risorse insufficienti.
- La generazione AI è offline. Il riconoscimento vocale usa prima il recognizer on-device quando Android lo espone; altrimenti può dipendere dal provider vocale installato.
- Gli schemi prodotti sono documenti tecnici di supporto, non una certificazione di conformità. Prima di realizzare o modificare un impianto, un professionista deve verificare dimensionamenti, protezioni, sezioni, selettività, messa a terra e norme CEI applicabili.