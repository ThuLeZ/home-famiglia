package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Casa (Jarvis Casa) nello stile di Home Famiglia: in alto nome, stato, energia e ora, a sinistra la mappa del
 * piano, a destra la stanza scelta, Jarvis e il collegamento. Le frecce passano tra le stanze, OK apre i comandi
 * della stanza; le serrature si vedono e non si aprono. Legge Home Assistant solo mentre la pagina è aperta.
 */
public class MainActivity extends Activity {
    private static final long REFRESH_MS = 10_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private LinearLayout rows;
    private LinearLayout chips;
    private TextView status;
    private TextView clock;
    private TextView tabPrimo;
    private TextView tabTerra;
    private MappaView map;
    /** La casa 3D dietro la mappa piatta; null se tolta o non provata. */
    private Casa3D tre;
    /** Le immagini della casa 3D, sulle TV che non reggono quella vera. */
    private CasaImmagini foto;
    private Config config;
    private List<Ha.Entity> entities = new ArrayList<>();
    private String problem;
    /** Ultima risposta di Jarvis, e il filo della conversazione. */
    private String jarvisReply = "In attesa di istruzioni.";
    private String conversationId = "";
    private static final String[] FRASI = {
            "Ci sono finestre aperte?",
            "Quali luci sono accese?",
            "Quanto manca alla lavatrice?",
            "Spegni le luci del piano terra",
    };
    /** Piano mostrato e stanza scelta (restano tra un aggiornamento e l'altro). */
    private int piano = 0;
    private String stanza;
    /**
     * Comandi clima inviati e non ancora visti nello stato. La pompa di calore passa dal cloud (Daikin Onecta, circa
     * 200 chiamate al giorno) e lo stato arriva dopo 10-15 minuti: ogni comando parte una volta sola, mai ripetuto.
     */
    private static final class Attesa {
        String modo;
        Boolean via;
        Double temp;
        long da = System.currentTimeMillis();

        boolean vuota() {
            return modo == null && via == null && temp == null;
        }
    }

