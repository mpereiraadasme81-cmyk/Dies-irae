from PIL import Image
import math, random
random.seed(11)
N=32
OUT="src/main/resources/assets/diesirae/textures/tmp"
def H(h): return tuple(int(h[i:i+2],16) for i in (0,2,4))
def ramp(cols,t):
    t=max(0.0,min(0.999,t)); return cols[int(t*len(cols))]
class Cv:
    def __init__(s): s.im=Image.new("RGBA",(N,N),(0,0,0,0)); s.p=s.im.load(); s.mask=[[0]*N for _ in range(N)]
    def put(s,x,y,c,tag=1):
        if 0<=x<N and 0<=y<N: s.p[x,y]=c+(255,) if len(c)==3 else c; s.mask[y][x]=tag
    def get(s,x,y): return s.p[x,y]
    def outline(s,col,skip=None):
        base=[[s.p[x,y][3] for x in range(N)] for y in range(N)]
        for y in range(N):
            for x in range(N):
                if base[y][x]: continue
                for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)):
                    X,Y=x+dx,y+dy
                    if 0<=X<N and 0<=Y<N and base[Y][X] and not (skip and skip(X,Y)):
                        c=s.p[X,Y]; s.p[x,y]=(int(c[0]*.35),int(c[1]*.35),int(c[2]*.35),255) if col is None else col+(255,); break
    def save(s,n): s.im.save(f"{OUT}/{n}.png")
def noise(a=0.06): return 1+random.uniform(-a,a)
def mul(c,f): return tuple(max(0,min(255,int(v*f))) for v in c[:3])

# ================= C4 (estilo ARK) =================
def c4():
    cv=Cv()
    putty=[H('6e6650'),H('8b8266'),H('a59c7d'),H('bdb495'),H('d3cbaf'),H('e8e2cc')]
    tape=[H('141416'),H('222225'),H('34353a'),H('4c4e54'),H('6c6f76')]
    metal=[H('121316'),H('24262b'),H('383b42'),H('50545c'),H('6e737c'),H('9aa0a8')]
    # caja 3/4: frente x2..27 y15..29, cara superior y10..14 desplazada +3 a la derecha, lateral x28..30
    for y in range(9,30):
        for x in range(1,32):
            front = 2<=x<=26 and 15<=y<=29
            top = 10<=y<=14 and (2+(14-y)*1)<=x<=(26+(14-y)*1) and not front
            side = 27<=x<=30 and (15-(x-27))<=y<=(29-(x-27)) and not front and not top
            if not(front or top or side): continue
            seam_x = 14 if front else None
            if front:
                t=0.62 - (y-15)*0.025 + (0.12 if x in(2,15) else 0) + (0.10 if y==15 else 0)
                if x in(13,14): t-=0.35 if x==14 else 0.1
            elif top: t=0.92 - (14-y)*0.02 + (0.05 if (x+y)%5==0 else 0)
            else: t=0.30 - (y-15)*0.01
            c=mul(ramp(putty,t),noise(0.04))
            cv.put(x,y,c)
            # punteado tipo arcilla
            if random.random()<0.06: cv.put(x,y,mul(c,0.88))
    # cinta: banda horizontal en el frente y22..24, y vertical por arriba/lateral
    for x in range(2,27):
        for y,t in ((21,0.75),(22,0.45),(23,0.25),(24,0.1)): cv.put(x,y,ramp(tape,t))
    for x in range(27,31):
        yy=21-(x-27)
        for k,t in enumerate((0.35,0.2,0.12,0.05)): cv.put(x,yy+k,ramp(tape,t))
    # receptor sobre la cara de arriba
    for y in range(4,14):
        for x in range(10,21):
            if (x in(10,20)) and y in(4,13): continue
            t=0.55
            if y==4 or x==10: t=0.85
            if x==20 or y==13: t=0.2
            if 6<=y<=9 and 12<=x<=18: t=0.08  # pantalla
            cv.put(x,y,mul(ramp(metal,t),noise(0.03)))
    # pantalla con digitos verdes y LED rojo con brillo
    for x in (12,13,15,16,17,18):
        if x!=14: cv.put(x,7,H('3cff6a'))
    for x in (12,13,15,16,17,18): cv.put(x,8,H('1d7a33'))
    cv.put(14,7,H('1d7a33'))
    cv.put(19,11,H('ff3b3b')); cv.put(18,11,H('a01010')); cv.put(19,12,H('a01010')); cv.put(19,10,H('ffc0c0'))
    for x in (12,14,16): cv.put(x,11,H('2a2c31')); cv.put(x,12,H('6e737c'))
    # antena
    for i in range(6):
        cv.put(19+ (i>2), 3-i if i<4 else 0, H('b9bec6') if i%2==0 else H('7d828a'))
    cv.put(20,0,H('ff4a4a'))
    # cables: rojo y azul que bajan de la caja al frente
    def cable(pts,c1,c2):
        for i in range(len(pts)-1):
            (x0,y0),(x1,y1)=pts[i],pts[i+1]
            steps=max(abs(x1-x0),abs(y1-y0))*2+1
            for k in range(steps+1):
                x=round(x0+(x1-x0)*k/steps); y=round(y0+(y1-y0)*k/steps)
                cv.put(x,y,c1); cv.put(x+1,y,c2)
    cable([(10,11),(7,13),(6,16),(6,20)],H('e0453a'),H('8a1f18'))
    cable([(20,10),(23,12),(23,16),(22,20)],H('4a7df0'),H('1f3c8f'))
    # etiqueta "C4" estarcida en negro en el frente derecho
    C4=["111.1.1","1...1.1","1...111","1.....1","111...1"]
    for j,row in enumerate(C4):
        for i,ch in enumerate(row):
            if ch in'01': cv.put(17+i,16+j,H('3a352a') if ch=='1' else H('3a352a'))
    cv.outline(None)
    cv.save("carga_c4")

