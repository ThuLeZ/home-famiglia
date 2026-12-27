package com.cosyhome.tv.casa;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * La casa 3D (la scheda casa3d-card installata su Home Assistant in /local/casa3d/) dietro la mappa piatta, solo da
 * guardare: le frecce e OK restano sulla mappa piatta, che diventa trasparente, e la vista 3D segue la stanza scelta.
 * I comandi restano nel pannello a destra. Se la scheda manca, il disegno si perde o la TV non ce la fa, la vista 3D
 * si toglie e torna la mappa piatta; dopo un rifiuto per lentezza si riprova solo il giorno dopo.
 */
public final class Casa3D extends FrameLayout {
    /** Sotto questi fotogrammi al secondo la TV torna alla mappa piatta. */
    static final int FPS_MINIMI = 12;
    private static final long RIPROVA_MS = 24 * 60 * 60_000L;
    private static final long PRONTA_ENTRO_MS = 75_000;
    private static final String TAG = "Casa3D";
    /** Larghezza della pagina 3D in punti CSS, qualunque sia il riquadro. */
    private static final int LARGHEZZA = 1000;
    /** Pixel per punto CSS del disegno 3D (sotto 1: meno lavoro per il processore grafico della TV). */
    static final double DENSITA = 0.5;

    public interface Esito {
        /** La vista 3D si vede: la mappa piatta diventa trasparente. */
        void pronta();

        /** La vista 3D è stata tolta: torna la mappa piatta. */
        void tolta(String perche);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private WebView web;
    private Esito esito;
    private boolean pronta;
    private int piano = -1;
    private String nome;
    private final Runnable troppoTardi = () -> togli("la casa 3D non si è caricata in tempo", false);

    public Casa3D(Context c) {
        super(c);
        prefs = c.getSharedPreferences("casa3d", Context.MODE_PRIVATE);
        setFocusable(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    /** False se l'ultima prova di questa TV era troppo lenta e non è passato un giorno. */
    public boolean daProvare() {
        return memoriaBasta(getContext()) && System.currentTimeMillis() - prefs.getLong("lenta", 0) > RIPROVA_MS;
    }

    /** Sotto questa memoria la casa 3D rallenta tutta la TV, non solo la pagina Casa (provato su una TV da 2 GB). */
    static final long MEMORIA_MINIMA = 3L * 1024 * 1024 * 1024;

    static boolean memoriaBasta(Context c) {
        android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null || am.isLowRamDevice()) return false;
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem >= MEMORIA_MINIMA;
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    public void avvia(String url, String token, Esito e) {
        if (web != null) return;
        esito = e;
        String html;
        try (InputStream in = getContext().getAssets().open("casa3d.html")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            html = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            togli("pagina 3D mancante", false);
            return;
        }
        try {
            web = new WebView(getContext());
        } catch (Throwable t) { // WebView assente o in aggiornamento: resta la mappa piatta
            togli("WebView non disponibile", false);
            return;
        }
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setFocusable(false);
        web.setFocusableInTouchMode(false);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Ponte(token), "Ponte");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) {
                return true; // niente navigazione fuori dalla pagina
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                main.post(() -> togli("il disegno 3D si è chiuso", false));
                return true;
            }
        });
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setAlpha(0f); // si vede solo quando è pronta: mai una schermata di caricamento o d'errore dietro la mappa
        String base = url.endsWith("/") ? url : url + "/";
        String pagina = html;
        // La pagina è larga LARGHEZZA punti e si rimpicciolisce nel riquadro: nomi delle stanze in proporzione.
        post(() -> {
            if (web == null) return;
            if (getWidth() > 0) web.setInitialScale(Math.max(30, Math.round(100f * getWidth() / LARGHEZZA)));
            web.loadDataWithBaseURL(base, pagina, "text/html", "utf-8", null);
        });
        main.postDelayed(troppoTardi, PRONTA_ENTRO_MS);
    }

    /** La stanza scelta sulla mappa piatta: la vista 3D ci va (piano 0 = primo piano, 1 = piano terra). */
    public void mostra(int piano, String nome) {
        if (piano == this.piano && eq(nome, this.nome)) return;
        this.piano = piano;
        this.nome = nome;
        if (pronta) vai();
    }

    private void vai() {
        if (web == null) return;
        String n = nome == null ? "" : nome.replace("\\", "").replace("'", "\\'");
        web.evaluateJavascript("window.vai && window.vai(" + piano + ",'" + n + "')", null);
    }

    /** Dopo distruggi(): pronta a ricaricarsi con avvia(). */
    public void ricomincia() {
        pronta = false;
        esito = null;
        piano = -1;
        nome = null;
        setAlpha(0f);
    }

    public boolean inCorso() {
        return web != null;
    }

    public boolean attiva() {
        return web != null && pronta;
    }

    public void ferma() {
        if (web != null) web.onPause();
    }

    public void riprendi() {
        if (web != null) web.onResume();
    }

    public void distruggi() {
        main.removeCallbacksAndMessages(null);
        if (web != null) {
            removeView(web);
            web.destroy();
            web = null;
        }
    }

    private void togli(String perche, boolean lenta) {
        if (web == null && !pronta && esito == null) return;
        Log.w(TAG, "tolta: " + perche);
        if (lenta) prefs.edit().putLong("lenta", System.currentTimeMillis()).apply();
        boolean c = pronta;
        pronta = false;
        distruggi();
        setVisibility(GONE);
        Esito e = esito;
        esito = null;
        if (e != null) e.tolta(perche);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** Quello che la pagina 3D può chiedere alla TV: il token per leggere gli stati e l'esito del caricamento. */
    private final class Ponte {
        private final String token;

        Ponte(String token) {
            this.token = token;
        }

        /** Pixel per punto CSS con cui disegnare: 0,5 basta per un riquadro guardato dal divano. */
        @JavascriptInterface
        public double densita() {
            return DENSITA;
        }

        @JavascriptInterface
        public String token() {
            return token;
        }

        @JavascriptInterface
        public void pronto() {
            main.post(() -> {
                if (web == null) return;
                main.removeCallbacks(troppoTardi);
                pronta = true;
                setAlpha(1f);
                if (piano >= 0) vai();
                if (esito != null) esito.pronta();
            });
        }

        @JavascriptInterface
        public void fps(int f) {
            Log.i(TAG, "fps " + f);
            prefs.edit().putInt("fps", f).apply();
            if (f < FPS_MINIMI) main.post(() -> togli("troppo lenta su questa TV (" + f + " fotogrammi al secondo)", true));
        }

        private int lenti;

        /** Fotogrammi al secondo mentre la vista si sposta: due spostamenti lenti di fila e torna la mappa piatta. */
        @JavascriptInterface
        public void fpsMovimento(int f) {
            Log.i(TAG, "fps movimento " + f);
            prefs.edit().putInt("fps_movimento", f).apply();
            lenti = f < FPS_MINIMI ? lenti + 1 : 0;
            if (lenti >= 2) main.post(() -> togli("troppo lenta negli spostamenti (" + f + " fotogrammi al secondo)", true));
        }

        @JavascriptInterface
        public void errore(String m) {
            Log.w(TAG, "errore: " + m);
            // Dopo il caricamento un errore qualsiasi della scheda non toglie la vista; il disegno perso sì.
            main.post(() -> {
                if (!pronta || m.startsWith("webgl")) togli(m, false);
            });
        }
    }
}
