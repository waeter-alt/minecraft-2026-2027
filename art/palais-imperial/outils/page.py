"""Assemble la page autonome (images JPEG intégrées). python page.py <dossier des rendus> <sortie.html>"""
import base64, io, sys
from PIL import Image
W, S = sys.argv[1], sys.argv[2]


def img(n, l=1500, q=84):
    im = Image.open(f'{W}/{n}.png').convert('RGB')
    if im.width > l: im = im.resize((l, round(im.height * l / im.width)), Image.LANCZOS)
    b = io.BytesIO(); im.save(b, 'JPEG', quality=q, optimize=True, progressive=True)
    return 'data:image/jpeg;base64,' + base64.b64encode(b.getvalue()).decode()


def fig(n, alt, leg='', l=1500, cls=''):
    return f'<figure class="{cls}"><img src="{img(n, l)}" alt="{alt}" loading="lazy">' + (f'<figcaption>{leg}</figcaption>' if leg else '') + '</figure>'


SIL = [('lame', 'La Lame', 'Un seul donjon qui monte par paliers jusqu\'à une aiguille. Arcs-boutants et pointes.', 173),
       ('couronne', 'La Couronne', 'Huit lames en cercle, reliées par un bandeau d\'or. De loin, une couronne vide.', 108),
       ('porte', 'La Porte', 'Deux dalles lisses taillées en biseau, et le ciel entre elles. Une fente rouge par dalle.', 122)]

def pl(x, z): return 480 + (x - 50) * 19.355, 600 + (z - 30) * 19.355
def cp(z, y): return 700 - (z - 30) * 20, 700 - (y - 118) * 20
def lab(p, t, c=''): return f'<text x="{p[0]:.0f}" y="{p[1]:.0f}" class="{c}">{t}</text>'
def voie(f, pts, c='', fl=True): return f'<polyline class="v {c}" points="{" ".join("%.0f,%.0f" % f(*p) for p in pts)}"' + (' marker-end="url(#f)"' if fl else '') + '/>'
DEF = '<defs><marker id="f" viewBox="0 0 10 10" refX="7" refY="5" markerWidth="4.2" markerHeight="4.2" orient="auto"><path d="M0 0L10 5L0 10z" fill="#E9B44C"/></marker></defs>'


def plan(n, titre, svg, w=960, h=1200):
    return f'<figure class="plan"><svg viewBox="0 0 {w} {h}" role="img" aria-label="{titre}">{DEF}<image href="{img(n, w, 86)}" width="{w}" height="{h}"/>{svg}</svg><figcaption>{titre}</figcaption></figure>'


rdc = voie(pl, [(50, 59), (50, 19)]) + voie(pl, [(50, 54), (31, 54), (31, 48.5), (43, 48.5)]) + voie(pl, [(50, 54), (69, 54), (69, 48.5), (62, 48.5)]) + voie(pl, [(56.7, 8), (56.7, 14)], 's') \
    + lab(pl(50, 34), 'Salle du trône') + lab(pl(50, 36), '40 × 33, haute de 40', 'p') + lab(pl(50, 52.6), 'Hall') + lab(pl(38, 46.2), 'monte', 'p') + lab(pl(64.5, 46.2), 'descend', 'p') + lab(pl(50, 6.6), 'Chambre secrète')
bas = voie(pl, [(62, 48.5), (50.5, 48.5), (50.5, 39)]) + voie(pl, [(43, 21.5), (43, 7)], 's') + lab(pl(50, 32), 'Trésor') + lab(pl(50, 34), '24 × 22', 'p') + lab(pl(36.5, 13), 'passage', 'p') + lab(pl(36.5, 14.6), 'caché', 'p')
haut = voie(pl, [(40, 48.5), (46.5, 48.5), (46.5, 50.5)]) + lab(pl(60, 49.6), 'Salle des') + lab(pl(60, 51.6), 'Intendants') + lab(pl(50, 43.6), 'loge ouverte sur le trône', 'p')
coupe = voie(cp, [(59.5, 104), (18, 104)]) + voie(cp, [(18.6, 91), (6, 103.6)], 's') \
    + lab(cp(28, 124), 'Salle du trône') + lab(cp(51.5, 108.5), 'Hall') + lab(cp(51.2, 122.5), 'Intendants') + lab(cp(31, 96), 'Trésor') + lab(cp(5.5, 108.4), 'Chambre') + lab(cp(5.5, 106.6), 'secrète')

