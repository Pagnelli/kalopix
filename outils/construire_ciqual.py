"""Réduit la table CIQUAL 2025 (ANSES, CC BY 4.0) à un TSV embarqué dans l'application."""
import sys, re, xml.etree.ElementTree as ET
import openpyxl

alim_xml, xlsx, sortie = sys.argv[1:4]
noms = {}
for a in ET.parse(alim_xml).getroot().iter("ALIM"):
    code = a.findtext("alim_code").strip()
    noms[code] = (a.findtext("alim_nom_fr") or "").strip()

wb = openpyxl.load_workbook(xlsx, read_only=True, data_only=True)
ws = wb.worksheets[0]
lignes = ws.iter_rows(values_only=True)
entete = [re.sub(r"\s*\n\s*", " ", str(h or "")).replace("1169 2011", "1169/2011").replace("kcal 100g", "kcal/100g").replace("(g 100g", "(g/100g") for h in next(lignes)]
def col(motif):
    for i, h in enumerate(entete):
        if re.search(motif, h, re.I): return i
    raise SystemExit("colonne absente : " + motif + " | " + " / ".join(entete[:20]))
i_code, i_grp = col(r"^alim_code$"), col(r"^alim_grp_nom_eng$")
i_kcal = col(r"Regulation EU No 1169/2011 \(kcal")
i_prot, i_glu, i_lip, i_fib = col(r"^Protein \(g"), col(r"^Carbohydrate \(g"), col(r"^Fat \(g"), col(r"^Fibres \(g")

def nombre(v):
    if v is None: return ""
    if isinstance(v, (int, float)): return f"{v:.2f}".rstrip("0").rstrip(".")
    s = str(v).strip().replace(",", ".")
    if s in ("-", ""): return ""
    if s.lower() == "traces": return "0"
    m = re.match(r"<\s*([\d.]+)", s)
    if m: return f"{float(m.group(1))/2:.2f}".rstrip("0").rstrip(".")
    try: return f"{float(s):.2f}".rstrip("0").rstrip(".")
    except ValueError: return ""

GROUPES = {
    "baby food": "Aliments infantiles", "beverages": "Boissons", "cereal products": "Produits céréaliers",
    "fats and oils": "Matières grasses", "fruits, vegetables, legumes and nuts": "Fruits, légumes, légumineuses et oléagineux",
    "ice cream and sorbet": "Glaces et sorbets", "meat, egg and fish": "Viandes, œufs, poissons",
    "milk and milk products": "Lait et produits laitiers", "miscellaneous": "Divers",
    "starters and dishes": "Entrées et plats composés", "sugar and confectionery": "Produits sucrés",
}
n = sans = 0
with open(sortie, "w", encoding="utf-8", newline="\n") as f:
    f.write("# Table CIQUAL 2025 (ANSES), licence CC BY 4.0, doi:10.5281/zenodo.17550132\n")
    f.write("code\tnom\tgroupe\tkcal\tproteines\tglucides\tlipides\tfibres\n")
    for r in lignes:
        if r[i_code] is None: continue
        code = str(int(r[i_code])) if isinstance(r[i_code], (int, float)) else str(r[i_code]).strip()
        kcal = nombre(r[i_kcal])
        if not kcal: sans += 1; continue
        nom = re.sub(r"\s+", " ", noms.get(code, ""))
        if not nom: continue
        f.write("\t".join([code, nom, GROUPES.get(re.sub(r"\s+", " ", str(r[i_grp] or "")).strip(), "Divers"), kcal, nombre(r[i_prot]), nombre(r[i_glu]), nombre(r[i_lip]), nombre(r[i_fib])]) + "\n")
        n += 1
print("aliments écrits :", n, "| sans énergie, écartés :", sans)
