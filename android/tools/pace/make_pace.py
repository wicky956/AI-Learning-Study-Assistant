"""Draws the parts of Pace, the hare, and saves them as pictures for the app.

Usage: python3 make_pace.py   (needs Pillow and Playwright for Node with Chromium)
Writes res/drawable-nodpi/pace_*.webp and prints the table for PaceArt.kt. One unit is one pixel; (0, 0) is the middle of the head.
"""
import json, os, subprocess, tempfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../app/src/main/res/drawable-nodpi')
O = '#FF6A2B'
FUR, SH = '#C9D4FF', '#5F6FD6'
PAD, PAD_SH = '#FF9FB4', '#E0607F'
DEFS='''<defs>
<filter id="plush" filterUnits="userSpaceOnUse" x="-330" y="-430" width="660" height="900" color-interpolation-filters="sRGB">
 <feTurbulence type="fractalNoise" baseFrequency=".075" numOctaves="2" seed="4" result="n"/>
 <feDisplacementMap in="SourceGraphic" in2="n" scale="3.4" xChannelSelector="R" yChannelSelector="G" result="s"/>
 <feTurbulence type="fractalNoise" baseFrequency=".28 .12" numOctaves="3" seed="8" result="f"/>
 <feColorMatrix in="f" type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0 1.5 0 0 -.62" result="fw"/>
 <feComposite in="fw" in2="s" operator="in" result="tex"/>
 <feColorMatrix in="s" type="matrix" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 -1 1" result="inv"/>
 <feOffset in="inv" dx="-13" dy="-19" result="o1"/><feGaussianBlur in="o1" stdDeviation="17" result="b1"/>
 <feFlood flood-color="var(--sh)" flood-opacity=".62"/><feComposite in2="b1" operator="in"/><feComposite in2="s" operator="in" result="dark"/>
 <feOffset in="inv" dx="9" dy="12" result="o2"/><feGaussianBlur in="o2" stdDeviation="9" result="b2"/>
 <feFlood flood-color="#fff" flood-opacity=".75"/><feComposite in2="b2" operator="in"/><feComposite in2="s" operator="in" result="light"/>
 <feComponentTransfer in="tex" result="tex2"><feFuncA type="linear" slope=".32"/></feComponentTransfer>
 <feMerge><feMergeNode in="s"/><feMergeNode in="dark"/><feMergeNode in="light"/><feMergeNode in="tex2"/></feMerge>
</filter>
<filter id="sm" filterUnits="userSpaceOnUse" x="-330" y="-430" width="660" height="900" color-interpolation-filters="sRGB">
 <feColorMatrix in="SourceGraphic" type="matrix" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 -1 1" result="inv"/>
 <feOffset in="inv" dx="-5" dy="-7"/><feGaussianBlur stdDeviation="6" result="b1"/>
 <feFlood flood-color="var(--sh)" flood-opacity=".55"/><feComposite in2="b1" operator="in"/><feComposite in2="SourceGraphic" operator="in" result="dark"/>
 <feOffset in="inv" dx="4" dy="5"/><feGaussianBlur stdDeviation="4" result="b2"/>
 <feFlood flood-color="#fff" flood-opacity=".7"/><feComposite in2="b2" operator="in"/><feComposite in2="SourceGraphic" operator="in" result="light"/>
 <feMerge><feMergeNode in="SourceGraphic"/><feMergeNode in="dark"/><feMergeNode in="light"/></feMerge>
</filter>
<filter id="blur" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="12"/></filter>
<filter id="blur5" x="-60%" y="-60%" width="220%" height="220%"><feGaussianBlur stdDeviation="5"/></filter>
<radialGradient id="eye" cx=".5" cy=".86" r=".85"><stop offset="0" stop-color="#B4683A"/><stop offset=".38" stop-color="#5A2E22"/><stop offset=".72" stop-color="#22121C"/><stop offset="1" stop-color="#140A14"/></radialGradient>
<radialGradient id="blush"><stop offset="0" stop-color="#FF6F8E" stop-opacity=".75"/><stop offset="1" stop-color="#FF6F8E" stop-opacity="0"/></radialGradient>
<linearGradient id="cov" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FF8A4A"/><stop offset="1" stop-color="#EE4A12"/></linearGradient>
<linearGradient id="cov2" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#F4591F"/><stop offset="1" stop-color="#CF3907"/></linearGradient>
</defs>'''
def E(x,y,a,b,f,filt='plush',rot=0,sh=None,extra=''):
    t=f' transform="rotate({rot} {x} {y})"' if rot else ''
    s=f' style="--sh:{sh}"' if sh else ''
    fl=f' filter="url(#{filt})"' if filt else ''
    return f'<g{s}{fl}><ellipse cx="{x}" cy="{y}" rx="{a}" ry="{b}" fill="{f}"{t} {extra}/></g>'