CAS = [('2_serre', '2 villes, écart serré'), ('2_enorme', '2 villes, écart énorme'), ('10_serre', '10 villes, écarts serrés'), ('10_enorme', '10 villes, écarts énormes')]
CLA = [('a', 'Les stèles', 'Hauteur = Influence. La première est contre le trône et porte la couronne.'), ('b', 'Le tableau', 'Une ligne par ville, jauge d\'or en relief. Il prend la place de la verrière.'),
       ('c', 'Les stèles et la bannière', 'Les mêmes stèles ; la bannière de la première pend, immense, au-dessus du trône.')]


def carte(k, l, nom, txt, corps, reco=False):
    return f'<article class="{"reco" if reco else ""}"><header><b>{l}</b><h3>{nom}</h3>{"<em>recommandé</em>" if reco else ""}<p>{txt}</p></header>{corps}<label class="choix"><input type="radio" name="{k}" value="{l} · {nom}"> Je choisis {l}</label></article>'


h = []
h.append('<section id="s1"><h2>1. La silhouette</h2>' + fig('comparaison', 'Palais actuel et trois propositions, même échelle', 'Même échelle. De gauche à droite : aujourd\'hui, A, B, C.', 2350, 'large')
         + fig('v_actuel_face', 'Palais actuel depuis le bas du grand escalier', 'Aujourd\'hui, depuis le bas du grand escalier', 1300, 'large bas') + '<div class="trois">')
for i, (n, nom, t, ht) in enumerate(SIL):
    h.append(carte('Silhouette', 'ABC'[i], nom, f'{t} <span>{ht} blocs de haut.</span>', fig(f'v_{n}_face', nom + ', bas du grand escalier', 'Depuis le bas du grand escalier') + fig(f'v_{n}_34', nom + ', trois quarts', 'De trois quarts') + '<div class="duo">' + fig(f'v_{n}_rue', nom + ', au pied', 'Au pied', 1000) + fig(f'v_{n}_dos', nom + ', dos', 'Le dos', 1000) + '</div>', i == 0))
h.append('</div></section>')
h.append('<section id="s2"><h2>2. L\'intérieur</h2><p class="chapo">Tout part du hall : tout droit le trône, à gauche on monte chez les Intendants, à droite on descend au Trésor. Le passage caché part du Trésor et ressort derrière le trône.</p>'
         + '<div class="plans">' + plan('plan_bas', 'Sous-sol', bas) + plan('plan_rdc', 'Rez-de-chaussée', rdc) + plan('plan_haut', 'Étage', haut) + '</div>'
         + '<div class="coupes">' + plan('coupe_basse', 'Coupe : l\'entrée à gauche, le trône à droite', coupe, 1400, 1400)
         + '<div><table><caption>Temps de marche</caption><tr><td>Porte → trône</td><td>10 s</td></tr><tr><td>Porte → Intendants</td><td>9 s</td></tr><tr><td>Porte → Trésor</td><td>11 s</td></tr><tr><td>Trésor → chambre secrète</td><td>10 s</td></tr><tr><td>Tout voir</td><td>1 min</td></tr></table>'
         + '<h3>Ce que ces dimensions supposent</h3><ul><li>Huit piliers de 14 à 23 blocs, à portée de grappin (30 blocs) depuis le milieu de la salle. En visite, leurs socles sont vides.</li><li>Les piliers forment deux arcs sur les côtés, pas un cercle fermé : on voit le trône depuis la porte, et il reste 21 blocs de large pour le duel.</li><li>18 blocs d\'air au-dessus du plus haut pilier pour la paravoile.</li><li>Le Trésor est creusé sous le palais (13 blocs). Le mont d\'or garde sa taille.</li><li>Les 14 gardes de la salle du trône changent de place. Les 24 de l\'escalier et la zone de musique ne bougent pas.</li></ul></div></div>'
         + '<div class="grille">' + ''.join(fig(a, b, b, 1100) for a, b in (('i_hall', 'Le hall'), ('i_trone', 'La salle du trône, depuis la porte'), ('i_haut', 'Du haut d\'un pilier'), ('i_intend', 'La salle des Intendants'), ('i_tresor', 'Le Trésor'), ('i_chambre', 'La chambre secrète'))) + '</div>'
         + '<label class="choix"><input type="radio" name="Plan" value="oui"> Le plan me va</label><label class="choix"><input type="radio" name="Plan" value="à revoir"> À revoir</label></section>')