    private static final long ATTESA_MAX_MS = 20 * 60_000;
    private static final long TEMP_PAUSA_MS = 2_000;
    private final Map<String, Attesa> attese = new HashMap<>();
    /** Setpoint scelto con le frecce, inviato dopo due secondi senza tasti (un solo comando per più passi). */
    private final Map<String, Double> bozze = new HashMap<>();
    private final Map<String, Runnable> invii = new HashMap<>();
    /** Dopo OK sulla mappa: il fuoco va sulla prima riga della stanza. */
    private boolean apriStanza;
    /** Dove aggiungono heading, nota, add: la sezione della stanza o il resto del pannello. */
    private LinearLayout dove;
    private LinearLayout stanzaBox;
    /** La struttura del pannello all'ultimo build: se non cambia, i dati nuovi si scrivono sulle righe esistenti. */
    private String ultimaFirma = "";
    private MappaView.Scelta mappaAscolto;
    /**
     * Quello che la TV ha appena chiesto (luce accesa, spenta, luminosità), mostrato subito e tenuto per qualche
     * secondo anche se Home Assistant non l'ha ancora confermato: niente righe che tornano indietro per un attimo.
     */
    private final Map<String, Ha.Entity> previsti = new HashMap<>();
    private final Map<String, Long> previstiFino = new HashMap<>();
    private static final long PREVISTO_MS = 5_000;
    /** Luminosità scelta con le frecce e non ancora inviata: un solo comando dopo l'ultima pressione. */
    private final Map<String, Integer> luminosita = new HashMap<>();
    private static final long LUCE_PAUSA_MS = 450;
    private final Runnable cambioStanza = () -> {
        if (stanzaBox != null && config.complete()) {
            costruisciStanza(Pianta.piano(piano));
            ultimaFirma = firma();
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

        // Intestazione: stato, energia e ora
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView nome = new TextView(this);
        nome.setText("Casa");
        nome.setTextSize(28);
        nome.setTextColor(Stile.BIANCO);
        Stile.carattere(nome, 600);
        nome.setShadowLayer(8, 0, 2, 0x99000000);
        brand.addView(nome);
        status = new TextView(this);
        status.setTextSize(14);
        status.setTextColor(Stile.SOTTO);
        Stile.carattere(status, 400);
        status.setPadding(0, px(6), 0, 0);
        brand.addView(status);
        head.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        head.addView(chips);
        clock = new TextView(this);
        clock.setTextSize(44);
        clock.setTextColor(Stile.BIANCO);
        Stile.carattere(clock, 700);
        clock.setShadowLayer(10, 0, 2, 0xCC000000);
        clock.setPadding(px(28), 0, 0, 0);
        head.addView(clock);
        page.addView(head);
        View spazio = new View(this);
        page.addView(spazio, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(18)));

        // Corpo: mappa a sinistra, pannello a destra
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        page.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(pannello());
        left.setPadding(px(14), px(12), px(14), px(8));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabPrimo = tab("Primo piano", 0);
        tabTerra = tab("Piano terra", 1);
        tabs.addView(tabPrimo);
        tabs.addView(tabTerra);
        left.addView(tabs);
        map = new MappaView(this);
        map.setId(View.generateViewId());
        FrameLayout vista = new FrameLayout(this);
        tre = new Casa3D(this);
        foto = new CasaImmagini(this);
        vista.addView(foto, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        vista.addView(tre, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        vista.addView(map, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Con la casa 3D la mappa piatta è trasparente: l'anello attorno al riquadro dice che le frecce sono lì.
        GradientDrawable anello = new GradientDrawable();
        anello.setCornerRadius(px(10));
        anello.setStroke(Math.round(2.5f * getResources().getDisplayMetrics().density), Stile.ANELLO);
        map.setOnFocusChangeListener((v, f) -> vista.setForeground(f && map.getAlpha() == 0f ? anello : null));
        left.addView(vista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.63f);
        lp.rightMargin = px(18);
        body.addView(left, lp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        body.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.37f));
        setContentView(root);
        // Il menu delle pagine della Home, in cima al centro.
        android.widget.LinearLayout pagine = com.cosyhome.tv.Pagine.inCima(this, root, com.cosyhome.tv.Pagine.CASA, () -> map.requestFocus());
        if (getIntent().getBooleanExtra("pagine.fuoco", false)) pagine.post(() -> com.cosyhome.tv.Pagine.fuoco(pagine));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Config.importPushed(this);
        Pianta.carica(this);
        if (stanza == null) stanza = Pianta.piano(0).prima();
        config = Config.load(this);
        build();
        map.requestFocus();
        if (config.complete()) main.post(refresh);
        avviaTre();
    }

    /** La casa 3D: si prova se c'è il collegamento e la TV non l'ha rifiutata da meno di un giorno. */
    private void avviaTre() {
        if (tre == null) return;
        if (tre.attiva()) {
            tre.riprendi();
            return;
        }
        if (tre.inCorso()) return;
        if (!config.complete() || !tre.daProvare()) {
            usaFoto();
            return;
        }
        tre.avvia(config.url, config.token, new Casa3D.Esito() {
            @Override
            public void pronta() {
                map.setAlpha(0f);
                if (map.isFocused()) map.getOnFocusChangeListener().onFocusChange(map, true);
                mostraTre();
            }

            @Override
            public void tolta(String perche) {
                map.setAlpha(1f);
                map.getOnFocusChangeListener().onFocusChange(map, map.isFocused());
                tre = null;
                usaFoto();
            }
        });
        mostraTre();
    }

    /** Senza la casa 3D vera, le sue immagini se sono arrivate; se no resta la mappa piatta. */
    private void usaFoto() {
        if (foto == null || !CasaImmagini.ci(this)) {
            if (foto != null) foto.libera();
            return;
        }
        map.setAlpha(0f);
        map.getOnFocusChangeListener().onFocusChange(map, map.isFocused());
        mostraTre();
    }

    private void mostraTre() {
        Pianta.Stanza s = Pianta.piano(piano).stanza(stanza);
        String n = s == null ? null : Pianta.nome(s);
        if (tre != null && (tre.attiva() || tre.inCorso())) tre.mostra(piano, n);
        else if (foto != null && map.getAlpha() == 0f) foto.mostra(piano, n);
    }

    /** Indietro dal pannello di destra torna sulla mappa; dalla mappa o dal menu chiude la pagina. */
    @Override
    public void onBackPressed() {
        View f = getCurrentFocus();
        if (f != null && f != map && isDescendant(rows, f)) {
            map.requestFocus();
            return;
        }
        super.onBackPressed();
    }

    private static boolean isDescendant(ViewGroup g, View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == g) return true;
        return false;
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refresh);
        if (tre != null) tre.ferma();
        super.onPause();
    }

    @Override
    protected void onStop() {
        // Fuori dalla pagina la casa 3D non resta in memoria: si ricarica quando si torna.
        if (tre != null && tre.inCorso()) {
            tre.distruggi();
            tre.ricomincia();
            map.setAlpha(1f);
        }
        if (foto != null) foto.libera();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        net.shutdownNow();
        if (tre != null) tre.distruggi();
        if (foto != null) foto.chiudi();
        super.onDestroy();
    }

    /** Quando sono stati chiesti i nomi delle aree; si richiedono ogni NOMI_MS. */
    private long nomiChiesti;
    private static final long NOMI_MS = 10 * 60_000;

    private void load() {
        Config c = config;
        boolean chiediNomi = System.currentTimeMillis() - nomiChiesti > NOMI_MS;
        if (chiediNomi) nomiChiesti = System.currentTimeMillis();
        net.execute(() -> {
            if (chiediNomi) nomi(c);
            HaClient.Reply r = new HaClient(c.url, c.token).get("/api/states");
            List<Ha.Entity> found = null;
            String why = null;
            if (r.ok()) {
                try {
                    found = Casa.filtra(r.body, c.control, c.show);
                } catch (JSONException e) {
                    why = "Non riesco a leggere la risposta di Home Assistant.";
                }
            } else {
                why = Ha.problem(r.code);
            }
            List<Ha.Entity> f = found;
            String w = why;
            main.post(() -> {
                if (isFinishing()) return;
                problem = w;
                if (f != null) entities = f;
                aggiorna();
            });
        });
    }

