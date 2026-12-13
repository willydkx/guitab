"""Logo de guitab (cabecera) e icono con Archivo Black. cabecera() da el <svg> que va en index.html; icono() el SVG de 100x100 del que salen guitab.ico y assets/guitab-icono.png (cada tamaño renderizado aparte con Chrome)."""
# genera el logo de cabecera y el icono con Archivo Black (las letras de la interfaz)
XH, ASC, DESC = 0.53, 0.73, 0.21    # medidas de Archivo Black (por 1 de cuerpo)
W = {'g':.667,'u':.667,'i':.333,'t':.444,'a':.667,'b':.667}
def cabecera(F=92, P=68, E=18):
    top=(ASC-XH/2)*F+4; cuerdas=[top+E*k for k in range(6)]; alto=cuerdas[-1]+(XH/2+DESC)*F+4; ancho=6*P
    bw, bh = P-6, round(XH*F+16,1)
    s=[f'<svg role="img" aria-label="guitab" viewBox="0 0 {ancho} {alto:.0f}">']
    for y in cuerdas: s.append(f'<line x1="0" x2="{ancho}" y1="{y:.1f}" y2="{y:.1f}" stroke="#5d5a53" stroke-width="2.4"/>')
    for i,ch in enumerate('guitab'):
        cx=P/2+P*i; y=cuerdas[5-i]; base=y+XH*F/2
        s.append(f'<rect x="{cx-bw/2:.1f}" y="{y-bh/2:.2f}" width="{bw}" height="{bh}" style="fill:var(--ink,#151515)"/>')
        s.append(f'<text x="{cx:.0f}" y="{base:.1f}" font-family="\'Archivo Black\',sans-serif" font-size="{F}" text-anchor="middle" style="fill:var(--paper,#f7f6f1)">{ch}</text>')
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
