"""Logo de guitab (cabecera) e icono con Archivo Black. cabecera() da el <svg> que va en index.html; icono() el SVG de 100x100 del que salen guitab.ico y assets/guitab-icono.png (cada tamaño renderizado aparte con Chrome)."""
# genera el logo de cabecera y el icono con Archivo Black (las letras de la interfaz)
XH, ASC, DESC = 0.53, 0.73, 0.21    # medidas de Archivo Black (por 1 de cuerpo)
W = {'g':.667,'u':.667,'i':.333,'t':.444,'a':.667,'b':.667}
# tinta medida de Archivo Black (por 1 de cuerpo): avance, borde izq., borde der., sube, baja
INK={'g':(.667,0,.656,.641,.219),'u':(.667,.047,.609,.531,.016),'i':(.333,.063,.266,.734,0),
     't':(.444,.016,.422,.688,.016),'a':(.667,.031,.672,.547,.016),'b':(.667,.063,.641,.734,.016)}
I_PUNTO=(.590,.725)   # el punto de la i, de abajo arriba; el palo llega a .527

def cabecera(S=12, F=40, gap=.13, aire=3.5, punto=.11):
    """Cada letra sobre su cuerda (altura de minúscula centrada) y una cuerda más arriba cada letra.
    Las letras van separadas por su tinta (el mismo hueco entre todas). Cada una tiene detrás un recorte
    de su alto que llega hasta la mitad del hueco con la vecina: las cuerdas se cortan limpias, sin astillas.
    La i se dibuja sin punto (ı) y con el punto aparte, más separado que en la fuente, para que no parezca una l
    al tamaño de la cabecera."""
    L='guitab'; g=gap*F
    xs=[]; x=0
    for c in L:
        adv,l,r,_,_=INK[c]; xs.append(x-l*F); x+= (r-l)*F+g      # origen del glifo para que su tinta empiece en x
    fin=x-g
    def subida(i,c): return (I_PUNTO[1]+punto-.063 if c=='i' else INK[c][3])*F
    top=max(subida(i,c)-XH*F/2-S*(5-i) for i,c in enumerate(L))+aire+1
    cuerdas=[top+S*k for k in range(6)]
    alto=max(cuerdas[5-i]+XH*F/2+INK[c][4]*F for i,c in enumerate(L))+aire+1
    s=[f'<svg role="img" aria-label="guitab" viewBox="0 0 {fin:.1f} {alto:.1f}">']
    for y in cuerdas: s.append(f'<line x1="0" x2="{fin:.1f}" y1="{y:.1f}" y2="{y:.1f}" stroke="#5d5a53" stroke-width="2"/>')
    for i,c in enumerate(L):
        adv,l,r,up,dn=INK[c]; ox=xs[i]; y=cuerdas[5-i]; base=y+XH*F/2
        izq=ox+l*F-(g/2 if i else 0); der=ox+r*F+(g/2 if i<5 else 0)
        t=base-subida(i,c)-aire; b=base+dn*F+aire
        s.append('<g>')
        s.append(f'<rect x="{izq:.1f}" y="{t:.1f}" width="{der-izq:.1f}" height="{b-t:.1f}" style="fill:var(--ink,#151515)"/>')
        if c=='i':
            s.append(f'<g style="fill:var(--paper,#f7f6f1)"><text x="{ox:.1f}" y="{base:.1f}" font-family="\'Archivo Black\',sans-serif" font-size="{F}">\u0131</text>'
                     f'<rect x="{ox+l*F:.1f}" y="{base-(I_PUNTO[1]+punto-.063)*F:.1f}" width="{(r-l)*F:.1f}" height="{(I_PUNTO[1]-I_PUNTO[0])*F:.1f}"/></g>')
        else:
            s.append(f'<text x="{ox:.1f}" y="{base:.1f}" font-family="\'Archivo Black\',sans-serif" font-size="{F}" style="fill:var(--paper,#f7f6f1)">{c}</text>')
        s.append('</g>')
    s.append('</svg>'); return ''.join(s)

def icono(F=54, fuente_css=''):
    linea=94-.475*F; paso=(linea-14)/5
    s=[f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">{fuente_css}<rect width="100" height="100" rx="14" fill="#151412"/>']
    for k in range(6):
        y=14+paso*k; s.append(f'<line x1="8" x2="92" y1="{y:.2f}" y2="{y:.2f}" stroke="#6b675f" stroke-width="2.2"/>')
    cx=50; base=linea+XH*F/2; top=linea-(.63-XH/2)*F
    s.append(f'<rect x="{cx-.333*F-5:.2f}" y="{top-3.5:.2f}" width="{.667*F+10:.2f}" height="{linea-top+10:.2f}" fill="#151412"/>')
    s.append(f'<text x="{cx}" y="{base:.2f}" font-family="Archivo Black" font-size="{F}" text-anchor="middle" fill="#f6f4ee">g</text></svg>')
    return ''.join(s)
