package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;
import android.graphics.PixelFormat;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.SystemClock;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/**
 * Il corpo dell'ologramma disegnato dalla scheda grafica della TV (OpenGL ES 2): i vertici stanno fermi in memoria
 * grafica e a ogni immagine cambiano solo l'angolo e i livelli, così gira fluido anche sulle Philips. Il volume
 * semitrasparente, la griglia (davanti più luminosa, dietro più tenue, le parti piene nel colore del loro livello)
 * e i trattini della pedana. Sta sopra la pagina con lo sfondo trasparente; luce, disco ed etichette li disegna
 * {@link OlogrammaView} sotto.
 */
final class OlogrammaGL extends GLSurfaceView implements GLSurfaceView.Renderer {
    private final Corpo corpo;
    private final float[] livelli = new float[4];
    private final float[] colori = new float[12];
    private volatile long arrivo = -1;
    private final float[] obiettivo = {0, 0, 0, 0};

    private int programma;
    private int aPos, aParte, aQuota;
    private int uAngolo, uPedana, uPitch, uScala, uCentro, uSchermo, uLiv, uCol, uModo;
    private int vbo, iboLinee, iboTri, vboPedana;
    private int nPedana;
    private int w, h;

    OlogrammaGL(Context c, Corpo corpo) {
        super(c);
        this.corpo = corpo;
        setEGLContextClientVersion(2);
        setEGLConfigChooser(new Scelta());
        getHolder().setFormat(PixelFormat.TRANSLUCENT);
        setZOrderOnTop(true);
        setRenderer(this);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        for (int i = 0; i < 4; i++) colore(i, Corpo.CIANO);
    }

    /** I livelli da 0 a 1 (NaN: vuoto) e i colori delle parti; si riempiono in due secondi e mezzo. */
    void setLivelli(float[] liv, int[] col) {
        synchronized (obiettivo) {
            for (int i = 0; i < 4; i++) {
                obiettivo[i] = Float.isNaN(liv[i]) ? 0 : liv[i];
                colore(i, col[i]);
            }
        }
        arrivo = SystemClock.uptimeMillis();
    }

    private void colore(int i, int c) {
        colori[i * 3] = ((c >> 16) & 0xFF) / 255f;
        colori[i * 3 + 1] = ((c >> 8) & 0xFF) / 255f;
        colori[i * 3 + 2] = (c & 0xFF) / 255f;
    }

    // ---- OpenGL ----

    private static final String VERTICI =
            "uniform vec2 uAngolo; uniform vec2 uPedana; uniform vec2 uPitch; uniform float uScala;\n"
                    + "uniform vec2 uCentro; uniform vec2 uSchermo; uniform vec4 uLiv; uniform vec3 uCol[4]; uniform float uModo;\n"
                    + "attribute vec3 aPos; attribute float aParte; attribute float aQuota;\n"
                    + "varying vec4 vColore;\n"
                    + "void main() {\n"
                    + "  vec2 r = aParte > 3.5 ? uPedana : uAngolo;\n"
                    + "  float xr = aPos.x * r.x + aPos.z * r.y;\n"
                    + "  float zr = -aPos.x * r.y + aPos.z * r.x;\n"
                    + "  float y = aPos.y - 0.5;\n"
                    + "  float yr = y * uPitch.x - zr * uPitch.y;\n"
                    + "  float zz = y * uPitch.y + zr * uPitch.x;\n"
                    + "  float pr = " + Corpo.DIST + " / (" + Corpo.DIST + " - zz);\n"
                    + "  vec2 s = vec2(uCentro.x + xr * uScala * pr, uCentro.y - yr * uScala * pr);\n"
                    + "  gl_Position = vec4(s.x / uSchermo.x * 2.0 - 1.0, 1.0 - s.y / uSchermo.y * 2.0, 0.0, 1.0);\n"
                    + "  vec3 ciano = vec3(0.50, 0.91, 1.0); vec3 blu = vec3(0.23, 0.55, 1.0);\n"
                    + "  if (aParte > 3.5) { vColore = vec4(ciano, 0.9); return; }\n"
                    + "  int p = int(aParte + 0.5);\n"
                    + "  float liv = p == 0 ? uLiv.x : p == 1 ? uLiv.y : p == 2 ? uLiv.z : uLiv.w;\n"
                    + "  vec3 col = p == 0 ? uCol[0] : p == 1 ? uCol[1] : p == 2 ? uCol[2] : uCol[3];\n"
                    + "  bool pieno = liv > 0.0 && aQuota <= liv;\n"
                    + "  float davanti = clamp(0.5 + zz * 8.0, 0.0, 1.0);\n"
                    + "  if (uModo < 0.5) vColore = pieno ? vec4(col, 0.13) : vec4(blu, 0.08);\n"
                    + "  else vColore = pieno ? vec4(col, 0.35 + 0.45 * davanti) : vec4(ciano, 0.12 + 0.5 * davanti);\n"
                    + "}\n";

