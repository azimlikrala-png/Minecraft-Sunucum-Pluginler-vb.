import numpy as np, sys, os
from PIL import Image, ImageDraw
from scipy import ndimage as ndi
U='/mnt/user-data/uploads/'
SRC=[('amethyst','30965581'),('zombie','48eac530'),('orumcek','29d7536e'),('enderman','a171486a'),
     ('cadi','da029fba'),('warden','444d8df4'),('shulker','778b4f05'),('ejderha','0b628df2'),('creeper','3150981b')]
# etiket dikdortgenleri (x0,y0,x1,y1) - kabaca; icindeki kucuk parcalar silinir
LAB={
'enderman':[(135,335,335,415),(530,335,730,415),(905,335,1125,415),(140,725,335,810),(540,730,730,812),(930,730,1125,812),(135,1135,335,1222),(545,1130,745,1218),(920,1130,1130,1222)],
'cadi':[(160,340,300,435),(545,345,710,438),(920,345,1145,438),(170,725,315,818),(535,740,720,832),(930,740,1130,828),(120,1120,295,1212),(590,1120,770,1212),(920,1115,1115,1218)],
'warden':[(155,325,310,412),(485,325,665,408),(830,325,1050,412),(140,690,310,778),(490,700,660,788),(790,705,985,788),(100,1100,255,1188),(405,1100,565,1188),(680,1100,840,1188),(1010,1150,1190,1240)],
'shulker':[(130,330,320,418),(535,330,730,418),(910,330,1130,418),(130,700,295,792),(540,715,730,802),(940,710,1110,798),(85,1105,245,1198),(400,1105,570,1198),(690,1105,860,1203),(1010,1150,1190,1240)],
'ejderha':[(120,325,330,408),(510,325,750,408),(910,325,1140,408),(120,695,330,778),(510,705,755,793),(915,705,1150,793),(35,1110,250,1198),(320,1110,540,1198),(615,1110,835,1198),(980,1140,1190,1215)],
'creeper':[(150,325,330,408),(545,325,720,408),(930,335,1135,425),(145,705,310,788),(545,715,720,798),(945,715,1120,798),(75,1110,245,1193),(375,1110,545,1193),(680,1110,860,1193)],
}
MOB={'warden':(950,690),'shulker':(950,800),'ejderha':(890,770),'creeper':(1000,790)}
def run(name, fid, outdir, debug):
    im=Image.open(U+fid+'-image.png').convert('RGBA'); a=np.array(im).astype(int)
    r,g,b=a[...,0],a[...,1],a[...,2]
    crit=(g>=232)&(r<=50)&(b<=65)&((g-np.maximum(r,b))>175)
    lab,n=ndi.label(crit)
    border=set(np.unique(np.concatenate([lab[0],lab[-1],lab[:,0],lab[:,-1]])))-{0}
    bg=np.isin(lab,list(border))
    sizes=ndi.sum(crit,lab,range(1,n+1))
    for i,s in enumerate(sizes,1):
        if i not in border and s>=400: bg|=(lab==i)
    fg=~bg
    for (lx0,ly0,lx1,ly1) in LAB.get(name,[]): fg[ly0:ly1,lx0:lx1]=False
    cl,cn=ndi.label(fg,structure=np.ones((3,3)))
    objs=ndi.find_objects(cl)
    keep=np.zeros(cn+1,bool)
    for i,sl in enumerate(objs,1):
        y0,y1,x0,x1=sl[0].start,sl[0].stop,sl[1].start,sl[1].stop
        area=(cl[sl]==i).sum()
        if area<120: continue
        drop=False
        for (lx0,ly0,lx1,ly1) in LAB.get(name,[]):
            if x0>=lx0 and x1<=lx1 and y0>=ly0 and y1<=ly1: drop=True
        if name in MOB:
            mx,my=MOB[name]
            if (x0+x1)/2>mx and (y0+y1)/2>my: drop=True
        keep[i]=not drop
    fg2=keep[cl]
    return im,cl,fg2
def slots(name,groups):
    rows=[[],[],[]]
    for gdat in groups:
        cy=gdat[1]; rows[0 if cy<420 else 1 if cy<830 else 2].append(gdat)
    for r in rows: r.sort(key=lambda t:t[0])
    names=[['sword','helmet','chestplate'],['pickaxe','leggings','boots'],
           ['axe','elytra'] if name in('amethyst','zombie','orumcek') else ['axe','mace','elytra']]
    out={}
    for rn,ns in zip(rows,names):
        if len(rn)!=len(ns): print('  UYARI',name,len(rn),'!=',len(ns),[ (int(t[0]),int(t[1])) for t in rn]); 
        for g,n_ in zip(rn,ns): out[n_]=g
    return out