def P(d,f,filt='plush',sh=None,tr='',extra=''):
    s=f' style="--sh:{sh}"' if sh else ''; fl=f' filter="url(#{filt})"' if filt else ''
    return f'<g{s}{fl}><path d="{d}" fill="{f}" transform="{tr}" {extra}/></g>'
def eyes(x,y,w,h,mode,gaze=(0,0),lid=0):
    if lid>.8 and mode!='happy': return ''.join(f'<path d="M{s*x-w*.95},{y+6}Q{s*x},{y+h*.75} {s*x+w*.95},{y+6}" fill="none" stroke="#22121C" stroke-width="12" stroke-linecap="round"/>' for s in(-1,1))
    y+=h*lid*.5; h*=1-lid*.75
    r=''
    for s in(-1,1):
        cx=s*x+gaze[0]; cy=y+gaze[1]
        if mode=='happy':
            r+=f'<path d="M{s*x-w*.95},{y+h*.25}Q{s*x},{y-h*.95} {s*x+w*.95},{y+h*.25}" fill="none" stroke="#22121C" stroke-width="13" stroke-linecap="round"/>'; continue
        r+=f'<ellipse cx="{cx}" cy="{cy}" rx="{w}" ry="{h}" fill="url(#eye)"/>'
        r+=f'<ellipse cx="{cx}" cy="{cy+h*.52}" rx="{w*.62}" ry="{h*.32}" fill="#FFB36B" opacity=".35" filter="url(#blur5)"/>'
        r+=f'<ellipse cx="{cx-w*.3}" cy="{cy-h*.4}" rx="{w*.37}" ry="{h*.34}" fill="#fff"/><circle cx="{cx+w*.4}" cy="{cy+h*.34}" r="{w*.17}" fill="#fff" opacity=".95"/><circle cx="{cx+w*.38}" cy="{cy-h*.5}" r="{w*.09}" fill="#fff" opacity=".8"/>'
    return r
def mouth(y,k,w=20):
    r=''
    if k: r+=f'<path d="M{-w*1.05},{y+2}Q0,{y+13} {w*1.05},{y+2}C{w},{y+42*k} {-w},{y+42*k} {-w*1.05},{y+2}z" fill="#8E1F38"/><path d="M{-w*.62},{y+27*k}Q0,{y+13*k} {w*.62},{y+27*k}Q0,{y+40*k} {-w*.62},{y+27*k}z" fill="#FF7F95"/>'
    r+=f'<path d="M{-w*1.3},{y}Q{-w*1.1},{y+12} {-w*.55},{y+11}Q{-w*.05},{y+9} 0,{y-2}Q{w*.05},{y+9} {w*.55},{y+11}Q{w*1.1},{y+12} {w*1.3},{y}" fill="none" stroke="#3A1C28" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/>'
    return r
def nose(y,w=15,c='#F2718A'):
    return f'<g filter="url(#sm)" style="--sh:#A8304E"><path d="M{-w},{y-6}Q0,{y-15} {w},{y-6}Q{w},{y+3} 0,{y+11}Q{-w},{y+3} {-w},{y-6}z" fill="{c}"/></g><ellipse cx="-4" cy="{y-6}" rx="5" ry="2.6" fill="#fff" opacity=".8"/>'
