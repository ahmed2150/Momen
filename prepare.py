import re, pathlib, shutil, subprocess
A = pathlib.Path('app/src/main/assets'); (A/'fonts').mkdir(parents=True, exist_ok=True)
src = pathlib.Path('design/design.html').read_text(encoding='utf-8')
pages = re.findall(r'<!DOCTYPE html>.*?</html>', src, re.S)
names = {'الرئيسية':'MomenHome','المساعد':'MomenChat','تحليل':'MomenResources','الصلاحيات':'MomenPermissions'}
done = set()
for p in pages:
    title = re.search(r'<title>(.*?)</title>', p, re.S).group(1)
    name = next(v for k, v in names.items() if k in title)
    cfg = re.search(r'<script id="tailwind-config">(.*?)</script>', p, re.S).group(1)
    pathlib.Path('tw.base.js').write_text(cfg, encoding='utf-8')
    p = re.sub(r'<script[^>]*(cdn\.tailwindcss|tailwind-config)[^>]*>.*?</script>', '', p, flags=re.S)
    p = re.sub(r'<link[^>]*fonts\.googleapis[^>]*>', '', p)
    p = re.sub(r'\.\./momen-\w+/', '', p)
    p = p.replace('</head>', '<link rel="stylesheet" href="app.css"></head>').replace('</body>', '<script src="bridge.js"></script></body>')
    (A/f'{name}.html').write_text(p, encoding='utf-8'); done.add(name)
assert len(done) == 4, f'found only {done}'
fonts = ''
files = [f'@fontsource/{f}/{w}.css' for f, ws in [('alexandria',(600,700)),('noto-sans-arabic',(400,500,600)),('jetbrains-mono',(600,700))] for w in ws]
for f in files + ['material-symbols/outlined.css']:
    path = pathlib.Path('node_modules')/f
    css = path.read_text()
    for u in re.findall(r'url\(["\']?([^)"\']+)', css):
        shutil.copy(path.parent/u, A/'fonts'/pathlib.Path(u).name)
    fonts += re.sub(r'url\(["\']?[^)"\']*?([^/)"\']+)["\']?\)', r'url(fonts/\1)', css)
pathlib.Path('in.css').write_text(fonts + '\n@tailwind base;\n@tailwind components;\n@tailwind utilities;\n')
pathlib.Path('tailwind.config.js').write_text("""module.exports = { ...require('./tw.base.js'),
  content: ['app/src/main/assets/*.{html,js}'],
  plugins: [require('@tailwindcss/forms'), require('@tailwindcss/container-queries')] };""")
subprocess.run('npx tailwindcss -i in.css -o app/src/main/assets/app.css --minify', shell=True, check=True)
