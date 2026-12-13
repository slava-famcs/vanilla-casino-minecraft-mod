"""Indexed markings for game surfaces. +Z points towards the player."""
from math import atan2, cos, sin, tau, hypot
from PIL import Image

DIGITS = ["75557","26227","71747","71717","55711","74717","74757","71111","75757","75717"]
def stamp(im,x,y,s):
    for i,c in enumerate(s):
        for j,row in enumerate(DIGITS[int(c)]):
            for k in range(3):
                if int(row)&(4>>k):im.putpixel((x+i*4+k,y+j),(255,240,189))

def mark(atlas,tiles):
    # Avoid consuming the original material RNG stream.
    x,y,*_=tiles['icon3']
    rows=['..1111..','.123341.','12333441','15555551','.123441.','..1241..','...11...','........']
    for j,row in enumerate(rows):
        for i,k in enumerate(row):
            if k=='.':atlas.putpixel((x+1+i,y+1+j),(255,233,198))
            else:
                atlas.putpixel((x+1+i,y+1+j),
                    [(0,0,0),(8,82,98),(217,255,255),(116,245,235),(40,198,209),(19,151,170)][int(k)])
    for name,n,left in [('track',96,0),('rainbow',72,100)]:
        table=name=='track'
        im=Image.new('RGB',(n,n))
        for j in range(n):
            for i in range(n):
                u,v=i+.5-n/2,j+.5-n/2
                a=atan2(u,v if table else -v)/tau%1
                r=hypot(u,v)
                if table:
                    step=(a*13+.5)%13
                    k=int(step)
                    c='492718' if r<21 else 'e6b874' if r<23 or r>=44 or step%1<.045 else '188452' if k==0 else 'be3924' if k%2 else '2c2020'
                    d=10 if 33<=r<=37 else 0
                else:
                    c='efac19 88a827 11857e 334395 762987 c23982 b22620 e36b11'.split()[int((a*8+.5)%8)]
                    d=-max(0,r-29)*4
                d+=(i//3*11+j//3*7)%13-6
                im.putpixel((i,j),tuple(max(0,min(255,int(c[k:k+2],16)+int(d))) for k in [0,2,4]))
        if table:
            for k in range(13):
                stamp(im,round(48+39*sin(k*tau/13))-2*len(str(k)),round(48+39*cos(k*tau/13))-3,str(k))
        else:
            for k,s in enumerate(['3','1','<>','0','?','*','0','2']):
                x=round(36+23*sin(k*tau/8))
                y=round(36-23*cos(k*tau/8))
                if s.isdigit():stamp(im,x-2,y-3,s)
                else:
                    for j,row in enumerate({'<>':['01010','10001','01010'],'?':['111','001','011','000','010'],'*':['00100','11111','01110','01010']}[s]):
                        for i,c in enumerate(row):
                            if c=='1':im.putpixel((x+i-len(row)//2,y+j-2),(255,240,189))
        tiles[name]=(left,160,n,n)
        atlas.paste(im,(left,160))