def cheeks(x,y): return ''.join(f'<ellipse cx="{s*x}" cy="{y}" rx="40" ry="29" fill="url(#blush)"/>' for s in(-1,1))
def book(y,emblem,page=None):
    pg=''
    for s in(-1,1):
        pg+=f'<path d="M0,{y-34}Q{s*62},{y-72} {s*128},{y-52}L{s*128},{y+70}L0,{y+80}z" fill="#E9D3B4"/><path d="M0,{y-28}Q{s*60},{y-64} {s*121},{y-46}L{s*121},{y+60}L0,{y+70}z" fill="#FFFBF1"/><path d="M0,{y-22}Q{s*58},{y-57} {s*115},{y-40}" stroke="#EAD9BE" stroke-width="3" fill="none"/>'
    if page is not None:
        import math
        x=math.cos(page*math.pi)*119; u=math.sin(page*math.pi)*62
        pg+=f'<path d="M0,{y-28}Q{x*.45},{y-52-u} {x},{y-46-u}L{x},{y+40-u}L0,{y+66}z" fill="#fff" stroke="#E4CFAE" stroke-width="3" stroke-linejoin="round"/>'
    return pg+f'''<g filter="url(#sm)" style="--sh:#8A1F00"><path d="M0,{y-10}Q-66,{y-46} -128,{y-30}Q-138,{y-28} -138,{y-18}L-138,{y+74}Q-138,{y+86} -126,{y+84}Q-62,{y+72} 0,{y+98}z" fill="url(#cov)"/><path d="M0,{y-10}Q66,{y-46} 128,{y-30}Q138,{y-28} 138,{y-18}L138,{y+74}Q138,{y+86} 126,{y+84}Q62,{y+72} 0,{y+98}z" fill="url(#cov2)"/></g>
<path d="M0,{y-8}L0,{y+96}" stroke="#A82C02" stroke-width="7" stroke-linecap="round"/>
<path d="M-116,{y-12}Q-62,{y-26} -18,{y-2}M-116,{y+64}Q-62,{y+54} -18,{y+76}M116,{y-12}Q62,{y-26} 18,{y-2}M116,{y+64}Q62,{y+54} 18,{y+76}" stroke="#FFD08A" stroke-width="3.5" fill="none" stroke-linecap="round" opacity=".85"/>
<g transform="translate(66 {y+26}) skewY(-7)">{emblem}</g>'''
STAR='<path d="M0,-24L7,-8L24,-6L11,5L15,22L0,13L-15,22L-11,5L-24,-6L-7,-8z" fill="#FFD166" stroke="#FFD166" stroke-width="5" stroke-linejoin="round"/>'
def shadow(y): return f'<ellipse cx="0" cy="{y}" rx="190" ry="24" fill="#3A1C10" opacity=".26" filter="url(#blur)"/>'
def soft(x,y,a,b,c,o): return f'<ellipse cx="{x}" cy="{y}" rx="{a}" ry="{b}" fill="{c}" opacity="{o}" filter="url(#blur)"/>'
import re
def tint(k,body):
    d=DEFS; new=''
    out=body
    for c in sorted(set(re.findall(r'--sh:(#\w+)',body))):
        for f in('plush','sm'):
            m=re.search(r'<filter id="%s".*?</filter>'%f,DEFS,re.S).group(0)
            new+=m.replace('id="%s"'%f,'id="%s%s%s"'%(f,c[1:],k)).replace('var(--sh)',c)
    def fix(m):
        t=m.group(0); c=re.search(r'--sh:(#\w+)',t); f=re.search(r'url\(#(plush|sm)\)',t)
        if not c or not f: return t
        return t.replace(f'url(#{f.group(1)})',f'url(#{f.group(1)}{c.group(1)[1:]}{k})')
    out=re.sub(r'<g [^>]*>',fix,out)
    return d.replace('</defs>',new+'</defs>')+out


def ear(s):
    t = f'translate({s*92} -120) rotate({s*13}) scale({s} 1)'
    return P('M-44,20C-62,-90 -46,-214 4,-222C52,-216 62,-90 42,20z', FUR, sh=SH, tr=t) + P('M-23,10C-34,-80 -24,-176 3,-184C30,-176 36,-80 22,10z', '#FFB0C1', 'sm', sh=PAD_SH, tr=t)

def sole(s):
    r = E(s*104, 322, 58, 60, FUR, rot=s*12, sh=SH) + E(s*106, 334, 27, 23, PAD, 'sm', sh=PAD_SH)
    return r + ''.join(E(s*106+dx, 324+dy, 9.5, 10.5, PAD, 'sm', sh=PAD_SH) for dx, dy in ((-27, -6), (0, -19), (27, -6)))

