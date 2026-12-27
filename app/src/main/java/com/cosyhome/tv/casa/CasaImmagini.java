package com.cosyhome.tv.casa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.io.File;
import java.text.Normalizer;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * La casa 3D per le TV che non reggono quella vera: un'immagine già pronta per ogni stanza, presa dalla casa 3D di
 * Home Assistant a luci spente, dietro la mappa piatta trasparente. Le immagini sono private (mostrano la casa):
 * arrivano con adb come "casa3d_&lt;nome&gt;.webp" e restano nella memoria dell'app, mai nel codice.
 * L'immagine di una stanza si sceglie dal nome: "Camera matrimoniale" trova "matrimoniale"; senza immagine si vede
 * quella del piano ("piano_primo", "piano_terra").
 */
public final class CasaImmagini extends ImageView {
    static final String PREFISSO = "casa3d_";
    static final String CARTELLA = "casa3d";
    private static final String[] PIANI = {"piano_primo", "piano_terra"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService lettore = Executors.newSingleThreadExecutor();
    private String mostrata;
    private int richiesta;

    public CasaImmagini(Context c) {
        super(c);
        setFocusable(false);
        setScaleType(ScaleType.FIT_CENTER);
    }

    /** La cartella delle immagini nella memoria dell'app. */
    static File cartella(Context c) {
        return new File(c.getFilesDir(), CARTELLA);
    }

    /** Ci sono le immagini? Basta quella di un piano. */
    static boolean ci(Context c) {
        File d = cartella(c);
        for (String p : PIANI) if (new File(d, p + ".webp").isFile()) return true;
        return false;
    }

    /** Sposta nella memoria dell'app un'immagine appena arrivata con adb. */
    static synchronized void prendi(Context c, File arrivata, String nome) {
        File d = cartella(c);
        if (d.isDirectory() || d.mkdirs()) {
            File dest = new File(d, nome.substring(PREFISSO.length()));
            if (!arrivata.renameTo(dest)) {
                try {
                    java.nio.file.Files.copy(arrivata.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (java.io.IOException e) {
                    android.util.Log.w("CasaImmagini", "immagine non salvata: " + e);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        arrivata.delete();
    }

    /** Il nome di file valido per un'immagine mandata con adb. */
    static boolean nomeValido(String nome) {
        return nome != null && nome.matches(PREFISSO + "[a-z0-9_]{1,40}\\.webp");
    }

    /** "Camera matrimoniale" → "camera_matrimoniale". */
    static String chiave(String nome) {
        String n = Normalizer.normalize(nome == null ? "" : nome, Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        return n.replaceAll("[^a-z0-9 _]", "").trim().replaceAll("[ _]+", "_");
    }

    /**
     * Il file per la stanza tra quelli che ci sono: lo stesso nome, se no quello più lungo le cui parole stanno tutte
     * nel nome della stanza, se no null.
     */
    static String scegli(String stanza, String[] file) {
        String k = chiave(stanza);
        if (k.isEmpty() || file == null) return null;
        java.util.List<String> parole = java.util.Arrays.asList(k.split("_"));
        String meglio = null;
        for (String f : file) {
            if (!f.endsWith(".webp")) continue;
            String b = f.substring(0, f.length() - 5);
            if (b.startsWith("piano_")) continue;
            if (b.equals(k)) return f;
            java.util.List<String> pf = java.util.Arrays.asList(b.split("_"));
            if (parole.containsAll(pf) && (meglio == null || b.length() > meglio.length() - 5)) {
                meglio = f;
            }
        }
        return meglio;
    }

    /** Mostra l'immagine della stanza (o del piano, se la stanza non ne ha una). */
    void mostra(int piano, String stanza) {
        File d = cartella(getContext());
        String f = scegli(stanza, d.list());
        if (f == null) f = PIANI[Math.max(0, Math.min(piano, 1))] + ".webp";
        if (f.equals(mostrata)) return;
        mostrata = f;
        final int n = ++richiesta;
        final File file = new File(d, f);
        final int larga = Math.max(getWidth(), 640);
        lettore.execute(() -> {
            Bitmap b = leggi(file, larga);
            main.post(() -> {
                if (n != richiesta) return;
                if (b == null) {
                    mostrata = null;
                    return;
                }
                setImageBitmap(b);
                setAlpha(0f);
                animate().alpha(1f).setDuration(220).start();
            });
        });
    }

    /** Legge l'immagine rimpicciolita alla larghezza del riquadro, per non tenere in memoria più del necessario. */
    private static Bitmap leggi(File f, int larga) {
        if (!f.isFile()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1;
        while (o.outWidth / (s * 2) >= larga) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /** Toglie l'immagine dalla memoria (fuori dalla pagina). */
    void libera() {
        richiesta++;
        mostrata = null;
        setImageDrawable(null);
    }

    void chiudi() {
        libera();
        lettore.shutdownNow();
    }
}
