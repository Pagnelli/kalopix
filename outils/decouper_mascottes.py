"""Découpe les dix mascottes d'une planche d'illustrations ; le fond clair relié aux bords devient transparent."""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage

src, dest = sys.argv[1], sys.argv[2]
im = Image.open(src).convert("RGB")
k = im.width / 2576
noms = [["pomme", "avocat", "brocoli", "carotte", "fraise"], ["banane", "orange", "citron", "poire", "tomate"]]
xs, ys, cote, marge = [134, 609, 1084, 1559, 2034], [240, 808], 407, 22
for r, y in enumerate(ys):
    for c, x in enumerate(xs):
        box = tuple(int(v * k) for v in (x + marge, y + marge, x + cote - marge, y + cote - marge))
        a = np.asarray(im.crop(box)).astype(np.int16)
        lum = a.mean(axis=2)
        sat = a.max(axis=2) - a.min(axis=2)
        cand = ((sat < 34) & (lum > 150)).astype(np.uint8) * 255
        h, w = cand.shape
        etiq, n = ndimage.label(cand > 0)
        bords = set(np.unique(np.concatenate([etiq[0], etiq[-1], etiq[:, 0], etiq[:, -1]]))) - {0}
        fond = np.isin(etiq, list(bords))
        alpha = np.full((h, w), 255.0)
        # bord adouci : transparent au-dessus de 205, opaque au-dessous de 160
        alpha[fond] = np.clip((205 - lum[fond]) / 45 * 255, 0, 255)
        rgba = np.dstack([a.astype(np.uint8), alpha.astype(np.uint8)])
        t = Image.fromarray(rgba, "RGBA")
        bb = t.getchannel("A").point(lambda v: 255 if v > 40 else 0).getbbox()
        t = t.crop(bb)
        s = max(t.size)
        carre = Image.new("RGBA", (s, s), (0, 0, 0, 0))
        carre.paste(t, ((s - t.width) // 2, s - t.height))
        carre.resize((384, 384), Image.LANCZOS).save(f"{dest}/mascotte_{noms[r][c]}.webp", "WEBP", quality=90, method=6)
print("ok")
