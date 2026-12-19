#!/usr/bin/env python3
"""Gera docs/index.html (GitHub Pages) a partir de PRIVACIDADE.md. Uso: python3 scripts/gerar_politica.py"""
import html, re, pathlib, unicodedata

raiz = pathlib.Path(__file__).resolve().parent.parent
md = (raiz / "PRIVACIDADE.md").read_text(encoding="utf-8").splitlines()

def ancora(t):
    t = unicodedata.normalize("NFD", t.lower())
    t = "".join(c for c in t if unicodedata.category(c) != "Mn")
    t = re.sub(r"^\d+\.\s*", "", t)
    return re.sub(r"[^a-z0-9]+", "-", t).strip("-")

def inline(t):
    t = html.escape(t, quote=False)
    t = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", t)
    t = re.sub(r"`(.+?)`", r"<code>\1</code>", t)
    t = re.sub(r"\[(.+?)\]\((https?://[^)]+)\)", r'<a href="\2">\1</a>', t)
    t = re.sub(r"(?<![\w/@])([\w.+-]+@[\w-]+\.[\w.]+)", r'<a href="mailto:\1">\1</a>', t)
    t = re.sub(r"(?<![\"/>])(instagram\.com/\w+)", r'<a href="https://\1">\1</a>', t)
    return t

corpo, lista, para = [], None, []
def fecha():
    global lista, para
    if para: corpo.append("<p>" + " ".join(para) + "</p>"); para = []
    if lista: corpo.append(f"</{lista}>"); lista = None

titulo = "Política de Privacidade"
for linha in md:
    s = linha.strip()
    if not s: fecha(); continue
    if s.startswith("# "):
        fecha(); titulo = s[2:]; corpo.append(f"<h1>{inline(s[2:])}</h1>"); continue
    if s.startswith("## "):
        fecha(); corpo.append(f'<h2 id="{ancora(s[3:])}">{inline(s[3:])}</h2>'); continue
    m = re.match(r"^(-|\d+\.)\s+(.*)", s)
    if m:
        tipo = "ul" if m.group(1) == "-" else "ol"
        if para: fecha()
        if lista != tipo:
            if lista: corpo.append(f"</{lista}>")
            corpo.append(f"<{tipo}>"); lista = tipo
        corpo.append(f"<li>{inline(m.group(2))}</li>"); continue
    if lista: fecha()
    para.append(inline(s))
fecha()

pagina = f"""<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(titulo)}</title>
<style>
  body {{ font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; margin: 0; color: #1a1c1e; background: #f6f8fc; line-height: 1.6; }}
  header {{ background: #1877F2; color: #fff; padding: 28px 20px; text-align: center; }}
  header img {{ width: 72px; height: 72px; border-radius: 16px; }}
  header div {{ font-weight: 800; letter-spacing: 2px; font-size: 24px; margin-top: 8px; }}
  main {{ max-width: 760px; margin: -16px auto 40px; background: #fff; border-radius: 20px; padding: 24px 28px; box-shadow: 0 2px 10px rgba(0,0,0,.06); }}
  h1 {{ font-size: 26px; margin-top: 0; }}
  h2 {{ font-size: 19px; margin-top: 28px; color: #1877F2; }}
  a {{ color: #1877F2; }}
  footer {{ text-align: center; color: #5f6368; font-size: 13px; padding-bottom: 32px; }}
</style>
</head>
<body>
<header><img src="logo.png" alt="SYNCRONAG"><div>SYNCRONAG</div></header>
<main>
{chr(10).join(corpo)}
</main>
<footer>SYNCRONAG · desenvolvido por BLVCK BLOC</footer>
</body>
</html>
"""
(raiz / "docs").mkdir(exist_ok=True)
(raiz / "docs" / "index.html").write_text(pagina, encoding="utf-8")
print("docs/index.html gerado")
