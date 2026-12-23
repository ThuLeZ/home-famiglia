package com.cosyhome.tv.camere;

import com.cosyhome.tv.R;

import java.util.List;

/** Le telecamere in casa. */
public class InterneActivity extends CamereActivity {
    @Override
    protected String titolo() {
        return "Telecamere interne";
    }

    @Override
    protected List<Camere.Telecamera> telecamere(Camere.Impostazioni imp) {
        return imp.interne;
    }
}