h.append('<section id="s3"><h2>3. Le trône</h2><div class="deux">')
for i, (n, nom, t) in enumerate((('lames', 'Les lames', 'Sept lames en éventail, arêtes d\'or, un joyau au centre. 7,7 blocs de haut.'), ('faille', 'La faille', 'Deux dalles fendues par une lumière rouge, la rosace de l\'Empire à hauteur de tête. 7,3 blocs de haut.'))):
    h.append(carte('Trône', 'AB'[i], nom, t, '<div class="trio">' + ''.join(fig(f'trone_{n}_{k}', f'{nom}, {l}', l, 800) for k, l in (('face', 'Face'), ('34', 'Trois quarts'), ('dos', 'Dos'))) + '</div>', i == 0))
h.append('</div></section>')
h.append('<section id="s4"><h2>4. Le classement des villes</h2><p class="chapo">Noms et chiffres d\'exemple.</p><div class="onglets" role="group" aria-label="Situation">' + ''.join(f'<button data-cas="{c}" aria-pressed="{str(c == "10_enorme").lower()}">{l}</button>' for c, l in CAS) + '</div><div class="trois">')
for k, nom, t in CLA:
    loin = ''.join(f'<div data-vue="{c}"{"" if c == "10_enorme" else " hidden"}>{fig(f"c_{k}_{c}_loin", nom + ", " + l, "Depuis l’entrée", 1400)}{fig(f"c_{k}_{c}_pres", nom + ", de près", "De près", 1200)}</div>' for c, l in CAS)
    h.append(carte('Classement', k.upper(), nom, t, loin, k == 'c'))
