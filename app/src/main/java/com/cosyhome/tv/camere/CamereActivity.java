package com.cosyhome.tv.camere;

import com.cosyhome.tv.R;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Una pagina di telecamere: griglia di riquadri, OK ingrandisce. Le immagini arrivano da Home Assistant di casa
 * (/api/camera_proxy), mai da servizi esterni. Le telecamere Netatmo si aggiornano da sole mentre la pagina è aperta;
 * le Blink mostrano l'ultima foto salvata con la sua data, e ne scattano una nuova solo se lo chiedi (batteria).
 */
public abstract class CamereActivity extends Activity {
    private static final long GRIGLIA_MS = 8_000;
    private static final long GRANDE_MS = 2_000;
    private static final long ATTESA_BLINK_MS = 90_000;

    /** Il titolo della pagina e quali telecamere mostra. */
    protected abstract String titolo();

    protected abstract List<Camere.Telecamera> telecamere(Camere.Impostazioni imp);

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newFixedThreadPool(3);
    /** Telecamere con una richiesta d'immagine in corso: mai due insieme per la stessa. */
    private final Set<String> inCorso = new HashSet<>();

    private Camere.Impostazioni imp;
    private final List<Camere.Telecamera> camere = new ArrayList<>();
    private final List<Riquadro> riquadri = new ArrayList<>();
    private TextView status;
    private TextView orologio;
    private final Runnable minuto = new Runnable() {
        @Override
        public void run() {
            segnaOra();
            main.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };
    private GridLayout griglia;
    private int larghezza;
    private int altezza;

    private FrameLayout grande;
    private ImageView grandeFoto;
    private TextView grandeNome;
    private TextView grandeInfo;
    /** La telecamera ingrandita, -1 se si vede la griglia. */
    private int aperta = -1;
    private boolean attesaBlink;

    private final class Riquadro {
        final Camere.Telecamera cam;
        final FrameLayout vista;
        final ImageView foto;
        final TextView info;
        long scatto;
        /** L'ultima immagine non è arrivata: le Blink allora riprovano al giro dopo. */
        boolean errore;

        Riquadro(Camere.Telecamera cam, FrameLayout vista, ImageView foto, TextView info) {
            this.cam = cam;
            this.vista = vista;
            this.foto = foto;
            this.info = info;
        }
    }

    private final Runnable giro = new Runnable() {
        @Override
        public void run() {
            if (aperta < 0) {
                for (Riquadro r : riquadri) {
                    if (!r.cam.blink) {
                        carica(r, false);
                    } else if (r.errore) {
                        carica(r, false);
                        leggiScatto(r, null);
                    }
                }
                main.postDelayed(this, GRIGLIA_MS);
            } else {
                Riquadro r = riquadri.get(aperta);
                if (!r.cam.blink) carica(r, true);
                main.postDelayed(this, GRANDE_MS);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout radice = new FrameLayout(this);
        // Lo sfondo della Home, che segue la stagione e la luce dell'ora come lei.
        radice.addView(new HudSfondo(this));

        LinearLayout pagina = new LinearLayout(this);
        pagina.setOrientation(LinearLayout.VERTICAL);
        pagina.setPadding(px(40), px(22 + com.cosyhome.tv.Pagine.SPAZIO_DP), px(40), px(16));
        LinearLayout testa = new LinearLayout(this);
        testa.setOrientation(LinearLayout.HORIZONTAL);
        testa.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout marchio = new LinearLayout(this);
        marchio.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(titolo());
        t.setTextSize(28);
        t.setTextColor(Stile.BIANCO);
        Stile.carattere(t, 600);
        t.setShadowLayer(8, 0, 2, 0x99000000);
        status = new TextView(this);
        status.setTextSize(14);
        status.setTextColor(Stile.SOTTO);
        Stile.carattere(status, 400);
        status.setPadding(0, px(6), 0, 0);
        marchio.addView(t);
        marchio.addView(status);
        testa.addView(marchio, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        orologio = new TextView(this);
        orologio.setTextSize(44);
        orologio.setTextColor(Stile.BIANCO);
        Stile.carattere(orologio, 700);
        orologio.setShadowLayer(10, 0, 2, 0xCC000000);
        testa.addView(orologio);
        griglia = new GridLayout(this);
        pagina.addView(testa);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.topMargin = px(10);
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        pagina.addView(griglia, gp);
        radice.addView(pagina);

        grande = new FrameLayout(this);
        grande.setBackgroundColor(Color.BLACK);
        grande.setVisibility(View.GONE);
        grandeFoto = new ImageView(this);
        grandeFoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
        grande.addView(grandeFoto, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.VERTICAL);
        barra.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE0241F19, 0x00241F19}));
        barra.setPadding(px(40), px(40), px(40), px(22));
        grandeNome = new TextView(this);
        grandeNome.setTextSize(22);
        grandeNome.setTextColor(Color.WHITE);
        Stile.carattere(grandeNome, 600);
        grandeInfo = new TextView(this);
        grandeInfo.setTextSize(14);
        grandeInfo.setTextColor(Stile.SOTTO);
        Stile.carattere(grandeInfo, 400);
        grandeInfo.setPadding(0, px(4), 0, 0);
        barra.addView(grandeNome);
        barra.addView(grandeInfo);
        grande.addView(barra, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        radice.addView(grande, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(radice);
        // Il menu delle pagine della Home, in cima al centro.
        android.widget.LinearLayout pagine = com.cosyhome.tv.Pagine.inCima(this, radice, this instanceof InterneActivity ? com.cosyhome.tv.Pagine.INTERNE : com.cosyhome.tv.Pagine.ESTERNE);
        if (getIntent().getBooleanExtra("pagine.fuoco", false)) pagine.post(() -> com.cosyhome.tv.Pagine.fuoco(pagine));
    }

    @Override
    protected void onResume() {
        super.onResume();
        main.removeCallbacks(minuto);
        main.post(minuto);
        Config.importPushed(this);
        Camere.Impostazioni nuove = Config.load(this);
        if (nuove == null) {
            imp = null;
            camere.clear();
            riquadri.clear();
            griglia.removeAllViews();
            chiudi();
            status.setText("Manca la configurazione: va caricata dall'iMac.");
            return;
        }
        imp = nuove;
        List<Camere.Telecamera> l = telecamere(imp);
        if (!stesse(l)) costruisci(l);
        if (riquadri.isEmpty()) {
            status.setText("Nessuna telecamera in questa pagina.");
            return;
        }
        status.setText(spiegazione());
        for (Riquadro r : riquadri) {
            carica(r, false);
            if (r.cam.blink) leggiScatto(r, null);
        }
        main.removeCallbacks(giro);
        main.postDelayed(giro, aperta < 0 ? GRIGLIA_MS : GRANDE_MS);
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(giro);
        main.removeCallbacks(minuto);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        net.shutdownNow();
        super.onDestroy();
    }

    private String spiegazione() {
        boolean blink = false;
        boolean altre = false;
        for (Camere.Telecamera c : camere) {
            if (c.blink) blink = true; else altre = true;
        }
        StringBuilder s = new StringBuilder();
        if (altre) s.append("Netatmo: immagine nuova ogni 8 secondi");
        if (blink) s.append(altre ? "  ·  " : "").append("Blink: ultima foto, aprila e premi OK per una nuova");
        return s.toString();
    }

    private boolean stesse(List<Camere.Telecamera> l) {
        if (l.size() != camere.size()) return false;
        for (int i = 0; i < l.size(); i++) {
            Camere.Telecamera a = l.get(i);
            Camere.Telecamera b = camere.get(i);
            if (!a.id.equals(b.id) || !a.nome.equals(b.nome) || a.blink != b.blink) return false;
        }
        return true;
    }

    private void costruisci(List<Camere.Telecamera> l) {
        chiudi();
        camere.clear();
        camere.addAll(l);
        riquadri.clear();
        griglia.removeAllViews();
        int n = l.size();
        if (n == 0) return;
        int col = Camere.colonne(n);
        int righe = (n + col - 1) / col;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int spazioL = dm.widthPixels - px(80);
        int spazioA = dm.heightPixels - px(22 + com.cosyhome.tv.Pagine.SPAZIO_DP + 16 + 10) - px(76);
        int margine = px(8);
        larghezza = spazioL / col - margine * 2;
        altezza = larghezza * 9 / 16;
        int maxA = spazioA / righe - margine * 2;
        if (altezza > maxA) {
            altezza = maxA;
            larghezza = altezza * 16 / 9;
        }
        griglia.setColumnCount(col);
        for (int i = 0; i < n; i++) {
            Camere.Telecamera cam = l.get(i);
            FrameLayout v = new FrameLayout(this);
            v.setFocusable(true);
            v.setPadding(px(4), px(4), px(4), px(4));
            v.setBackground(bordo(false));
            ImageView foto = new ImageView(this);
            foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            foto.setBackgroundColor(0xFF1A1612);
            foto.setClipToOutline(true);
            foto.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(9));
                }
            });
            v.addView(foto, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout barra = new LinearLayout(this);
            barra.setOrientation(LinearLayout.VERTICAL);
            barra.setBackground(sotto());
            barra.setPadding(px(14), px(18), px(14), px(10));
            TextView nome = new TextView(this);
            nome.setText(cam.nome);
            nome.setTextSize(16);
            nome.setTextColor(Stile.BIANCO);
            Stile.carattere(nome, 600);
            TextView info = new TextView(this);
            info.setTextSize(12);
            info.setTextColor(Stile.SOTTO);
            Stile.carattere(info, 400);
            info.setPadding(0, px(2), 0, 0);
            info.setText("carico…");
            barra.addView(nome);
            barra.addView(info);
            v.addView(barra, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            Riquadro r = new Riquadro(cam, v, foto, info);
            int indice = i;
            v.setOnFocusChangeListener((view, f) -> view.setBackground(bordo(f)));
            v.setOnClickListener(view -> apri(indice));
            riquadri.add(r);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = larghezza;
            lp.height = altezza;
            lp.setMargins(margine, margine, margine, margine);
            griglia.addView(v, lp);
        }
        riquadri.get(0).vista.requestFocus();
    }

    /** Il vetro delle schede della Home; sul fuoco l'anello bianco. */
    private GradientDrawable bordo(boolean fuoco) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(12));
        d.setColor(fuoco ? 0xF0302922 : Stile.VETRO);
        d.setStroke(fuoco ? Math.round(2.5f * getResources().getDisplayMetrics().density) : px(1), fuoco ? Stile.ANELLO : Stile.BORDO);
        return d;
    }

    /** Sotto il nome: il vetro scuro della Home che sfuma verso l'alto, con gli angoli bassi tondi. */
    private GradientDrawable sotto() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE0241F19, 0x00241F19});
        float r = px(9);
        d.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        return d;
    }

    private void segnaOra() {
        orologio.setText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()));
    }

    private void apri(int i) {
        aperta = i;
        Riquadro r = riquadri.get(i);
        grande.setVisibility(View.VISIBLE);
        grandeNome.setText(r.cam.nome);
        grandeFoto.setImageDrawable(r.foto.getDrawable());
        aggiornaInfoGrande();
        carica(r, true);
        if (r.cam.blink) leggiScatto(r, null);
        main.removeCallbacks(giro);
        main.postDelayed(giro, GRANDE_MS);
    }

    private void chiudi() {
        if (aperta < 0) return;
        int era = aperta;
        aperta = -1;
        attesaBlink = false;
        grande.setVisibility(View.GONE);
        grandeFoto.setImageDrawable(null);
        if (era < riquadri.size()) riquadri.get(era).vista.requestFocus();
        main.removeCallbacks(giro);
        main.postDelayed(giro, GRIGLIA_MS);
    }

    private void aggiornaInfoGrande() {
        if (aperta < 0) return;
        Riquadro r = riquadri.get(aperta);
        String sposta = riquadri.size() > 1 ? "  ·  ◀ ▶ altre telecamere" : "";
        if (r.cam.blink) {
            String eta = Camere.etaFoto(r.scatto, System.currentTimeMillis());
            grandeInfo.setText(attesaBlink ? "Nuova foto chiesta a Blink, attendo…" : eta + "  ·  OK: scatta una nuova foto" + sposta);
        } else {
            grandeInfo.setText(r.info.getText() + sposta);
        }
    }

    /** Con una telecamera ingrandita i tasti servono a lei, non ai riquadri dietro. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (aperta < 0) return super.dispatchKeyEvent(event);
        int k = event.getKeyCode();
        if (k == KeyEvent.KEYCODE_HOME || k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_VOLUME_MUTE || k == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(event);
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) return true;
        switch (k) {
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                chiudi();
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                apri((aperta + riquadri.size() - 1) % riquadri.size());
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                apri((aperta + 1) % riquadri.size());
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (riquadri.get(aperta).cam.blink && !attesaBlink) nuovaFotoBlink(riquadri.get(aperta));
                break;
            default:
                break;
        }
        return true;
    }

    // ---- Rete ----

    /** Scarica l'immagine della telecamera da Home Assistant e la mostra nel riquadro (e ingrandita, se aperta). */
    private void carica(Riquadro r, boolean grandeFormato) {
        Camere.Impostazioni i = imp;
        if (i == null || !inCorso.add(r.cam.id)) return;
        int target = grandeFormato ? getResources().getDisplayMetrics().widthPixels : larghezza;
        net.execute(() -> {
            Bitmap b = null;
            String errore = null;
            try {
                byte[] dati = scarica(i, "/api/camera_proxy/" + r.cam.id);
                if (dati == null) {
                    errore = "non raggiungibile";
                } else {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(dati, 0, dati.length, o);
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = Camere.riduzione(o.outWidth, target);
                    b = BitmapFactory.decodeByteArray(dati, 0, dati.length, o);
                    if (b == null) errore = "immagine non leggibile";
                }
            } catch (Exception e) {
                errore = "non raggiungibile";
            }
            Bitmap foto = b;
            String err = errore;
            main.post(() -> {
                inCorso.remove(r.cam.id);
                if (isFinishing() || !riquadri.contains(r)) return;
                r.errore = foto == null;
                if (foto != null) {
                    r.foto.setImageBitmap(foto);
                    if (!r.cam.blink) r.info.setText("aggiornata alle " + new SimpleDateFormat("H:mm:ss", Locale.ITALY).format(new Date()));
                    else if (r.scatto > 0) r.info.setText(Camere.etaFoto(r.scatto, System.currentTimeMillis()));
                    if (aperta >= 0 && riquadri.get(aperta) == r) grandeFoto.setImageBitmap(foto);
                } else {
                    r.info.setText(err);
                }
                aggiornaInfoGrande();
            });
        });
    }

    /** Legge da Home Assistant quando è stata scattata la foto Blink; poi esegue dopo (sul thread principale). */
    private void leggiScatto(Riquadro r, Runnable dopo) {
        Camere.Impostazioni i = imp;
        if (i == null) return;
        net.execute(() -> {
            long scatto = -1;
            try {
                byte[] dati = scarica(i, "/api/states/" + r.cam.id);
                if (dati != null) {
                    JSONObject a = new JSONObject(new String(dati, StandardCharsets.UTF_8)).optJSONObject("attributes");
                    scatto = Camere.scattoBlink(a == null ? null : a.optString("thumbnail", null));
                }
            } catch (Exception ignored) {
                // Resta la data che c'era.
            }
            long s = scatto;
            main.post(() -> {
                if (isFinishing() || !riquadri.contains(r)) return;
                if (s >= 0) {
                    r.scatto = s;
                    if (!r.errore) r.info.setText(Camere.etaFoto(s, System.currentTimeMillis()));
                }
                aggiornaInfoGrande();
                if (dopo != null) dopo.run();
            });
        });
    }

    /** Chiede a Blink una foto nuova, poi controlla ogni 5 secondi se è arrivata (al massimo 90 secondi). */
    private void nuovaFotoBlink(Riquadro r) {
        Camere.Impostazioni i = imp;
        if (i == null) return;
        attesaBlink = true;
        long prima = r.scatto;
        aggiornaInfoGrande();
        net.execute(() -> {
            int codice = invia(i, "/api/services/blink/trigger_camera", "{\"entity_id\":\"" + r.cam.id + "\"}");
            main.post(() -> {
                if (codice != 200) {
                    attesaBlink = false;
                    grandeInfo.setText(codice == 401 || codice == 403
                            ? "Home Assistant non permette di chiedere la foto da questa TV."
                            : "Blink non ha accettato la richiesta (errore " + codice + "). Riprova più tardi.");
                    return;
                }
                attendiFoto(r, prima, System.currentTimeMillis() + ATTESA_BLINK_MS);
            });
        });
    }

    private void attendiFoto(Riquadro r, long prima, long scadenza) {
        if (!attesaBlink || isFinishing()) return;
        main.postDelayed(() -> leggiScatto(r, () -> {
            if (!attesaBlink) return;
            if (r.scatto > prima) {
                attesaBlink = false;
                carica(r, true);
                aggiornaInfoGrande();
            } else if (System.currentTimeMillis() > scadenza) {
                attesaBlink = false;
                if (aperta >= 0 && riquadri.get(aperta) == r)
                    grandeInfo.setText("La nuova foto non è arrivata: la telecamera potrebbe essere scarica o lontana dal modulo Blink.");
            } else {
                attendiFoto(r, prima, scadenza);
            }
        }), 5_000);
    }

    /** GET con il token della TV; null se la risposta non è 200. Limite 8 MB. */
    private static byte[] scarica(Camere.Impostazioni i, String percorso) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(i.url + percorso).openConnection();
        try {
            c.setRequestProperty("Authorization", "Bearer " + i.token);
            c.setConnectTimeout(8_000);
            c.setReadTimeout(15_000);
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (b.size() + n > 8_000_000) return null;
                    b.write(buf, 0, n);
                }
                return b.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    /** POST JSON con il token della TV; il codice HTTP, 0 se Home Assistant non risponde. */
    private static int invia(Camere.Impostazioni i, String percorso, String json) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(i.url + percorso).openConnection();
            try {
                c.setRequestMethod("POST");
                c.setRequestProperty("Authorization", "Bearer " + i.token);
                c.setRequestProperty("Content-Type", "application/json");
                c.setConnectTimeout(8_000);
                c.setReadTimeout(30_000);
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(json.getBytes(StandardCharsets.UTF_8));
                }
                return c.getResponseCode();
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            return 0;
        }
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