# ================= Mando de C4 =================
def mando():
    cv=Cv()
    body=[H('121316'),H('1f2125'),H('2e3036'),H('40434a'),H('575b63'),H('7a7f88'),H('a3a8b0')]
    x0,x1,y0,y1=7,24,9,31
    for y in range(y0,y1+1):
        for x in range(x0,x1+1):
            # esquinas redondeadas
            if (x,y) in ((x0,y0),(x1,y0),(x0,y1),(x1,y1)): continue
            t=0.45
            if x<=x0+1: t=0.75 if x==x0+1 else 0.6
            if x>=x1-1: t=0.2
            if y<=y0+1: t=0.85
            if y>=y1-1: t=0.15
            cv.put(x,y,mul(ramp(body,t),noise(0.03)))
    # boton rojo en domo con anillo metalico
    cx,cy=15.5,15.5
    for y in range(10,22):
        for x in range(9,23):
            r=math.hypot(x-cx,(y-cy)*1.1)
            if r<=5.6:
                nx,ny=(x-cx)/5.6,(y-cy)/5.6; nz=math.sqrt(max(0,1-nx*nx-ny*ny))
                l=max(0,-0.5*nx-0.6*ny+0.62*nz)
                red=[H('5c0808'),H('8c1010'),H('c41c1c'),H('ec3434'),H('ff6a6a'),H('ffc8c8')]
                cv.put(x,y,ramp(red,0.15+l*0.85))
            elif r<=6.8:
                cv.put(x,y,ramp([H('3a3c42'),H('6e737c'),H('a3a8b0'),H('d9dde2')],0.5+0.5*(-(x-cx)-(y-cy))/9))
    cv.put(13,13,H('ffffff')); cv.put(14,12,H('ffe6e6'))
    # LED verde con brillo
    for (x,y,c) in ((21,23,'3cff6a'),(20,23,'1f9a3c'),(21,24,'1f9a3c'),(22,23,'1f9a3c'),(21,22,'baffc8')): cv.put(x,y,H(c))
    # franja de peligro diagonal
    for y in range(25,28):
        for x in range(9,23):
            cv.put(x,y,H('f2c014') if ((x+y)//2)%2==0 else H('1a1a1a'))
    # ranuras de agarre
    for y in (29,):
        for x in range(10,22): cv.put(x,y,H('121316'))
    for x in range(10,22): cv.put(x,30,H('40434a'))
    # rejilla de altavoz
    for x in range(10,18,2): cv.put(x,23,H('121316'))
    # antena con segmentos y punta roja
    pts=[(22,9),(23,8),(24,7),(25,6),(26,5),(27,4),(28,3)]
    for i,(x,y) in enumerate(pts):
        cv.put(x,y,H('c9ced6') if i%2==0 else H('7a7f88')); cv.put(x,y+1,H('4a4e55'))
    for (x,y,c) in ((29,1,'ff5a5a'),(30,1,'c41c1c'),(29,2,'c41c1c'),(30,2,'8c1010'),(28,2,'ffb0b0')): cv.put(x,y,H(c))
    cv.outline(None)
    cv.save("mando_c4")

# ================= Carga de polvora (saco) =================
def polvora():
    cv=Cv()
    burlap=[H('4a2e17'),H('64401f'),H('7d5329'),H('976836'),H('b07f47'),H('c9985c'),H('dfb27a')]
    cx=15.5
    def radio(y):
        if y<12: return 0
        if y<15: return 3.5+(y-12)*0.6
        t=(y-15)/15.0
        return 5.3+9.0*math.sin(min(1,t*1.25)*math.pi/2)*(1-max(0,t-0.85)*3)
    for y in range(12,31):
        r=radio(y)
        for x in range(32):
            dx=(x-cx)
            if abs(dx)>r: continue
            nx=dx/max(r,1); ny=(y-22)/10
            nz=math.sqrt(max(0.0,1-nx*nx*0.9))
            l=max(0,-0.55*nx-0.35*ny+0.75*nz)
            weave=0.05 if (x%2==0)^(y%2==0) else -0.05
            fold=0.08*math.sin(x*0.9+y*0.15) if y<18 else 0
            cv.put(x,y,ramp(burlap,0.12+l*0.8+weave+fold))
    # costura
    for y in range(19,29,2): cv.put(21,y,H('e8d7a8'))
    # cuerda en el cuello
    rope=[H('6b5732'),H('9c8550'),H('c9b27a'),H('ecdcb0')]
    for y in (12,13,14):
        r=radio(14)+1
        for x in range(int(cx-r),int(cx+r)+1):
            cv.put(x,y,ramp(rope,0.35+0.5*(((x+y*2)%4)/3)))
    # nudo y lazo
    for (x,y) in ((18,11),(19,10),(20,10),(21,11),(20,12),(17,12)): cv.put(x,y,H('c9b27a'))
    cv.put(19,11,H('6b5732'))
    # boca del saco arrugada
    for x in range(12,20): cv.put(x,11,ramp(burlap,0.55 if x%2 else 0.35))
    for x in range(13,19,2): cv.put(x,10,ramp(burlap,0.45))
    # mecha curva con chispa
    fuse=[(15,10),(15,9),(15,8),(16,7),(17,6),(18,5),(19,5),(20,4),(21,3)]
    for i,(x,y) in enumerate(fuse): cv.put(x,y,H('2a2a2a') if i%2 else H('4c4c4c'))
    for (x,y,c) in ((22,2,'fff6b0'),(23,1,'ffc23a'),(21,1,'ffc23a'),(23,3,'ff7a1c'),(24,2,'ff7a1c'),(22,0,'ff7a1c'),(25,0,'ffe08a'),(20,2,'ff9a3a')): cv.put(x,y,H(c))
    # etiqueta de polvora (calavera simple)
    cv.outline(None, skip=lambda X,Y: Y<=3 and X>=20)
    cv.save("carga_polvora")

# ================= Cohete de asedio (diagonal) =================
def cohete():
    cv=Cv()
    red=[H('5e0f0b'),H('8e1d17'),H('b72a22'),H('d6392f'),H('f0574b'),H('ff9a8c')]
    metal=[H('3a3d42'),H('5d6168'),H('878c94'),H('b3b8bf'),H('dfe3e8'),H('ffffff')]
    white=[H('8f887c'),H('b8b0a2'),H('dcd5c8'),H('f6f2ea')]
    fin=[H('1b1c1f'),H('2d2f33'),H('454850'),H('6a6f77')]
    ax=(1/math.sqrt(2),-1/math.sqrt(2))  # hacia arriba-derecha
    pv=(1/math.sqrt(2),1/math.sqrt(2))   # perpendicular (abajo-derecha)
    c0=(15.5,15.5)
    for y in range(N):
        for x in range(N):
            dx,dy=x-c0[0],y-c0[1]
            u=dx*ax[0]+dy*ax[1]; v=dx*pv[0]+dy*pv[1]
            col=None
            R=2.6
            if 9.5<=u<=17:  # punta conica
                rr=R*(1-(u-9.5)/7.8)
                if abs(v)<=rr+0.2:
                    l=0.5-0.45*(v/max(rr,0.6)); col=ramp(metal,l)
            elif -12<=u<9.5:
                if abs(v)<=R:
                    l=0.55-0.42*(v/R)
                    if 4<=u<6.2: col=ramp(white,l)
                    elif -1.2<=u<0.2: col=ramp(white,l-0.1)
                    else: col=ramp(red,l)
                    if abs(v+1.3)<0.45 and 0<u<9: col=ramp(red,0.95)  # brillo largo
                # aletas
                if -12<=u<=-6 and R<abs(v)<=R+3.2*((-6-u)/6+0.25) and abs(v)<=R+3.2:
                    col=ramp(fin,0.75 if v<0 else 0.3)
            elif -14<=u<-12 and abs(v)<=R-0.6:
                col=ramp(metal,0.25-0.2*(v/R))
            elif -20<=u<-14 and abs(v)<=(R-0.6)*(1-(-14-u)/7):
                t=(-14-u)/6
                col=ramp([H('fff6c0'),H('ffd94a'),H('ff9a2a'),H('e8521a'),H('a8300c')],t+abs(v)*0.12)
            if col: cv.put(x,y,col)
    cv.outline(None, skip=lambda X,Y: ((X-15.5)*ax[0]+(Y-15.5)*ax[1])<-14)
    cv.save("cohete_asedio")

# ================= Nucleo de base (bloque) =================
def nucleo(tipo):
    cv=Cv()
    for y in range(N):
        for x in range(N):
            n=noise(0.05)
            if x in(0,31) or y in(0,31): c=H('141518')
            elif x in(1,2) or y in(1,2): c=mul(H('868b94'),n)
            elif x in(29,30) or y in(29,30): c=mul(H('2f3237'),n)
            elif x in(3,) or y in(3,): c=mul(H('6b7079'),n)
            elif x in(28,) or y in(28,): c=mul(H('3a3d43'),n)
            else:
                c=mul(H('52565e'),n)
                if (x*7+y*3)%23==0: c=mul(c,0.85)
                if x in(15,16) and tipo!='lado': c=mul(c,0.8)
            cv.put(x,y,c)
    def remache(x,y):
        cv.put(x,y,H('d6dbe2')); cv.put(x+1,y,H('9aa0a8')); cv.put(x,y+1,H('9aa0a8')); cv.put(x+1,y+1,H('3a3d43'))
    for (x,y) in ((5,5),(25,5),(5,25),(25,25)): remache(x,y)
    cx,cy=15.5,15.5
    if tipo=='lado':
        for y in range(8,24):
            for x in range(8,24):
                r=math.hypot(x-cx,y-cy)
                if x in(8,23) or y in(8,23): c=H('15161a')
                elif x==9 or y==9: c=H('2a2c31')
                elif r<2.2: c=H('fff0d0')
                elif r<3.6: c=H('ffb070')
                elif r<4.8: c=H('ff5a2a')
                elif r<6.0: c=H('d01c14')
                elif r<7.0: c=H('8c0c0c')
                else: c=H('3e0505')
                cv.put(x,y,c)
        # reflejo del cristal
        for i in range(4): cv.put(11+i,11-0+i//2 if False else 11, H('ffffff') if i<2 else H('ffd0c0'))
        cv.put(11,12,H('ffd0c0'))
        for x in range(9,23): cv.put(x,24,H('8a8f98'))
        for y in range(9,24): cv.put(24,y,H('7a7f88'))
        # rejillas abajo y franja de peligro arriba
        for x in range(9,23,2): cv.put(x,27,H('1c1d21')); cv.put(x,26,H('6b7079'))
        for x in range(8,24): cv.put(x,5 if False else 6, H('f2c014') if (x//2)%2==0 else H('1a1a1a'))
    elif tipo=='arriba':
        for y in range(5,27):
            for x in range(5,27):
                r=math.hypot(x-cx,y-cy)
                if r<2.4: c=H('fff0d0')
                elif r<3.8: c=H('ffa060')
                elif r<5.0: c=H('f03a20')
                elif r<6.0: c=H('a01010')
                elif r<6.8: c=H('1a1b1f')
                elif r<8.6:
                    a=math.atan2(y-cy,x-cx); l=0.5-0.5*math.cos(a+0.8)
                    c=ramp([H('6a4c12'),H('9a7420'),H('c99a32'),H('ecc35a'),H('fff0a0')],l)
                    if int((a+math.pi)/(math.pi/4))%2==0 and 7.4<r<8.0: c=H('5a4010')
                elif r<9.4: c=H('1a1b1f')
                else: continue
                cv.put(x,y,c)
        for (x,y) in ((15,4),(15,26),(4,15),(26,15)): remache(x,y)
    else:
        for y in range(6,26):
            for x in range(6,26):
                if 14<=x<=17 or 14<=y<=17:
                    cv.put(x,y,H('3a3d43') if not(x in(14,) or y in(14,)) else H('6b7079'))
        for i in range(8,24,3):
            for j in (8,9,22,23):
                cv.put(i,j,H('1c1d21')); cv.put(i+1,j,H('1c1d21'))
    cv.save(f"nucleo_base_{tipo}")

c4(); mando(); polvora(); cohete()
for t in ('lado','arriba','abajo'): nucleo(t)
names=['carga_c4','mando_c4','carga_polvora','cohete_asedio','nucleo_base_lado','nucleo_base_arriba','nucleo_base_abajo']
W=Image.new('RGBA',(len(names)*170,170),(139,139,139,255))
for i,n in enumerate(names):
    t=Image.open(f"{OUT}/{n}.png").resize((160,160),Image.NEAREST); W.paste(t,(i*170+5,5),t)
W.save(f"{OUT}/preview.png")