BODY = E(0, 240, 142, 128, FUR, sh=SH) + E(0, 272, 92, 88, '#FFF8EE', sh='#E3C4A5') + '<clipPath id="bd"><ellipse cx="0" cy="240" rx="136" ry="124"/></clipPath><g clip-path="url(#bd)">' + soft(0, 158, 120, 26, '#1D1440', .34) + '</g>'
HEAD = (P('M0,-172C122,-172 206,-104 208,-2C210,104 120,166 0,166C-120,166 -210,104 -208,-2C-206,-104 -122,-172 0,-172z', FUR, sh=SH)
    + E(0, 84, 92, 66, '#FFFAF2', sh='#E9C9B4')
    + P('M-26,-160Q-48,-206 -14,-212Q-14,-190 0,-186Q4,-222 40,-212Q22,-194 28,-160z', FUR, sh=SH)
    + '<clipPath id="hb"><path d="M0,-174C120,-174 203,-104 205,-2C207,104 118,164 0,164C-118,164 -207,104 -205,-2C-203,-104 -120,-174 0,-174z"/></clipPath><g clip-path="url(#hb)"><g filter="url(#sm)" style="--sh:#9C2A00">'
    + f'<path d="M-230,-62Q0,-196 230,-62L230,-104Q0,-240 -230,-104z" fill="{O}"/></g><path d="M-230,-83Q0,-218 230,-83" stroke="#FFE6D2" stroke-width="8" fill="none"/></g>'
    + cheeks(142, 82) + nose(62))
pages, cover = book(240, STAR).split('<g filter', 1)
PAW = E(0, 0, 37, 41, FUR, sh=SH)
w, h = 38, 46
EYE = eyes(0, 0, w, h, 'open')
EYE = EYE[:len(EYE) // 2]  # Both eyes are the same picture.
PARTS = {
    'tail': E(128, 300, 42, 40, '#FFF7EC', sh='#D9B79A'),
    'ear_left': ear(-1), 'ear_right': ear(1), 'body': BODY,
    'sole_left': sole(-1), 'sole_right': sole(1),
    'foot': E(0, 0, 62, 38, FUR, sh=SH),
    # Hangs down from the shoulder at (0, 0).
    'arm': f'<g style="--sh:{SH}" filter="url(#plush)"><path d="M0,0Q12,70 0,139" stroke="{FUR}" stroke-width="62" stroke-linecap="round" fill="none"/></g>' + E(0, 145, 38, 38, FUR, sh=SH),
    'paw': PAW, 'head': HEAD,
    'eye': EYE,
    'pages': pages, 'cover': '<g filter' + cover,
}

def svg(body, k, view='-480 -480 960 960'):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}">{tint(k, body)}</svg>'

if __name__ == '__main__':
    t = tempfile.mkdtemp()
    for k, v in PARTS.items(): open(f'{t}/{k}.svg', 'w').write(svg(v, k))
    whole = ''.join(PARTS[k] for k in ('ear_left', 'ear_right', 'body', 'head')) + eyes(94, 20, 38, 46, 'open') + mouth(78, .8)
    open(f'{t}/icon.svg', 'w').write(svg(whole, 'icon', '-480 -550 960 960'))
    js = """const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();const p=await b.newPage({viewport:{width:960,height:960}});
for(const k of %s){await p.setContent('<body style="margin:0">'+require('fs').readFileSync('%s/'+k+'.svg','utf8'));await p.screenshot({path:'%s/'+k+'.png',omitBackground:true})}await b.close()})()""" % (json.dumps([*PARTS, 'icon']), t, t)
    subprocess.run(['node', '-e', js], check=True)
    os.makedirs(OUT, exist_ok=True)
    for k in PARTS:
        im = Image.open(f'{t}/{k}.png').convert('RGBA'); box = im.getchannel('A').point(lambda a: 255 if a > 3 else 0).getbbox()
        im.crop(box).save(f'{OUT}/pace_{k}.webp', quality=90, method=6)
        print(f'    {k.upper()}(R.drawable.pace_{k}, {box[0]-480}, {box[1]-480}),')
    Image.open(f'{t}/icon.png').resize((432, 432), Image.LANCZOS).save(f'{OUT}/ic_pace.webp', quality=92, method=6)
