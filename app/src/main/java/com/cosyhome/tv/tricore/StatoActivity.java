package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * «Il mio stato»: recupero, HRV, sonno, forma, gara e sedute di oggi e domani da TriCore. È la scheda «TriCore» del
 * launcher. Legge TriCore solo mentre è aperta, ogni 15 minuti.
 */
public class StatoActivity extends Activity {
    private static final long REFRESH_MS = 15 * 60_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private LinearLayout sinistra, destra;
    private OlogrammaView corpo;
    private TextView status, clock;
    private final Runnable minuto = new Runnable() {
        @Override
        public void run() {
            orologio();
            main.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            load();
            main.postDelayed(this, REFRESH_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        root.addView(new HudSfondo(this));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(40), px(22 + com.cosyhome.tv.Pagine.SPAZIO_DP), px(40), px(18));
        root.addView(page);

        // Intestazione come Casa: titolo e stato a sinistra, ora a destra.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Il mio stato");
        title.setTextSize(28);
        title.setTextColor(Stile.BIANCO);
        Stile.carattere(title, 600);
        title.setShadowLayer(8, 0, 2, 0x99000000);
        brand.addView(title);
        status = new TextView(this);
        status.setTextSize(14);
        status.setTextColor(Stile.SOTTO);
        Stile.carattere(status, 400);
        status.setPadding(0, px(6), 0, 0);
        brand.addView(status);
        head.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        clock = new TextView(this);
        clock.setTextSize(44);
        clock.setTextColor(Stile.BIANCO);
        Stile.carattere(clock, 700);
        clock.setShadowLayer(10, 0, 2, 0xCC000000);
        head.addView(clock);
        page.addView(head);
        page.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(14)));

        // Corpo: dati a sinistra e a destra nel vetro della Home, l'ologramma in mezzo.
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        page.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        sinistra = colonna(body, 0.28f);
        corpo = new OlogrammaView(this);
        body.addView(corpo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f));
        destra = colonna(body, 0.28f);
        setContentView(root);
        // Il menu delle pagine della Home, in cima al centro.
        android.widget.LinearLayout pagine = com.cosyhome.tv.Pagine.inCima(this, root, com.cosyhome.tv.Pagine.TRICORE);
        if (getIntent().getBooleanExtra("pagine.fuoco", false)) pagine.post(() -> com.cosyhome.tv.Pagine.fuoco(pagine));
    }

    private LinearLayout colonna(LinearLayout body, float peso) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(Stile.vetro(this));
        scroll.setPadding(px(12), px(8), px(12), px(8));
        scroll.setClipToPadding(false);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(l);
        body.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, peso));
        return l;
    }

    private void orologio() {
        clock.setText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        corpo.onResume();
        main.post(refresh);
        main.post(minuto);
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refresh);
        main.removeCallbacks(minuto);
        corpo.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        net.shutdownNow();
        super.onDestroy();
    }

    private void load() {
        String[] link = Stato.collegamento(Config.load(this).statusUrl);
        if (link == null) {
            status.setText("Manca il link di TriCore: va caricato dall'iMac.");
            return;
        }
        status.setText("Leggo TriCore…");
        net.execute(() -> {
            String body = null;
            String why = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(link[0]).openConnection();
                c.setRequestProperty("X-Status-Token", link[1]);
                c.setConnectTimeout(10_000);
                c.setReadTimeout(15_000);
                int code = c.getResponseCode();
                if (code == 200) {
                    try (InputStream in = c.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream()) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0 && b.size() < 200_000) b.write(buf, 0, n);
                        body = b.toString(StandardCharsets.UTF_8.name());
                    }
                } else {
                    why = code == 404 ? "Link di TriCore non valido: copialo di nuovo." : code == 503
                            ? "TriCore non ha ancora i dati: riprova tra qualche minuto." : "TriCore ha risposto con errore " + code + ".";
                }
                c.disconnect();
            } catch (Exception e) {
                why = "Non riesco a raggiungere TriCore.";
            }
            String b = body;
            String w = why;
            main.post(() -> {
                if (isFinishing()) return;
                if (b == null) {
                    status.setText(w);
                    return;
                }
                try {
                    show(Stato.righe(b));
                    corpo.setLivelli(Stato.livelli(b));
                    status.setText("Aggiornato da TriCore alle " + new SimpleDateFormat("H:mm", Locale.ITALY).format(new Date()));
                } catch (Exception e) {
                    status.setText("Non riesco a leggere la risposta di TriCore.");
                }
            });
        });
    }

    /** Recupero e forma a sinistra, gara e sedute a destra; righe focalizzabili solo per scorrere. */
    private void show(List<Stato.Riga> list) {
        sinistra.removeAllViews();
        destra.removeAllViews();
        String section = null;
        Row prima = null;
        for (Stato.Riga r : list) {
            LinearLayout col = r.sezione.equals("Recupero di oggi") || r.sezione.equals("Forma") ? sinistra : destra;
            if (!r.sezione.equals(section)) {
                section = r.sezione;
                TextView h = new TextView(this);
                h.setText(section);
                h.setTextSize(15);
                h.setTextColor(Stile.BIANCO);
                Stile.carattere(h, 600);
                h.setPadding(px(4), px(col.getChildCount() == 0 ? 6 : 16), 0, px(8));
                col.addView(h);
            }
            Row row = new Row(this, r.nome, null, false, () -> { }, null);
            row.setValue(r.valore.isEmpty() ? " " : r.valore);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = px(8);
            col.addView(row, lp);
            if (prima == null) prima = row;
        }
        if (prima != null && getCurrentFocus() == null) prima.requestFocus();
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