h.append('</div></section>')
page = f'''<!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Palais impérial, maquettes</title><style>
:root{{--f:#17141a;--c:#221d27;--t:#f4ead6;--g:#b7a994;--o:#E9B44C;--r:#8B1A2B;--l:#3a323f}}*{{box-sizing:border-box}}body{{margin:0;background:var(--f);color:var(--t);font:17px/1.5 "Segoe UI",system-ui,sans-serif}}
main{{max-width:1720px;margin:0 auto;padding:32px clamp(14px,3vw,48px) 140px}}h1{{font:600 clamp(30px,4vw,52px)/1.1 Georgia,serif;margin:0 0 6px}}h2{{font:600 clamp(24px,2.6vw,36px)/1.2 Georgia,serif;margin:72px 0 16px;padding-top:20px;border-top:3px solid var(--r)}}h3{{font-size:20px;margin:0}}p{{margin:0;max-width:75ch}}.chapo{{color:var(--g);margin-bottom:18px}}
figure{{margin:0 0 14px}}img,svg{{display:block;width:100%;height:auto;border-radius:6px;cursor:zoom-in}}figcaption{{color:var(--g);font-size:14px;margin-top:5px}}.large{{margin-bottom:22px}}.bas{{max-width:900px}}
.trois{{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,430px),1fr));gap:20px}}.deux{{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,560px),1fr));gap:20px}}.duo{{display:grid;grid-template-columns:1fr 1fr;gap:10px}}.trio{{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}}.plans,.grille{{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,380px),1fr));gap:18px}}.coupes{{display:grid;grid-template-columns:minmax(0,1.5fr) minmax(280px,1fr);gap:28px;margin:24px 0}}@media(max-width:900px){{.coupes{{grid-template-columns:1fr}}}}
article{{background:var(--c);border:1px solid var(--l);border-radius:10px;padding:18px;display:flex;flex-direction:column}}article.reco{{border:2px solid var(--o)}}article header{{display:flex;flex-wrap:wrap;gap:4px 10px;align-items:baseline;margin-bottom:14px;min-height:92px;align-content:flex-start}}header b{{color:var(--o);font:600 28px Georgia,serif}}header p{{flex-basis:100%;color:var(--g)}}header span{{white-space:nowrap}}em{{font-style:normal;font-size:13px;background:var(--o);color:#221d27;border-radius:4px;padding:2px 8px;font-weight:600}}
.choix{{display:inline-flex;align-items:center;gap:9px;margin:auto 12px 0 0;padding:11px 16px;border:1px solid var(--l);border-radius:8px;cursor:pointer;background:#2b2531;align-self:flex-start}}.choix:has(:checked){{border-color:var(--o);background:#3b2f24}}input{{accent-color:var(--o);width:18px;height:18px}}
.onglets{{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:18px;position:sticky;top:0;background:var(--f);padding:10px 0;z-index:2}}button{{font:inherit;color:var(--t);background:#2b2531;border:1px solid var(--l);border-radius:8px;padding:9px 15px;cursor:pointer}}button[aria-pressed=true]{{background:var(--r);border-color:var(--o)}}:focus-visible{{outline:3px solid var(--o);outline-offset:2px}}
table{{border-collapse:collapse;width:100%;margin-bottom:22px}}caption{{text-align:left;font-weight:600;font-size:20px;margin-bottom:6px}}td{{border-bottom:1px solid var(--l);padding:7px 0}}td+td{{text-align:right;font-variant-numeric:tabular-nums}}ul{{padding-left:20px;margin:8px 0;color:var(--g)}}li{{margin-bottom:7px}}
svg text{{fill:#fff;font:600 27px "Segoe UI",sans-serif;text-anchor:middle;paint-order:stroke;stroke:#120f15;stroke-width:7px;stroke-linejoin:round}}svg text.p{{font-size:21px;font-weight:500}}.v{{fill:none;stroke:#E9B44C;stroke-width:7;stroke-linejoin:round;stroke-linecap:round}}.v.s{{stroke-dasharray:3 14}}
#fin{{position:fixed;inset:auto 0 0 0;background:#0f0d12f2;border-top:1px solid var(--l);padding:11px clamp(14px,3vw,48px);display:flex;gap:16px;align-items:center;flex-wrap:wrap;z-index:5}}#fin output{{flex:1;min-width:200px;font-size:15px}}dialog{{border:0;padding:0;background:#000;max-width:100vw;max-height:100vh;width:100vw;height:100vh}}dialog img,dialog svg{{width:100vw;height:100vh;object-fit:contain;cursor:zoom-out;border-radius:0}}[hidden]{{display:none!important}}
</style></head><body><main><h1>Palais impérial</h1><p class="chapo">Quatre choix à faire. Rien n'est construit. Clique sur une image pour l'agrandir.</p>{''.join(h)}</main>
<div id="fin"><output>Choix : 0 sur 4</output><button id="copie">Copier mes choix</button></div><dialog aria-label="Image agrandie"></dialog><script>
const N=['Silhouette','Plan','Trône','Classement'],D=document,o=D.querySelector('output'),dl=D.querySelector('dialog');
const lu=()=>N.map(n=>[n,D.querySelector('input[name="'+n+'"]:checked')?.value]).filter(x=>x[1]);
D.addEventListener('change',()=>{{const l=lu();o.textContent=l.length?l.map(x=>x.join(' : ')).join('  ·  '):'Choix : 0 sur 4'}});
D.getElementById('copie').onclick=async e=>{{const t=lu().map(x=>x.join(' : ')).join('\\n');try{{await navigator.clipboard.writeText(t);e.target.textContent='Copié'}}catch{{o.textContent=t}}setTimeout(()=>e.target.textContent='Copier mes choix',1500)}};
D.querySelectorAll('[data-cas]').forEach(b=>b.onclick=()=>{{D.querySelectorAll('[data-cas]').forEach(x=>x.setAttribute('aria-pressed',x===b));D.querySelectorAll('[data-vue]').forEach(v=>v.hidden=v.dataset.vue!==b.dataset.cas)}});
D.querySelectorAll('figure img,figure svg').forEach(i=>i.onclick=()=>{{dl.replaceChildren(i.cloneNode(true));dl.showModal()}});dl.onclick=()=>dl.close();
</script></body></html>'''
open(S, 'w', encoding='utf8').write(page); print(round(len(page) / 1e6, 1), 'Mo')
