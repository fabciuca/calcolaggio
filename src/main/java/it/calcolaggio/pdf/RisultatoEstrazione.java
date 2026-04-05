package it.calcolaggio.pdf;

import java.math.BigDecimal;
import java.util.Hashtable;

/**
 * Contenitore del risultato dell'estrazione da PDF:
 * - tabellaOneri:    grado -> somma Oneri di Riscossione
 * - tabellaInteressi: grado -> somma Interessi di Mora
 */
public class RisultatoEstrazione {

    private final Hashtable<String, BigDecimal> tabellaOneri;
    private final Hashtable<String, BigDecimal> tabellaInteressi;

    public RisultatoEstrazione(Hashtable<String, BigDecimal> tabellaOneri,
                               Hashtable<String, BigDecimal> tabellaInteressi) {
        this.tabellaOneri = tabellaOneri;
        this.tabellaInteressi = tabellaInteressi;
    }

    public Hashtable<String, BigDecimal> getTabellaOneri() {
        return tabellaOneri;
    }

    public Hashtable<String, BigDecimal> getTabellaInteressi() {
        return tabellaInteressi;
    }
}