COLB={'warden':(400,760)}
R3={'amethyst':(420,),'zombie':(420,),'orumcek':(420,),'enderman':(420,820),'cadi':(410,820),'warden':(310,600),'shulker':(310,600),'ejderha':(290,550),'creeper':(300,590)}
def slotsfrom(name, cl, fg2):
    names=[['sword','helmet','chestplate'],['pickaxe','leggings','boots'],
           ['axe','elytra'] if name in('amethyst','zombie','orumcek') else ['axe','mace','elytra']]
    cb=COLB.get(name,(420,830)); r3=R3[name]
    acc={}
    for i,sl in enumerate(ndi.find_objects(cl),1):
        if sl is None: continue
        m=(cl==i)&fg2
        if m.sum()<120: continue
        ys,xs=np.nonzero(m); cx,cy=xs.mean(),ys.mean()
        row=0 if cy<415 else 1 if cy<780 else 2
        if row<2: col=0 if cx<cb[0] else 1 if cx<cb[1] else 2
        else: col=sum(cx>=t for t in r3)
        k=names[row][col]; acc.setdefault(k,[]).append((i,m,ys.min(),ys.max(),int(m.sum()),xs.max()-xs.min()+1,ys.max()-ys.min()+1))
    out={}
    for k,lst in acc.items():
        main=max(lst,key=lambda t:t[4]); tot=np.zeros(cl.shape,bool)
        for (i,m,y0,y1,ar,wd,ht) in lst:
            if i!=main[0] and y0>=main[3]-4 and ar<14000 and wd>=90: continue
            if i!=main[0] and ht<=95 and wd>=60 and wd/ht>=1.4: continue
            if i!=main[0] and (wd<=14 or ht<=14): continue
            tot|=m
        out[k]=tot
    return out
def texmask(im,m,size=32):
    ys,xs=np.nonzero(m); sl=(slice(ys.min(),ys.max()+1),slice(xs.min(),xs.max()+1))
    a=np.array(im)[sl].copy(); a[...,3]=np.where(m[sl],255,0)
    c=Image.fromarray(a.astype('uint8'),'RGBA'); w,h=c.size; s=max(w,h)
    sq=Image.new('RGBA',(s,s),(0,0,0,0)); sq.paste(c,((s-w)//2,(s-h)//2))
    arr=np.array(sq).astype(float); al=arr[...,3:4]/255
    pm=Image.fromarray(np.concatenate([arr[...,:3]*al,arr[...,3:4]],-1).astype('uint8'),'RGBA')
    sm=np.array(pm.resize((size,size),Image.BOX)).astype(float)
    A=sm[...,3:4]/255; rgb=np.where(A>0,sm[...,:3]/np.maximum(A,1e-6),0)
    al2=(A[...,0]>=0.5)
    pad=np.pad(al2,1); edge=al2&~(pad[:-2,1:-1]&pad[2:,1:-1]&pad[1:-1,:-2]&pad[1:-1,2:])
    rgb=np.where(edge[...,None],np.array([16,13,20]),rgb)
    out=np.concatenate([np.clip(rgb,0,255),np.where(al2,255,0)[...,None]],-1).astype('uint8')
    return Image.fromarray(out,'RGBA'),(w,h)

def tex(im,grp,g,size=32):
    sl,i=g[2],g[3]
    a=np.array(im)[sl].copy(); m=(grp[sl]==i)
    a[...,3]=np.where(m,255,0)
    c=Image.fromarray(a.astype('uint8'),'RGBA'); w,h=c.size; s=max(w,h)
    sq=Image.new('RGBA',(s,s),(0,0,0,0)); sq.paste(c,((s-w)//2,(s-h)//2))
    # premultiply -> kucult -> esikle
    arr=np.array(sq).astype(float); al=arr[...,3:4]/255
    pm=Image.fromarray(np.concatenate([arr[...,:3]*al,arr[...,3:4]],-1).astype('uint8'),'RGBA')
    sm=np.array(pm.resize((size,size),Image.BOX)).astype(float)
    A=sm[...,3:4]/255; rgb=np.where(A>0,sm[...,:3]/np.maximum(A,1e-6),0)
    outa=np.where(A>=0.5,255,0)
    out=np.concatenate([np.clip(rgb,0,255),outa],-1).astype('uint8')
    return Image.fromarray(out,'RGBA')
if __name__=='__main__':
    outdir=sys.argv[1]; os.makedirs(outdir,exist_ok=True)
    sheet=Image.new('RGBA',(9*130,9*130),(70,70,78,255))
    for ti,(name,fid) in enumerate(SRC):
        im,cl,fg2=run(name,fid,outdir,False); acc=slotsfrom(name,cl,fg2)
        exp=8 if name in('amethyst','zombie','orumcek') else 9
        print(name,len(acc),sorted(acc),'' if len(acc)==exp else '<<< EKSIK')
        for ki,k in enumerate(['sword','helmet','chestplate','pickaxe','leggings','boots','axe','mace','elytra']):
            if k not in acc: continue
            t,wh=texmask(im,acc[k]); t.save(f'{outdir}/{name}_{k}.png'); print('   ',k,wh)
            sheet.alpha_composite(t.resize((128,128),Image.NEAREST),(ki*130,ti*130))
    sheet.save('/home/claude/new9/sheet.png')
