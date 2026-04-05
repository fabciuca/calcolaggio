package it.calcolaggio.pdf;

import org.apache.pdfbox.pdmodel.PDDocument;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Hashtable;
import java.util.List;

/**
 * Legge le tabelle da un PDF passato come InputStream, individua le colonne
 * "Grado", "Oneri di Riscossione" e "Interessi di Mora" e restituisce un
 * RisultatoEstrazione contenente due Hashtable:
 *   - tabellaOneri:     grado -> somma Oneri di Riscossione
 *   - tabellaInteressi: grado -> somma Interessi di Mora
 */
public class PdfGradoExtractor {

    private static final String COLONNA_GRADO      = "GRADO";
    private static final String COLONNA_ONERI      = "ONERI";
    private static final String COLONNA_INTERESSI  = "INTERESSI";
    private static final String CHIAVE_BLANK       = "_";

    private volatile int percentuale = 0;

    /** Restituisce la percentuale di avanzamento (0-100) durante l'elaborazione. */
    public int getPercentuale() {
        return percentuale;
    }

    /**
     * Elabora il PDF e restituisce un RisultatoEstrazione con le due hashtable:
     *   - tabellaOneri:     grado -> somma Oneri di Riscossione
     *   - tabellaInteressi: grado -> somma Interessi di Mora
     *
     * @param inputStream lo stream del file PDF da analizzare
     * @return RisultatoEstrazione con le due mappe
     * @throws IOException in caso di errore nella lettura del PDF
     */
    public RisultatoEstrazione estraiAggiPerGrado(InputStream inputStream) throws IOException {

        Hashtable<String, BigDecimal> tabellaOneri      = new Hashtable<>();
        Hashtable<String, BigDecimal> tabellaInteressi  = new Hashtable<>();

        try (PDDocument document = PDDocument.load(inputStream)) {
        	
            ObjectExtractor extractor = new ObjectExtractor(document);
            SpreadsheetExtractionAlgorithm algoritmo = new SpreadsheetExtractionAlgorithm();

            int numPagine = document.getNumberOfPages();

            for (int pagina = 1; pagina <= numPagine; pagina++) {
            	percentuale = (pagina * 100) / numPagine;
            	
            	System.out.println();
                Page page = extractor.extract(pagina);
                List<Table> tabelleEstrate = algoritmo.extract(page);

                if (tabelleEstrate == null || tabelleEstrate.isEmpty()) {
                    continue;
                }

                for (Table tabellaCorrente : tabelleEstrate) {
                    List<List<RectangularTextContainer>> righe = tabellaCorrente.getRows();

                    if (righe == null || righe.isEmpty()) {
                        continue;
                    }

                    // Trova gli indici delle colonne di interesse nell'intestazione
                    int indiceGrado      = trovaCellaIntestazione(righe.get(0), COLONNA_GRADO);
                    int indiceOneri      = trovaCellaIntestazionePrefisso(righe.get(0), COLONNA_ONERI);
                    int indiceInteressi  = trovaCellaIntestazionePrefisso(righe.get(0), COLONNA_INTERESSI);

                    if (indiceGrado == -1) {
                        System.out.println("[Pagina " + pagina + "] Colonna '" + COLONNA_GRADO + "' non trovata, tabella saltata.");
                        continue;
                    }
                    if (indiceOneri == -1 && indiceInteressi == -1) {
                        System.out.println("[Pagina " + pagina + "] Né '" + COLONNA_ONERI + "' né '" + COLONNA_INTERESSI + "' trovate, tabella saltata.");
                        continue;
                    }

                    System.out.println("[Pagina " + pagina + "] Colonne trovate -> GRADO: " + indiceGrado
                            + ", ONERI: " + indiceOneri + ", INTERESSI: " + indiceInteressi);

                    // Itera le righe dati (salta la riga di intestazione)
                    for (int i = 1; i < righe.size(); i++) {
                        List<RectangularTextContainer> riga = righe.get(i);
                        if (riga == null) continue;

                        // --- Lettura Grado ---
                        String grado = CHIAVE_BLANK;
                        if (indiceGrado < riga.size()) {
                            RectangularTextContainer cellaGrado = riga.get(indiceGrado);
                            String gradoLetto = cellaGrado != null ? cellaGrado.getText().trim() : "";
                            if (!gradoLetto.isEmpty()) {
                                grado = gradoLetto;
                            }
                        }

                        // --- Lettura Oneri di Riscossione ---
                        if (indiceOneri != -1 && indiceOneri < riga.size()) {
                            RectangularTextContainer cellaOneri = riga.get(indiceOneri);
                            String oneriTesto = cellaOneri != null ? cellaOneri.getText().trim() : "";
                            if (!oneriTesto.isEmpty()) {
                                BigDecimal oneriValore = parseBigDecimal(oneriTesto);
                                if (oneriValore != null) {
                                    aggiungiValore(tabellaOneri, grado, oneriValore);
                                    System.out.println("  Riga " + i + " -> Grado: " + grado + ", Oneri: " + oneriValore);
                                } else {
                                    System.out.println("  [Riga " + i + "] Impossibile convertire oneri: '" + oneriTesto + "'");
                                }
                            }
                        }

                        // --- Lettura Interessi di Mora ---
                        if (indiceInteressi != -1 && indiceInteressi < riga.size()) {
                            RectangularTextContainer cellaInteressi = riga.get(indiceInteressi);
                            String interessiTesto = cellaInteressi != null ? cellaInteressi.getText().trim() : "";
                            if (!interessiTesto.isEmpty()) {
                                BigDecimal interessiValore = parseBigDecimal(interessiTesto);
                                if (interessiValore != null) {
                                    aggiungiValore(tabellaInteressi, grado, interessiValore);
                                    System.out.println("  Riga " + i + " -> Grado: " + grado + ", Interessi: " + interessiValore);
                                } else {
                                    System.out.println("  [Riga " + i + "] Impossibile convertire interessi: '" + interessiTesto + "'");
                                }
                            }
                        }
                    }
                }
            }

            extractor.close();
        }

        // Stampa riepilogo console
        stampaRiepilogo("ONERI DI RISCOSSIONE", tabellaOneri);
        stampaRiepilogo("INTERESSI DI MORA", tabellaInteressi);

        return new RisultatoEstrazione(tabellaOneri, tabellaInteressi);
    }