    private static final String FRAMMENTI =
            "precision mediump float; varying vec4 vColore;\n"
                    + "void main() { gl_FragColor = vec4(vColore.rgb * vColore.a, vColore.a); }\n";

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        programma = GLES20.glCreateProgram();
        GLES20.glAttachShader(programma, shader(GLES20.GL_VERTEX_SHADER, VERTICI));
        GLES20.glAttachShader(programma, shader(GLES20.GL_FRAGMENT_SHADER, FRAMMENTI));
        GLES20.glLinkProgram(programma);
        aPos = GLES20.glGetAttribLocation(programma, "aPos");
        aParte = GLES20.glGetAttribLocation(programma, "aParte");
        aQuota = GLES20.glGetAttribLocation(programma, "aQuota");
        uAngolo = GLES20.glGetUniformLocation(programma, "uAngolo");
        uPedana = GLES20.glGetUniformLocation(programma, "uPedana");
        uPitch = GLES20.glGetUniformLocation(programma, "uPitch");
        uScala = GLES20.glGetUniformLocation(programma, "uScala");
        uCentro = GLES20.glGetUniformLocation(programma, "uCentro");
        uSchermo = GLES20.glGetUniformLocation(programma, "uSchermo");
        uLiv = GLES20.glGetUniformLocation(programma, "uLiv");
        uCol = GLES20.glGetUniformLocation(programma, "uCol");
        uModo = GLES20.glGetUniformLocation(programma, "uModo");

