"""The app's own tokens for the Solarized canvases, worked out with the steps in PiThemeStudio.synthesize, PiTheme.toColorScheme
and PiMaterial.piMaterialSpec. Needs coloraide."""
from coloraide import Color as C
from coloraide.spaces.okhsl import Okhsl
C.register(Okhsl(), overwrite=True)
hx = lambda c: c.convert("srgb").fit(method="oklch-chroma").to_string(hex=True).upper()
def shift(c, dl, k):
    x = C(c).convert("oklch"); x["l"] = min(1, max(0, x["l"] + dl)); x["c"] *= k; return hx(x)
def mix(a, b, t): return hx(C(a).mix(b, t, space="oklab"))
def rgba(c, a): r = C(c).convert("srgb"); return "rgba(%d,%d,%d,%.3f)" % (*[round(v*255) for v in r.coords()], a)
def ensure(c, bg, least):
    # PiContrast.ensure: the smallest move in lightness, at the same hue, that reaches the contrast
    if C(c).contrast(bg) >= least: return c
    way = 1 if C(bg).luminance() < .18 else -1
    return next(x for x in (shift(c, way*i/500, 1) for i in range(1, 300)) if C(x).contrast(bg) >= least)
def canvas(dark, page, card, border_muted, text, muted, dim):
    accent = hx(C("okhsl", [224, .74, .71] if dark else [224, .76, .46]))
    for bg in (page, card): accent = ensure(accent, bg, 4.8)
    if dark:
        low, mid, high, top = card, shift(card,.028,.98), shift(card,.056,.96), shift(card,.088,.94)
    else:
        low, mid, high, top = card, shift(page,-.030,1.06), shift(page,.014,.88), shift(page,-.066,1.10)
    li, di = mix("#fff", text if dark else page, .12), mix("#0E1014", page if dark else text, .24)
    on = li if C(li).contrast(accent) >= C(di).contrast(accent) else di
    t = {"page":page,"card":low if dark else mid,"ctl":top if dark else mid,"high":high,"highest":top,"text":text,"muted":muted,"dim":dim,
         "accent":accent,"on":on,"bm":border_muted,"line":rgba(border_muted,.55),"divider":rgba(border_muted,.58 if dark else .74),
         "sel":mix(low if dark else mid, accent, .055),"selline":rgba(accent,.45),"pinbg":rgba(accent,.12),"badgebg":rgba(border_muted,.16),"badgeline":rgba(border_muted,.35)}
    light = mix("#fff", text, .22) if dark else mix("#fff", page, .30)
    ink = "#000" if dark else mix("#000", text, .35)
    # PiMaterialSpec: blur, y, alpha, contact blur, y, alpha, lift, top rim, hairline
    specs = {"card":(5,2,.22,1,.5,.14,.018,.078,.56),"raised":(12,4,.34,2,1,.19,.028,.100,.54),"floating":(20,8,.44,3,1.5,.24,.042,.125,.48)} if dark else \
            {"card":(7,2,.048,1.5,.5,.032,.018,.40,.56),"raised":(14,4,.074,2,1,.046,.028,.48,.54),"floating":(22,8,.105,3,1.5,.060,.045,.56,.48)}
    for n, (b,y,a,cb,cy,ca,lift,rim,hair) in specs.items():
        t[f"sh-{n}"] = f"0 {y}px {b}px {rgba(ink,a)},0 {cy}px {cb}px {rgba(ink,ca)},inset 0 1px 0 {rgba(light,rim)}"
        t[f"hair-{n}"] = rgba(border_muted, hair)
    t["high-top"] = mix(high, light, specs["floating"][6]); t["card-top"] = mix(t["card"], light, specs["card"][6])
    return "".join(f"--{k}:{v};" for k, v in t.items())
DARK = canvas(True,"#002B36","#073642","#1B5261","#E2ECEC","#93A9AE","#6F8A90")
LIGHT = canvas(False,"#FDF6E3","#F5EED8","#DCD3B5","#1E3238","#586E75","#6E838A")
if __name__ == "__main__": print(DARK); print(LIGHT)
