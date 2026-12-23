package com.cosyhome.tv.camere;

import com.cosyhome.tv.R;

import java.util.List;

/** Le telecamere fuori casa. */
public class EsterneActivity extends CamereActivity {
    @Override
    protected String titolo() {
        return "Telecamere esterne";
    }

    @Override
    protected List<Camere.Telecamera> telecamere(Camere.Impostazioni imp) {
        return imp.esterne;
    }
}