        int nv = corpo.vx.length;
        FloatBuffer v = virgola(nv * 5);
        for (int i = 0; i < nv; i++) {
            v.put(corpo.vx[i]).put(corpo.vy[i]).put(corpo.vz[i]).put(corpo.parte[i]).put(corpo.quota[i]);
        }
        vbo = buffer(GLES20.GL_ARRAY_BUFFER, v, nv * 5 * 4);
        iboLinee = buffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, short_(corpo.spigoli), corpo.spigoli.length * 2);
        iboTri = buffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, short_(corpo.triangoli), corpo.triangoli.length * 2);

        // La pedana: 22 trattini come quadrilateri sottili sull'anello, a terra.
        int trattini = 22;
        float r = Corpo.R_PEDANA, sp = 0.0045f;
        FloatBuffer p = virgola(trattini * 6 * 5);
        for (int j = 0; j < trattini; j++) {
            double a0 = j * Math.PI * 2 / trattini, a1 = a0 + Math.PI * 2 / trattini * 0.55;
            float[][] q = {
                    {(float) Math.cos(a0) * (r - sp), (float) Math.sin(a0) * (r - sp)},
                    {(float) Math.cos(a0) * (r + sp), (float) Math.sin(a0) * (r + sp)},
                    {(float) Math.cos(a1) * (r + sp), (float) Math.sin(a1) * (r + sp)},
                    {(float) Math.cos(a1) * (r - sp), (float) Math.sin(a1) * (r - sp)}};
            int[] ordine = {0, 1, 2, 0, 2, 3};
            for (int k : ordine) p.put(q[k][0]).put(-0.005f).put(q[k][1]).put(4f).put(0f);
        }
        nPedana = trattini * 6;
        vboPedana = buffer(GLES20.GL_ARRAY_BUFFER, p, nPedana * 5 * 4);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        w = width;
        h = height;
        GLES20.glViewport(0, 0, width, height);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClearColor(0, 0, 0, 0);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        long ora = SystemClock.uptimeMillis();
        float ang = Corpo.angolo(ora);
        float salita = Corpo.salita(arrivo, ora);
        synchronized (obiettivo) {
            for (int i = 0; i < 4; i++) livelli[i] = obiettivo[i] * salita;
        }

        GLES20.glUseProgram(programma);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUniform2f(uAngolo, (float) Math.cos(ang), (float) Math.sin(ang));
        GLES20.glUniform2f(uPedana, (float) Math.cos(-ang * 0.25f), (float) Math.sin(-ang * 0.25f));
        GLES20.glUniform2f(uPitch, (float) Math.cos(Corpo.PITCH), (float) Math.sin(Corpo.PITCH));
        GLES20.glUniform1f(uScala, Corpo.scala(h));
        GLES20.glUniform2f(uCentro, w / 2f, Corpo.centroY(h));
        GLES20.glUniform2f(uSchermo, w, h);
        GLES20.glUniform4f(uLiv, livelli[0], livelli[1], livelli[2], livelli[3]);
        GLES20.glUniform3fv(uCol, 4, colori, 0);

        attributi(vbo);
        GLES20.glUniform1f(uModo, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboTri);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, corpo.triangoli.length, GLES20.GL_UNSIGNED_SHORT, 0);
        GLES20.glUniform1f(uModo, 1);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboLinee);
        GLES20.glDrawElements(GLES20.GL_LINES, corpo.spigoli.length, GLES20.GL_UNSIGNED_SHORT, 0);

        attributi(vboPedana);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, nPedana);
    }

    private void attributi(int buffer) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 20, 0);
        GLES20.glEnableVertexAttribArray(aParte);
        GLES20.glVertexAttribPointer(aParte, 1, GLES20.GL_FLOAT, false, 20, 12);
        GLES20.glEnableVertexAttribArray(aQuota);
        GLES20.glVertexAttribPointer(aQuota, 1, GLES20.GL_FLOAT, false, 20, 16);
    }

    private static int shader(int tipo, String codice) {
        int s = GLES20.glCreateShader(tipo);
        GLES20.glShaderSource(s, codice);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private static FloatBuffer virgola(int n) {
        return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static ShortBuffer short_(short[] a) {
        ShortBuffer b = ByteBuffer.allocateDirect(a.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        b.put(a).position(0);
        return b;
    }

    private static int buffer(int tipo, java.nio.Buffer dati, int byteCount) {
        dati.position(0);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        GLES20.glBindBuffer(tipo, id[0]);
        GLES20.glBufferData(tipo, byteCount, dati, GLES20.GL_STATIC_DRAW);
        return id[0];
    }

    /** RGBA 8888 con l'alfa per la trasparenza; con 4 campioni di antialiasing se la TV li ha. */
    private static final class Scelta implements EGLConfigChooser {
        @Override
        public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
            EGLConfig c = prova(egl, display, 4);
            return c != null ? c : prova(egl, display, 0);
        }

        private static EGLConfig prova(EGL10 egl, EGLDisplay d, int campioni) {
            int[] attr = campioni > 0
                    ? new int[]{EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, campioni, EGL10.EGL_NONE}
                    : new int[]{EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE};
            EGLConfig[] out = new EGLConfig[1];
            int[] n = new int[1];
            if (!egl.eglChooseConfig(d, attr, out, 1, n) || n[0] == 0) return null;
            return out[0];
        }
    }
}