    /** I nomi delle aree da Home Assistant: se cambiano, la mappa e il titolo della stanza si rifanno. */
    private void nomi(Config c) {
        HaClient.Reply r;
        try {
            r = new HaClient(c.url, c.token).post("/api/template",
                    new org.json.JSONObject().put("template", Pianta.MODELLO_NOMI).toString());
        } catch (JSONException e) {
            return;
        }
        if (!r.ok()) {
            // Home Assistant spento o lento: restano i nomi della pianta e si riprova tra un minuto.
            main.post(() -> nomiChiesti = System.currentTimeMillis() - NOMI_MS + 60_000);
            return;
        }
        java.util.Map<String, String> n = Pianta.nomiAree(r.body);
        main.post(() -> {
            if (n.isEmpty() || n.equals(Pianta.NOMI)) return;
            Pianta.NOMI = java.util.Collections.unmodifiableMap(n);
            ultimaFirma = "";
            if (map != null) map.invalidate();
        });
    }

    private void send(Ha.Call call) {
        send(call, null);
    }

    /** Una chiamata di servizio; se fallisce, fallita viene eseguito sul thread principale. */
    private void send(Ha.Call call, Runnable fallita) {
        if (call == null) return;
        Config c = config;
        net.execute(() -> {
            HaClient.Reply r = new HaClient(c.url, c.token).post(call.path, call.body);
            main.post(() -> {
                if (!r.ok()) {
                    if (fallita != null) fallita.run();
                    status.setText(Ha.problem(r.code));
                }
                main.postDelayed(this::load, 600);
            });
        });
    }

