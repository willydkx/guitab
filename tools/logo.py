"""Logo de guitab (cabecera) e icono con Archivo Black. cabecera() da el <svg> que va en index.html; icono() el SVG de 100x100 del que salen guitab.ico y assets/guitab-icono.png (cada tamaño renderizado aparte con Chrome)."""
# genera el logo de cabecera y el icono con Archivo Black (las letras de la interfaz)
XH, ASC, DESC = 0.53, 0.73, 0.21    # medidas de Archivo Black (por 1 de cuerpo)
W = {'g':.667,'u':.667,'i':.333,'t':.444,'a':.667,'b':.667}
# tinta medida de Archivo Black (por 1 de cuerpo): ancho, sube, baja
G={'g':(.66,.63,.21),'u':(.66,.53,.01),'i':(.33,.73,0),'t':(.44,.69,.01),'a':(.69,.54,.01),'b':(.69,.73,.01)}
def cabecera(S=12, F=58, gap=.1, PAD=4, pegado=3):
    ws=[G[c][0]*F for c in 'guitab']; g=gap*F
    ancho=sum(ws)+g*5+2*PAD
    arriba=max(G[c][1]*F-XH*F/2-S*(5-i) for i,c in enumerate('guitab'))
    top=max(arriba,0)+4; cuerdas=[top+S*k for k in range(6)]
    alto=max(cuerdas[5-i]+XH*F/2+G[c][2]*F for i,c in enumerate('guitab'))+4
    alto=max(alto,cuerdas[-1]+4)
    """Cada letra sobre su cuerda (altura de minúscula centrada), una cuerda más arriba cada letra,
    con el hueco de una palabra normal; detrás, un recorte justo a su tinta tapa las cuerdas que cruza."""
    s=[f'<svg role="img" aria-label="guitab" viewBox="0 0 {ancho:.0f} {alto:.0f}">']
    for y in cuerdas: s.append(f'<line x1="0" x2="{ancho:.0f}" y1="{y:.1f}" y2="{y:.1f}" stroke="#5d5a53" stroke-width="2"/>')
    x=PAD
    for i,ch in enumerate('guitab'):
        w,up,dn=G[ch]; w=ws[i]; cx=x+w/2; y=cuerdas[5-i]; base=y+XH*F/2
        t=base-up*F-pegado; b=base+dn*F+pegado
        s.append(f'<rect x="{x-pegado:.1f}" y="{t:.1f}" width="{w+2*pegado:.1f}" height="{b-t:.1f}" style="fill:var(--ink,#151515)"/>')
        s.append(f'<text x="{cx:.1f}" y="{base:.1f}" font-family="\'Archivo Black\',sans-serif" font-size="{F}" text-anchor="middle" style="fill:var(--paper,#f7f6f1)">{ch}</text>')
        x+=w+g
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
