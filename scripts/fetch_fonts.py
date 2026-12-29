"""Build time only: bundle the same Google Fonts the web pages use, so they work offline."""
import hashlib, pathlib, re, urllib.request

OUT = pathlib.Path("app/src/main/assets/fonts")
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Safari/537.36"
BASE = "https://fonts.googleapis.com/css2?family=Noto+Serif+Bengali:wght@%s&family=Tinos:wght@400;700&display=swap"

def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=60).read()

OUT.mkdir(parents=True, exist_ok=True)
for name, weights in (("quiz", "400;500;600;700"), ("bakko", "400;700")):
    css = get(BASE % weights).decode()
    urls = sorted(set(re.findall(r"url\((https://fonts\.gstatic\.com/[^)]+)\)", css)))
    assert urls, "no font files in CSS"
    for u in urls:
        f = hashlib.sha1(u.encode()).hexdigest()[:16] + ".woff2"
        if not (OUT / f).exists():
            (OUT / f).write_bytes(get(u))
        css = css.replace(u, "https://appassets.androidplatform.net/fonts/" + f)
    (OUT / (name + ".css")).write_text(css)
    print(name, len(urls), "font files")