    /** Aggiorna intestazione, mappa e pannello di destra; il fuoco resta dov'era. */
    private void build() {
        clock.setText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()));
        status.setText(stato());
        energia();
        stileTab(tabPrimo, piano == 0);
        stileTab(tabTerra, piano == 1);
        Pianta.Piano p = Pianta.piano(piano);
        if (mappaAscolto == null) mappaAscolto = new MappaView.Scelta() {
            @Override
            public void selezionata(String area) {
                // La mappa si sposta subito; il pannello della stanza si rifà quando le frecce si fermano.
                stanza = area;
                mostraTre();
                main.removeCallbacks(cambioStanza);
                main.postDelayed(cambioStanza, 160);
            }

            @Override
            public void aperta(String area) {
                main.removeCallbacks(cambioStanza);
                stanza = area;
                cambioStanza.run();
                entraNellaStanza();
            }

            @Override
            public boolean bordo(int dx, int dy) {
                if (dx > 0) return entraNellaStanza();
                if (dy < 0) return (piano == 0 ? tabPrimo : tabTerra).requestFocus();
                return false;
            }
        };
        map.mostra(p, entities, config.rooms, stanza, mappaAscolto);
        mostraTre();

        int focused = rows.indexOfChild(rows.getFocusedChild());
        View fuoco = rows.findFocus();
        Object chiave = fuoco == null ? null : fuoco.getTag();
        rows.removeAllViews();
        dove = rows;
        stanzaBox = null;
        ultimaFirma = firma();
        if (config.complete()) {
            stanzaBox = new LinearLayout(this);
            stanzaBox.setOrientation(LinearLayout.VERTICAL);
            rows.addView(stanzaBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            costruisciStanza(p);

            heading("Jarvis");
            TextView reply = new TextView(this);
            reply.setText(jarvisReply);
            reply.setTextSize(15);
            reply.setTextColor(Stile.TESTO);
            Stile.carattere(reply, 400);
            reply.setLineSpacing(0, 1.2f);
            reply.setBackground(pannello());
            reply.setPadding(px(16), px(12), px(16), px(12));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.bottomMargin = px(6);
            rows.addView(reply, bp);
            add(new Row(this, "Scrivi a Jarvis", "Con il telecomando o la tastiera del telefono", false, this::scrivi, null));
            for (String f : FRASI) add(new Row(this, f, null, false, () -> chiedi(f), null));

            List<Ha.Entity> altro = new ArrayList<>();
            for (Ha.Entity e : Pianta.senzaStanza(entities, config.rooms)) if (!energetica(e.id)) altro.add(e);
            if (!altro.isEmpty()) {
                heading("Altro");
                for (Ha.Entity e : altro) riga(e);
            }
        }
        heading("Collegamento");
        Row url = add(new Row(this, "Indirizzo di Home Assistant", "Per esempio http://192.168.1.10:8123", false,
                this::editUrl, null));
        url.setValue(config.url.isEmpty() ? "Non impostato" : config.url);
        Row token = add(new Row(this, "Token di accesso", "Salvato solo su questa TV.", false, this::editToken, null));
        token.setValue(config.token.isEmpty() ? "Non impostato" : "Impostato");

        if (apriStanza) {
            apriStanza = false;
            if (entraNellaStanza()) return;
        }
        if (!config.complete()) {
            url.requestFocus();
            return;
        }
        if (chiave != null) {
            View v = rows.findViewWithTag(chiave);
            if (v != null && v.isFocusable()) {
                v.requestFocus();
                return;
            }
        }
        View keep = focused >= 0 && focused < rows.getChildCount() ? rows.getChildAt(focused) : null;
        if (keep != null && keep.isFocusable()) keep.requestFocus();
    }

    /** La sezione della stanza scelta, in cima al pannello: si rifà da sola quando cambia la stanza. */
    private void costruisciStanza(Pianta.Piano p) {
        View f = stanzaBox.findFocus();
        Object chiave = f == null ? null : f.getTag();
        stanzaBox.removeAllViews();
        LinearLayout prima = dove;
        dove = stanzaBox;
        Pianta.Stanza s = p.stanza(stanza);
        heading(s == null ? "Stanza" : Pianta.nome(s));
        List<Ha.Entity> qui = Pianta.della(stanza, entities, config.rooms);
        if (qui.isEmpty()) nota("Nessun dispositivo collegato alla TV in questa stanza.");
        for (Ha.Entity e : qui) riga(e);
        dove = prima;
        if (chiave != null) {
            View v = stanzaBox.findViewWithTag(chiave);
            if (v != null) v.requestFocus();
            else map.requestFocus();
        }
    }

    /** Il fuoco sulla prima riga comandabile della stanza; false se non ce n'è. */
    private boolean entraNellaStanza() {
        if (stanzaBox == null) return false;
        java.util.ArrayList<View> tutte = stanzaBox.getFocusables(View.FOCUS_DOWN);
        if (tutte.isEmpty()) return false;
        tutte.get(0).requestFocus();
        return true;
    }

    /** Cosa c'è nel pannello: stanza, entità e stato dei climi. Uguale → si aggiornano solo i valori. */
    private String firma() {
        StringBuilder b = new StringBuilder();
        b.append(config.complete()).append('|').append(problem == null).append('|').append(piano).append('|')
                .append(stanza).append('|').append(jarvisReply).append('|').append(attese.keySet()).append(bozze.keySet());
        for (Ha.Entity e : entities) {
            b.append(e.id).append(',');
            if (Casa.scheda(e, config.control)) b.append(e.state).append(e.target).append(e.current).append(e.preset).append(',');
            b.append(e.available()).append(';');
        }
        return b.toString();
    }

    /** Dati nuovi da Home Assistant: se il pannello ha la stessa forma, scrive i valori sulle righe che ci sono. */
    /** La riga sotto il titolo: se Home Assistant non risponde restano gli ultimi valori e si riprova da soli. */
    private String stato() {
        if (!config.complete()) return "Configurazione mancante";
        if (problem != null) return entities.isEmpty() ? problem : problem + " · ultimi valori, riprovo da solo";
        return entities.isEmpty() ? "Collegamento in corso…" : "Casa collegata · si aggiorna da sola";
    }

    private void aggiorna() {
        applicaPrevisti();
        if (stanzaBox == null || !firma().equals(ultimaFirma)) {
            build();
            return;
        }
        clock.setText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()));
        status.setText(stato());
        energia();
        map.mostra(Pianta.piano(piano), entities, config.rooms, stanza, ascoltoMappa());
        for (Ha.Entity e : entities) scriviRiga(e);
    }

    private void scriviRiga(Ha.Entity e) {
        View v = rows.findViewWithTag("ent:" + e.id);
        if (!(v instanceof Row)) return;
        Row r = (Row) v;
        r.setValue(Casa.valore(e));
        if (e.dimmable) r.setBar("on".equals(e.state) ? e.brightness / 100f : 0f);
        r.setAlpha(e.available() ? 1f : 0.45f);
    }

    /** Lo stato chiesto resta in vista finché Home Assistant non lo conferma, al più qualche secondo. */
    private void applicaPrevisti() {
        long ora = System.currentTimeMillis();
        for (String id : new ArrayList<>(previsti.keySet())) {
            Ha.Entity p = previsti.get(id);
            Ha.Entity vera = attuale(id);
            boolean confermato = vera != null && vera.state.equals(p.state)
                    && (p.brightness < 0 || !"on".equals(p.state) || Math.abs(vera.brightness - p.brightness) <= 2);
            boolean inCorso = luminosita.containsKey(id);
            if (!inCorso && (confermato || ora > previstiFino.get(id))) {
                previsti.remove(id);
                previstiFino.remove(id);
                continue;
            }
            sostituisci(p);
        }
    }

    private Ha.Entity attuale(String id) {
        for (Ha.Entity e : entities) if (e.id.equals(id)) return e;
        return null;
    }

    private void sostituisci(Ha.Entity nuova) {
        List<Ha.Entity> l = new ArrayList<>(entities);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(nuova.id)) l.set(i, nuova);
        entities = l;
    }

    /** Mostra subito lo stato chiesto, sulla riga e sulla mappa, prima della risposta di Home Assistant. */
    private void mostraSubito(Ha.Entity e, String stato, int luce) {
        Ha.Entity p = new Ha.Entity(e.id, e.kind, e.name, stato, luce, e.current, e.target, e.unit);
        p.dimmable = e.dimmable;
        previsti.put(e.id, p);
        previstiFino.put(e.id, System.currentTimeMillis() + PREVISTO_MS);
        sostituisci(p);
        scriviRiga(p);
        map.mostra(Pianta.piano(piano), entities, config.rooms, stanza, ascoltoMappa());
    }

    /**
     * Una tapparella: lo stato con la posizione e, se è comandabile, i tasti Alza, Ferma e Abbassa sotto,
     * come i pulsanti del clima. Il tasto premuto si vede subito e la riga dice "In salita…" o "In discesa…".
     */
    private void tapparella(Ha.Entity e) {
        Row r = add(new Row(this, e.name, null, false, null, null));
        r.setTag("ent:" + e.id);
        r.setValue(Casa.valore(e));
        if (!e.available()) {
            r.setAlpha(0.45f);
            return;
        }
        if (!config.control.contains(e.id)) return;
        String[][] tasti = {{"open_cover", "Alza", "opening"}, {"stop_cover", "Ferma", null}, {"close_cover", "Abbassa", "closing"}};
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] t : tasti) {
            TextView b = new TextView(this);
            b.setText(t[1]);
            b.setTextSize(14);
            Stile.carattere(b, 600);
            b.setGravity(Gravity.CENTER);
            b.setPadding(px(8), px(8), px(8), px(8));
            b.setFocusable(true);
            b.setClickable(true);
            b.setTag("tapp:" + e.id + ":" + t[0]);
            b.setNextFocusLeftId(t[0].equals("open_cover") ? map.getId() : View.NO_ID);
            stilePulsante(b, false, false);
            b.setOnFocusChangeListener((v, f) -> stilePulsante(b, false, false));
            b.setOnClickListener(v -> muovi(e.id, t[0], t[2]));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            p.rightMargin = px(6);
            fila.addView(b, p);
        }
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.bottomMargin = px(10);
        dove.addView(fila, fp);
    }

    private void muovi(String id, String servizio, String stato) {
        Ha.Entity e = attuale(id);
        if (e == null) return;
        if (stato != null) {
            Ha.Entity p = new Ha.Entity(e.id, e.kind, e.name, stato, -1, e.current, e.target, e.unit);
            p.posizione = e.posizione;
            previsti.put(id, p);
            previstiFino.put(id, System.currentTimeMillis() + PREVISTO_MS);
            sostituisci(p);
            scriviRiga(p);
            map.mostra(Pianta.piano(piano), entities, config.rooms, stanza, ascoltoMappa());
        }
        send(Ha.call("cover", servizio, id, null), () -> {
            previsti.remove(id);
            load();
        });
    }

    /** OK su una luce o una presa: la riga cambia subito, il comando parte una volta. */
    private void premi(String id) {
        Ha.Entity e = attuale(id);
        if (e == null) return;
        Ha.Call c = Casa.premi(e, config.control);
        if (c == null) return;
        if (e.kind == Ha.Kind.TOGGLE && e.available()) {
            boolean acceso = "on".equals(e.state);
            mostraSubito(e, acceso ? "off" : "on", acceso || e.brightness > 0 ? e.brightness : -1);
        }
        send(c, () -> {
            previsti.remove(id);
            load();
        });
    }

    /** Sinistra/destra su una luce: la barra si muove subito di 10 %, il comando parte quando i tasti si fermano. */
    private void passoLuce(String id, int d) {
        Ha.Entity e = attuale(id);
        if (e == null || Casa.passo(e, config.control, d) == null) return;
        int base = luminosita.containsKey(id) ? luminosita.get(id) : "on".equals(e.state) ? Math.max(e.brightness, 0) : 0;
        int nuova = Math.max(0, Math.min(100, (base + d * 10) / 10 * 10));
        luminosita.put(id, nuova);
        mostraSubito(e, nuova > 0 ? "on" : "off", nuova);
        Runnable vecchio = invii.remove("luce:" + id);
        if (vecchio != null) main.removeCallbacks(vecchio);
        Runnable invio = () -> {
            invii.remove("luce:" + id);
            Integer v = luminosita.remove(id);
            if (v == null) return;
            previstiFino.put(id, System.currentTimeMillis() + PREVISTO_MS);
            send(v > 0 ? Ha.call("light", "turn_on", id, "\"brightness_pct\":" + v) : Ha.call("light", "turn_off", id, null),
                    () -> {
                        previsti.remove(id);
                        load();
                    });
        };
        invii.put("luce:" + id, invio);
        main.postDelayed(invio, LUCE_PAUSA_MS);
    }

    private MappaView.Scelta ascoltoMappa() {
        return mappaAscolto;
    }

    /** I tre valori dell'energia in alto: solare, consumo della casa, batteria. */
    private void energia() {
        chips.removeAllViews();
        for (String[] en : Pianta.ENERGIA) {
            for (Ha.Entity e : entities) {
                if (!e.id.equals(en[0])) continue;
                LinearLayout chip = new LinearLayout(this);
                chip.setOrientation(LinearLayout.VERTICAL);
                chip.setBackground(pannello());
                chip.setPadding(px(16), px(8), px(16), px(8));
                TextView k = new TextView(this);
                // "Consumo": è la potenza che la casa usa in questo momento, non un totale.
                k.setText("casa".equals(en[2]) ? "Consumo" : en[1]);
                k.setTextSize(12);
                Stile.carattere(k, 500);
                k.setTextColor(Stile.SOTTO);
                TextView v = new TextView(this);
                v.setText(Casa.valore(e));
                v.setTextSize(20);
                Stile.carattere(v, 600);
                v.setTextColor(Stile.BIANCO);
                v.setPadding(0, px(4), 0, 0);
                chip.addView(k);
                chip.addView(v);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.leftMargin = px(10);
                chips.addView(chip, cp);
            }
        }
    }

    private static boolean energetica(String id) {
        for (String[] en : Pianta.ENERGIA) if (en[0].equals(id)) return true;
        return false;
    }

    private TextView tab(String label, int indice) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14);
        Stile.carattere(t, 600);
        t.setPadding(px(16), px(8), px(16), px(8));
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnKeyListener((v, k, ev) -> {
            if (ev.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
            if (k == android.view.KeyEvent.KEYCODE_DPAD_DOWN) return map.requestFocus();
            if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && indice == 1) return true;
            return false;
        });
        t.setOnClickListener(v -> {
            if (piano == indice) return;
            piano = indice;
            stanza = Pianta.piano(piano).prima();
            build();
        });
        t.setOnFocusChangeListener((v, f) -> stileTab(t, piano == indice));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.rightMargin = px(8);
        t.setLayoutParams(p);
        return t;
    }

    private void stileTab(TextView t, boolean attivo) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(18));
        d.setColor(attivo ? 0xFFECE0D7 : 0x33FFFFFF);
        d.setStroke(t.isFocused() ? Math.round(2.5f * getResources().getDisplayMetrics().density) : px(1), t.isFocused() ? Stile.ANELLO : 0x2EFFFFFF);
        t.setBackground(d);
        t.setTextColor(attivo ? 0xFF241F19 : Stile.TESTO);
    }

    private GradientDrawable pannello() {
        return Stile.vetro(this);
    }

    /** Una riga di entità: OK accende o spegne (solo i comandabili), le frecce regolano la luce. */
    private void riga(Ha.Entity e) {
        if (Casa.scheda(e, config.control)) {
            schedaClima(e);
            return;
        }
        if (e.domain().equals("cover")) {
            tapparella(e);
            return;
        }
        Ha.Call press = Casa.premi(e, config.control);
        boolean steps = Casa.passo(e, config.control, 1) != null;
        boolean bar = e.kind == Ha.Kind.TOGGLE && e.dimmable;
        String id = e.id;
        Row r = add(new Row(this, e.name, null, bar, press == null ? null : () -> premi(id),
                steps ? d -> passoLuce(id, d) : null));
        r.setTag("ent:" + e.id);
        r.setValue(Casa.valore(e));
        if (bar) r.setBar("on".equals(e.state) ? e.brightness / 100f : 0f);
        if (!e.available()) r.setAlpha(0.45f);
        if (e.kind == Ha.Kind.LOCK) r.setDetail("Solo stato: dalla TV le serrature non si aprono.");
    }

    /**
     * La scheda di un clima comandabile (la pompa di calore): la riga con le frecce per il setpoint, se esiste,
     * i pulsanti Spento / Caldo / Freddo / Auto e "Fuori casa". Dopo un comando: "Inviato, si aggiorna tra qualche
     * minuto" finché lo stato non lo conferma.
     */
    private void schedaClima(Ha.Entity e) {
        Attesa a = attese.get(e.id);
        if (a != null) {
            if (a.modo != null && a.modo.equals(e.state)) a.modo = null;
            if (a.via != null && a.via == Casa.via(e)) a.via = null;
            if (a.temp != null && !Double.isNaN(e.target) && Math.abs(a.temp - e.target) < 0.01) a.temp = null;
            if (a.vuota() || System.currentTimeMillis() - a.da > ATTESA_MAX_MS) {
                attese.remove(e.id);
                a = null;
            }
        }
        boolean regola = Casa.regolabile(e, config.control);
        Row r = add(new Row(this, e.name, null, false, null, regola ? d -> passoClima(e, d) : null));
        r.setTag("clima:" + e.id);
        Double voluta = bozze.containsKey(e.id) ? bozze.get(e.id) : a != null ? a.temp : null;
        if (voluta != null) {
            String m = Casa.nomeModalita(e.state);
            String ora = Double.isNaN(e.current) ? "" : Ha.number(e.current) + "° → ";
            r.setValue((m.isEmpty() ? "" : m + " · ") + ora + Ha.number(voluta) + "°");
        } else {
            r.setValue(Casa.valore(e));
        }
        if (!e.available()) r.setAlpha(0.45f);
        if (a != null) r.setDetail("Inviato, si aggiorna tra qualche minuto");
        else if (bozze.containsKey(e.id)) r.setDetail("Invio tra un attimo…");
        else if (regola) r.setDetail("← → temperatura impostata");
        else if (e.available()) r.setDetail("Temperatura dalla curva climatica");

        if (!e.available()) return;
        List<String[]> modi = Casa.modalita(e);
        if (!modi.isEmpty()) {
            LinearLayout fila = new LinearLayout(this);
            fila.setOrientation(LinearLayout.HORIZONTAL);
            String chiesto = a == null ? null : a.modo;
            for (String[] m : modi) {
                TextView t = new TextView(this);
                t.setText(m[1]);
                t.setTextSize(14);
                Stile.carattere(t, 600);
                t.setGravity(Gravity.CENTER);
                t.setPadding(px(8), px(8), px(8), px(8));
                t.setFocusable(true);
                t.setClickable(true);
                t.setTag("clima:" + e.id + ":" + m[0]);
                boolean attivo = m[0].equals(e.state);
                boolean inviato = m[0].equals(chiesto);
                stilePulsante(t, attivo, inviato);
                t.setOnFocusChangeListener((v, f) -> stilePulsante(t, attivo, inviato));
                t.setOnClickListener(v -> modoClima(e, m[0]));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                p.rightMargin = px(6);
                fila.addView(t, p);
            }
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fp.bottomMargin = px(6);
            dove.addView(fila, fp);
        }
        if (Casa.fuoriCasa(e)) {
            Row f = add(new Row(this, "Fuori casa", null, false, () -> fuoriCasa(e), null));
            f.setTag("fuori:" + e.id);
            boolean via = a != null && a.via != null ? a.via : Casa.via(e);
            f.setValue(via ? "Sì" : "No");
            if (a != null && a.via != null) f.setDetail("Inviato, si aggiorna tra qualche minuto");
        }
    }

    private void stilePulsante(TextView t, boolean attivo, boolean inviato) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(18));
        d.setColor(attivo ? 0xFFECE0D7 : 0x33FFFFFF);
        int bordo = t.isFocused() ? Stile.ANELLO : inviato ? Stile.AMBRA : 0x2EFFFFFF;
        d.setStroke(t.isFocused() || inviato ? Math.round(2.5f * getResources().getDisplayMetrics().density) : px(1), bordo);
        t.setBackground(d);
        t.setTextColor(attivo ? 0xFF241F19 : Stile.TESTO);
    }

    private Attesa attesa(String id) {
        Attesa a = attese.get(id);
        if (a == null) {
            a = new Attesa();
            attese.put(id, a);
        }
        a.da = System.currentTimeMillis();
        return a;
    }

    private void modoClima(Ha.Entity e, String modo) {
        Attesa a = attese.get(e.id);
        if (a != null && modo.equals(a.modo)) return;
        // Se un altro comando è in viaggio, si invia anche la modalità già mostrata: altrimenti arriverebbe quello.
        boolean inViaggio = a != null && a.modo != null;
        Ha.Call c = Casa.modo(e, config.control, modo, inViaggio);
        if (c == null) return;
        Attesa n = attesa(e.id);
        n.modo = modo.equals(e.state) ? null : modo;
        if (n.vuota()) attese.remove(e.id);
        send(c, () -> annulla(e.id, "modo"));
        build();
    }

    private void fuoriCasa(Ha.Entity e) {
        Attesa a = attese.get(e.id);
        boolean inViaggio = a != null && a.via != null;
        boolean si = !(inViaggio ? a.via : Casa.via(e));
        Ha.Call c = Casa.fuoriCasa(e, config.control, si, inViaggio);
        if (c == null) return;
        Attesa n = attesa(e.id);
        n.via = si == Casa.via(e) ? null : si;
        if (n.vuota()) attese.remove(e.id);
        send(c, () -> annulla(e.id, "via"));
        build();
    }

    private void passoClima(Ha.Entity e, int d) {
        Attesa a = attese.get(e.id);
        double da = bozze.containsKey(e.id) ? bozze.get(e.id) : a != null && a.temp != null ? a.temp : e.target;
        if (Double.isNaN(da)) return;
        bozze.put(e.id, Casa.passoTemperatura(e, da, d));
        Runnable prima = invii.remove(e.id);
        if (prima != null) main.removeCallbacks(prima);
        Runnable invio = () -> {
            invii.remove(e.id);
            Double t = bozze.remove(e.id);
            Ha.Entity ora = e;
            for (Ha.Entity x : entities) if (x.id.equals(e.id)) ora = x;
            Attesa b = attese.get(e.id);
            if (t == null || (b != null && b.temp != null && Math.abs(b.temp - t) < 0.01)) {
                build();
                return;
            }
            boolean inViaggio = b != null && b.temp != null;
            Ha.Call c = Casa.temperatura(ora, config.control, t, inViaggio);
            if (c != null) {
                Attesa n = attesa(e.id);
                n.temp = Math.abs(t - ora.target) < 0.01 ? null : t;
                if (n.vuota()) attese.remove(e.id);
                send(c, () -> annulla(e.id, "temp"));
            }
            build();
        };
        invii.put(e.id, invio);
        main.postDelayed(invio, TEMP_PAUSA_MS);
        build();
    }

    /** Il comando non è partito: niente "inviato". */
    private void annulla(String id, String campo) {
        Attesa a = attese.get(id);
        if (a == null) return;
        if (campo.equals("modo")) a.modo = null;
        if (campo.equals("via")) a.via = null;
        if (campo.equals("temp")) a.temp = null;
        if (a.vuota()) attese.remove(id);
        build();
    }

    private void scrivi() {
        edit("Chiedi a Jarvis", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, v -> {
            if (!v.trim().isEmpty()) chiedi(v.trim());
        });
    }

    /** Domanda a Jarvis; se il modello cloud non risponde, riprova con l'assistente locale di Home Assistant. */
    private void chiedi(String testo) {
        Config c = config;
        jarvisReply = "Elaboro… (" + testo + ")";
        build();
        net.execute(() -> {
            String agente = c.agent.isEmpty() ? "conversation.google_ai_jarvis" : c.agent;
            HaClient.Reply r = new HaClient(c.url, c.token).post("/api/conversation/process",
                    Casa.domanda(testo, agente, conversationId));
            String t = r.ok() ? Casa.risposta(r.body) : null;
            if (t != null) {
                String id = Casa.conversazione(r.body);
                if (!id.isEmpty()) conversationId = id;
            } else {
                HaClient.Reply l = new HaClient(c.url, c.token).post("/api/conversation/process",
                        Casa.domanda(testo, "conversation.home_assistant", null));
                t = l.ok() ? Casa.risposta(l.body) : null;
                if (t != null) t = t + "  (assistente locale)";
            }
            String fine = t != null ? t : "Jarvis non risponde in questo momento. Riprova tra poco.";
            main.post(() -> {
                if (isFinishing()) return;
                jarvisReply = "«" + testo + "»\n" + fine;
                build();
                main.postDelayed(this::load, 800);
            });
        });
    }

    private void editUrl() {
        edit("Indirizzo di Home Assistant", config.url.isEmpty() ? "http://" : config.url,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, v -> {
                    String u = Ha.normalizeUrl(v);
                    if (!u.isEmpty() && !Ha.validUrl(u)) {
                        status.setText("Indirizzo non valido");
                        return;
                    }
                    Config.saveUrl(this, u);
                    reload();
                });
    }

    private void editToken() {
        edit("Token di accesso", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, v -> {
            if (v.trim().isEmpty()) return;
            Config.saveToken(this, v);
            reload();
        });
    }

    private void reload() {
        config = Config.load(this);
        problem = null;
        entities = new ArrayList<>();
        main.removeCallbacks(refresh);
        build();
        if (config.complete()) main.post(refresh);
    }

    private interface Done {
        void done(String value);
    }

    private void edit(String title, String start, int type, Done done) {
        EditText field = new EditText(this);
        field.setInputType(type);
        field.setSingleLine(true);
        field.setText(start);
        field.setSelection(start.length());
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(field)
                .setPositiveButton("Invia", (d, w) -> done.done(field.getText().toString()))
                .setNegativeButton("Annulla", null)
                .show();
        field.requestFocus();
    }

    private void heading(String text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextSize(17);
        Stile.carattere(h, 600);
        h.setTextColor(Stile.BIANCO);
        h.setShadowLayer(6, 0, 1, 0xCC000000);
        boolean primo = dove == stanzaBox && dove.getChildCount() == 0 || dove.getChildCount() == 0 && rows.getChildCount() == 0;
        h.setPadding(px(2), px(primo ? 2 : 18), 0, px(8));
        dove.addView(h);
    }

    private void nota(String text) {
        TextView n = new TextView(this);
        n.setText(text);
        n.setTextSize(14);
        n.setTextColor(Stile.SPENTO);
        Stile.carattere(n, 400);
        n.setPadding(px(6), px(2), 0, px(4));
        dove.addView(n);
    }

    private Row add(Row r) {
        // Sinistra dal pannello torna sempre sulla mappa (sulle luci regolabili sinistra/destra è la luminosità).
        r.setNextFocusLeftId(map.getId());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = px(6);
        dove.addView(r, p);
        return r;
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
