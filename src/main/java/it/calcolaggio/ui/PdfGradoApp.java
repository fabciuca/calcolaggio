package it.calcolaggio.ui;

import it.calcolaggio.pdf.PdfGradoExtractor;
import it.calcolaggio.pdf.RisultatoEstrazione;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Hashtable;
import java.util.prefs.Preferences;

/**
 * Finestra Swing per caricare un file PDF e invocare PdfGradoExtractor,
 * visualizzando i valori della colonna "Grado" trovati nelle tabelle.
 */
public class PdfGradoApp implements Runnable {

    @Override
    public void run() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        JFrame frame = new JFrame("Estrai Gradi da PDF");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setSize(700, 600);
        frame.setLocationRelativeTo(null);
        frame.setLayout(new BorderLayout(10, 10));

        // --- Pannello superiore: controlli ---
        JPanel topPanel = new JPanel();
        topPanel.setLayout(new BoxLayout(topPanel, BoxLayout.Y_AXIS));
        topPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 10, 20));

        JLabel label = new JLabel("Seleziona il file PDF da analizzare:");
        label.setAlignmentX(JComponent.CENTER_ALIGNMENT);

        JLabel fileLabel = new JLabel("Nessun file selezionato");
        fileLabel.setAlignmentX(JComponent.CENTER_ALIGNMENT);

        JButton selectButton = new JButton("Sfoglia...");
        selectButton.setAlignmentX(JComponent.CENTER_ALIGNMENT);

        JButton estraiButton = new JButton("Estrai Gradi");
        estraiButton.setAlignmentX(JComponent.CENTER_ALIGNMENT);
        estraiButton.setEnabled(false);

        topPanel.add(label);
        topPanel.add(Box.createVerticalStrut(8));
        topPanel.add(fileLabel);
        topPanel.add(Box.createVerticalStrut(8));
        topPanel.add(selectButton);
        topPanel.add(Box.createVerticalStrut(8));
        topPanel.add(estraiButton);

        // --- Area output ---
        JTextArea outputArea = new JTextArea();
        outputArea.setEditable(false);
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        outputArea.setText("I valori della colonna 'Grado' verranno mostrati qui...");

        JScrollPane scrollPane = new JScrollPane(outputArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder("Risultato estrazione Gradi"));

        frame.add(topPanel, BorderLayout.NORTH);
        frame.add(scrollPane, BorderLayout.CENTER);

        // --- Stato ---
        final File[] selectedFile = {null};

        final Preferences prefs = Preferences.userNodeForPackage(PdfGradoApp.class);
        final String PREF_LAST_DIR = "lastPdfDirectory";

        // --- Selezione file ---
        selectButton.addActionListener(e -> {
            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle("Seleziona file PDF");
            fileChooser.setFileFilter(new FileNameExtensionFilter("File PDF (*.pdf)", "pdf"));
            fileChooser.setAcceptAllFileFilterUsed(false);

            String lastDir = prefs.get(PREF_LAST_DIR, null);
            if (lastDir != null) {
                File dir = new File(lastDir);
                if (dir.exists() && dir.isDirectory()) {
                    fileChooser.setCurrentDirectory(dir);
                }
            }

            int result = fileChooser.showOpenDialog(frame);
            if (result == JFileChooser.APPROVE_OPTION) {
                selectedFile[0] = fileChooser.getSelectedFile();
                prefs.put(PREF_LAST_DIR, selectedFile[0].getParent());
                fileLabel.setText(selectedFile[0].getName());
                estraiButton.setEnabled(true);
                outputArea.setText("File selezionato: " + selectedFile[0].getAbsolutePath());
            }
        });

        // --- Estrazione gradi ---
        estraiButton.addActionListener(e -> {
            if (selectedFile[0] == null) {
                JOptionPane.showMessageDialog(frame, "Nessun file selezionato.", "Errore", JOptionPane.ERROR_MESSAGE);
                return;
            }

            estraiButton.setEnabled(false);
            selectButton.setEnabled(false);
            outputArea.setText("Estrazione in corso... 0%");

            // Timer Swing che aggiorna la label di avanzamento ogni 300ms
            final PdfGradoExtractor[] extractorRef = {null};
            final javax.swing.Timer progressTimer = new javax.swing.Timer(300, null);
            progressTimer.addActionListener(tick ->
                outputArea.setText("Estrazione in corso... " + (extractorRef[0] != null ? extractorRef[0].getPercentuale() : 0) + "%")
            );
            progressTimer.start();

            new Thread(() -> {
                try (FileInputStream fis = new FileInputStream(selectedFile[0])) {
                    PdfGradoExtractor extractor = new PdfGradoExtractor();
                    extractorRef[0] = extractor;
                    RisultatoEstrazione risultato = extractor.estraiAggiPerGrado(fis);

                    SwingUtilities.invokeLater(() -> {
                        progressTimer.stop();
                        StringBuilder sb = new StringBuilder();
                        sb.append(formattaTabella("ONERI DI RISCOSSIONE PER GRADO", risultato.getTabellaOneri()));
                        sb.append("\n");
                        sb.append(formattaTabella("INTERESSI DI MORA PER GRADO", risultato.getTabellaInteressi()));
                        outputArea.setText(sb.toString());
                        outputArea.setCaretPosition(0);
                    });

                } catch (IOException ex) {
                    final String msg = "Errore nella lettura del file:\n" + ex.getMessage();
                    SwingUtilities.invokeLater(() -> { progressTimer.stop(); outputArea.setText(msg); });
                    JOptionPane.showMessageDialog(frame, msg, "Errore", JOptionPane.ERROR_MESSAGE);
                } catch (Exception ex) {
                    final String msg = "Errore durante l'estrazione:\n" + ex.getMessage();
                    SwingUtilities.invokeLater(() -> { progressTimer.stop(); outputArea.setText(msg); });
                    JOptionPane.showMessageDialog(frame, msg, "Errore", JOptionPane.ERROR_MESSAGE);
                } finally {
                    SwingUtilities.invokeLater(() -> {
                        progressTimer.stop();
                        selectButton.setEnabled(true);
                        estraiButton.setEnabled(selectedFile[0] != null);
                    });
                }
            }).start();
        });

        frame.setVisible(true);
    }

    private String formattaTabella(String titolo, Hashtable<String, BigDecimal> tabella) {
        StringBuilder sb = new StringBuilder();
        sb.append(titolo).append("\n");
        for (int k = 0; k < 50; k++) sb.append("─");
        sb.append("\n");

        if (tabella.isEmpty()) {
            sb.append("  Nessun dato trovato.\n");
        } else {
            sb.append(String.format("  %-20s  %s%n", "Grado", "Totale"));
            for (int k = 0; k < 50; k++) sb.append("─");
            sb.append("\n");

            ArrayList<String> chiavi = new ArrayList<>(tabella.keySet());
            Collections.sort(chiavi);

            BigDecimal totale = BigDecimal.ZERO;
            for (String grado : chiavi) {
                BigDecimal somma = tabella.get(grado);
                totale = totale.add(somma);
                sb.append(String.format("  %-20s  %,.2f%n", grado, somma));
            }

            for (int k = 0; k < 50; k++) sb.append("─");
            sb.append("\n");
            sb.append(String.format("  %-20s  %,.2f%n", "TOTALE", totale));
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new PdfGradoApp());
    }
}