    /** Aggiunge o somma un valore nella hashtable per la chiave data. */
    private void aggiungiValore(Hashtable<String, BigDecimal> tabella, String chiave, BigDecimal valore) {
        if (tabella.containsKey(chiave)) {
            tabella.put(chiave, tabella.get(chiave).add(valore));
        } else {
            tabella.put(chiave, valore);
        }
    }

    /** Stampa sulla console il riepilogo di una hashtable. */
    private void stampaRiepilogo(String titolo, Hashtable<String, BigDecimal> tabella) {
        System.out.println("\n===== RIEPILOGO " + titolo + " PER GRADO =====");
        for (java.util.Map.Entry<String, BigDecimal> entry : tabella.entrySet()) {
            System.out.println("  Grado: " + entry.getKey() + " -> Totale: " + entry.getValue());
        }
        System.out.println("==============================================");
    }

    /**
     * Cerca nell'intestazione la colonna il cui testo corrisponde ESATTAMENTE
     * al nome atteso (case-insensitive). Ritorna -1 se non trovata.
     */
    private int trovaCellaIntestazione(List<RectangularTextContainer> rigaIntestazione, String nomeColonna) {
        if (rigaIntestazione == null) return -1;
        for (int i = 0; i < rigaIntestazione.size(); i++) {
            RectangularTextContainer cella = rigaIntestazione.get(i);
            if (cella != null && cella.getText().trim().toUpperCase().equals(nomeColonna.toUpperCase())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Cerca nell'intestazione la colonna il cui testo INIZIA CON il prefisso atteso
     * (case-insensitive). Utile per colonne che possono avere caratteri aggiuntivi in coda.
     * Ritorna -1 se non trovata.
     */
    private int trovaCellaIntestazionePrefisso(List<RectangularTextContainer> rigaIntestazione, String prefisso) {
        if (rigaIntestazione == null) return -1;
        String prefissoUpper = prefisso.toUpperCase();
        for (int i = 0; i < rigaIntestazione.size(); i++) {
            RectangularTextContainer cella = rigaIntestazione.get(i);
            if (cella != null && cella.getText().trim().toUpperCase().startsWith(prefissoUpper)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Converte una stringa in BigDecimal gestendo separatori italiani (punto migliaia, virgola decimale).
     * Ritorna null se la conversione fallisce.
     */
    private BigDecimal parseBigDecimal(String valore) {
        try {
            String normalizzato = valore.replaceAll("\\s", "");
            if (normalizzato.contains(",")) {
                // Formato italiano: 1.234,56 -> 1234.56
                normalizzato = normalizzato.replaceAll("\\.", "").replace(",", ".");
            }
            return new BigDecimal(normalizzato);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

