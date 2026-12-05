# Foto dei paesaggi

Le foto che sostituiscono il paesaggio disegnato. Ogni paesaggio ha quattro momenti con la **stessa
inquadratura**, più un Natale facoltativo. Sopra la foto l'app anima il mare che luccica, le luci e le stelle
che tremolano, pioggia, neve e nebbia.

| File | Quando |
|---|---|
| `<paesaggio>-dawn.jpg` | alba |
| `<paesaggio>-day.jpg` | giorno |
| `<paesaggio>-dusk.jpg` | tramonto |
| `<paesaggio>-night.jpg` | notte |
| `<paesaggio>-<stagione>-<momento>.jpg` | facoltative, per stagione: `christmas` (1° dicembre–6 gennaio), `easter` (lunedì santo–Pasquetta), `winter`, `spring`, `summer`, `autumn`; per esempio `sea-christmas-day.jpg`. Se manca, si usa la foto del solo momento; a Natale il tramonto usa la notte di Natale |

Paesaggi: `sea`, `mountains`, `lake`, `hills`, `plains`. Le foto vanno nell'app come
`app/src/main/res/drawable-nodpi/photo_<paesaggio>[_<stagione>]_<momento>.webp` (1920×1080, WebP) e vanno descritte in
`Backdrop.java`: orizzonte, dove finisce l'acqua, da dove viene la luce sull'acqua in ogni momento.

## Come farle (Nano Banana o simili)

1. Genera prima il **giorno** con il prompt del paesaggio.
2. Per alba, tramonto e notte carica l'immagine del giorno e usa i prompt di modifica: l'inquadratura resta
   identica, ed è indispensabile.

Regole per tutte: 16:9; orizzonte a metà altezza; quarto in alto a sinistra solo cielo calmo (lì c'è
l'orologio); il soggetto nel terzo destro tra il 30% e il 60% dell'altezza; sotto il 65% niente di importante
(lì ci sono le righe). Niente persone, barche, uccelli, testo, loghi, filigrane, cornici, vignettature.

### Mare (`sea`): il giorno

```text
Photorealistic landscape photograph of the Amalfi Coast near Salerno, Italy, seen from a terrace slightly above the sea. Wide 16:9 frame, 3840x2160, shot with a 35mm lens, calm and elegant, soft natural light, gentle haze over the distance.

Strict composition:
- The horizon line where the sea meets the sky is exactly at the vertical middle of the image.
- Left half: open calm sea, and far across the gulf a range of hazy blue-green mountains running down to the horizon on the far left.
- Right third: a steep green hillside rising from the sea with a picturesque village of pastel houses (cream, ochre, pink, terracotta, white) stacked on the slope, flat roofs and small terraces, a church with a yellow-and-green majolica dome, lemon terraces, a few umbrella pines. The village sits between 30% and 60% of the image height.
- A small round stone watchtower on a rock in the water at the foot of the hill.
- The upper-left quarter of the image is only clear soft blue sky, completely empty: no sun, no birds, no clouds there (a clock will be placed there).
- Sun high in the upper right, a few soft white clouds only on the right side.
- Below 65% of the height only quiet sea with soft ripples, no boats, nothing important (interface tiles will cover it).

No people, no boats, no birds, no text, no logos, no watermark, no frame, no vignette, no lens flare.
```

### Modifiche (sull'immagine del giorno, per ogni paesaggio)

Alba:
```text
Keep exactly the same image: same camera, same composition, same buildings and landscape, nothing moved or added. Change only the time of day to early dawn: soft pink and peach light, the sun just rising on the horizon slightly right of the centre, pastel sky, pale mist, a few windows still lit warm yellow. Keep the upper-left quarter of the sky empty and calm.
```
Tramonto:
```text
Keep exactly the same image: same camera, same composition, same buildings and landscape, nothing moved or added. Change only the time of day to sunset: the sun low at about 40% from the left, warm orange and violet sky, warm low light, many windows starting to glow. Keep the upper-left quarter of the sky free of the sun and of bright details.
```
Notte:
```text
Keep exactly the same image: same camera, same composition, same buildings and landscape, nothing moved or added. Change only the time of day to a clear night: deep blue sky with a thin crescent moon in the upper right and a few stars, many warm yellow lit windows and soft street lamps, tiny scattered lights in the distance. Keep the upper-left quarter dark and calm, no moon there.
```
Natale (sulla notte):
```text
Keep exactly the same image and composition. Add only Christmas: warm fairy lights along the terraces and a lit Christmas tree among the houses, a light dusting of snow on the roofs. Nothing else changes.
```

Natale di giorno, all'alba o al tramonto (sull'immagine dello stesso momento):
```text
Keep exactly the same image: same camera, same composition, same buildings and landscape, nothing moved or added except decorations. Add Christmas: garlands of greenery and red ribbons on balconies and terraces, a decorated Christmas tree among the houses, warm fairy lights along the terraces (softly glowing), a light dusting of snow on the roofs and terraces. Keep the light and the time of day exactly as they are. Keep the upper-left quarter of the sky empty and calm.
```
