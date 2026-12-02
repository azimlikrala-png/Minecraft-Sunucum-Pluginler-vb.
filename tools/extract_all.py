import numpy as np, sys, os
from PIL import Image
from scipy import ndimage as ndi
import extract as E
U='/mnt/user-data/uploads/'
KINDS9=['sword','helmet','chestplate','pickaxe','leggings','boots']
def L(*rows): return list(rows)
CFG={}
# --- eski 9 tema (extract.py ayarlari)
for name,fid in E.SRC:
    CFG[name]=dict(fid=fid,lab=E.LAB.get(name,[]),mob=E.MOB.get(name),cols=E.COLB.get(name,(420,830)),
        r3=list(E.R3[name]),names=['axe','elytra'] if name in('amethyst','zombie','orumcek') else ['axe','mace','elytra'],loose=False)
def add(name,fid,lab,mob,r3,names,loose=False,cols=(420,830)):
    CFG[name]=dict(fid=fid,lab=lab,mob=mob,cols=cols,r3=r3,names=names,loose=loose)
add('devil','90c08fb7',[(180,325,300,405),(575,325,690,400),(940,330,1135,410),(140,715,295,790),(555,725,705,800),(980,725,1095,805),(120,1120,230,1200),(415,1120,525,1200),(725,1120,865,1200),(1065,1140,1180,1220)],(1000,800),[330,640],['axe','mace','elytra'])
add('golem','ce08131e',[(125,340,330,415),(530,340,735,415),(940,340,1135,417),(130,720,320,795),(540,730,730,805),(940,730,1135,805),(65,1125,270,1203),(390,1125,580,1203),(700,1125,900,1200),(1010,1145,1200,1220)],(1005,780),[330,610],['axe','mace','elytra'])
add('ocean','e1e81aff',[(160,335,300,413),(555,335,700,413),(930,330,1140,415),(135,720,295,795),(540,730,725,800),(975,725,1110,800),(90,1130,235,1210),(395,1130,530,1210),(700,1135,840,1210),(1020,1155,1160,1235)],(975,790),[310,600],['axe','mace','elytra'])
add('wither','fb44b546',[(165,340,300,417),(560,340,710,415),(970,340,1135,417),(140,710,285,785),(545,720,705,795),(980,725,1105,800),(100,1130,225,1210),(410,1130,535,1210),(715,1125,840,1205),(1040,1150,1190,1225)],(985,780),[310,590],['axe','mace','elytra'])
add('ghast','7d04b09e',[(165,340,300,415),(555,340,700,415),(940,340,1145,413),(155,720,290,795),(560,730,705,800),(980,730,1115,800),(100,1140,235,1215),(575,1140,710,1215),(1040,1150,1170,1220)],(925,790),[360],['axe','elytra'])
add('legendary','168107c3',[(145,350,320,430),(545,355,715,430),(930,355,1140,435),(130,725,300,800),(535,730,730,805),(940,725,1130,800),(30,1135,215,1215),(235,1135,395,1215),(430,1135,590,1215),(615,1135,780,1215),(815,1135,1000,1215),(1055,1150,1240,1225)],(1030,780),[250,430,610,790],['axe','spear','mace','trident','elytra'],True)
add('king','48fc2d57',[(170,330,320,410),(555,330,700,405),(930,335,1140,415),(140,705,290,785),(545,715,720,790),(965,710,1115,795),(40,1130,220,1210),(245,1130,395,1210),(465,1130,620,1210),(615,1130,775,1210),(840,1130,985,1210),(1085,1135,1200,1215)],(1040,780),[260,430,625,800],['axe','spear','mace','trident','elytra'],True)
def run(name):
    c=CFG[name]; im=Image.open(U+c['fid']+'-image.png').convert('RGBA'); a=np.array(im).astype(int)
    r,g,b=a[...,0],a[...,1],a[...,2]
    crit=(g>=232)&(r<=50)&(b<=65)&((g-np.maximum(r,b))>175)
    if c['loose']: crit=crit|((g>=170)&(g-r>=35)&(g-b>=110))
    lab,n=ndi.label(crit)
    border=set(np.unique(np.concatenate([lab[0],lab[-1],lab[:,0],lab[:,-1]])))-{0}
    bg=np.isin(lab,list(border))
    sizes=ndi.sum(crit,lab,range(1,n+1))
    for i,s in enumerate(sizes,1):
        if i not in border and s>=400: bg|=(lab==i)
    fg=~bg
    if c['loose']: fg&=~((g>r+8)&(g>b+80))
    for (x0,y0,x1,y1) in c['lab']: fg[y0:y1,x0:x1]=False
    cl,cn=ndi.label(fg,structure=np.ones((3,3)))
    keep=np.zeros(cn+1,bool)
    for i,sl in enumerate(ndi.find_objects(cl),1):
        m=cl[sl]==i; area=m.sum()
        if area<120: continue
        cy,cx=(sl[0].start+sl[0].stop)/2,(sl[1].start+sl[1].stop)/2
        if c['mob'] and cx>c['mob'][0] and cy>c['mob'][1]: continue
        keep[i]=True
    fg2=keep[cl]
    names=[['sword','helmet','chestplate'],['pickaxe','leggings','boots'],c['names']]
    cb=c['cols']; acc={}
    for i,sl in enumerate(ndi.find_objects(cl),1):
        if sl is None: continue
        m=(cl==i)&fg2
        if m.sum()<120: continue
        ys,xs=np.nonzero(m); cx,cy=xs.mean(),ys.mean()
        row=0 if cy<415 else 1 if cy<780 else 2
        col=(0 if cx<cb[0] else 1 if cx<cb[1] else 2) if row<2 else sum(cx>=t for t in c['r3'])
        acc.setdefault(names[row][col],[]).append((i,m,ys.min(),ys.max(),int(m.sum()),xs.max()-xs.min()+1,ys.max()-ys.min()+1))
    out={}
    for k,lst in acc.items():
        main=max(lst,key=lambda t:t[4]); tot=np.zeros(cl.shape,bool)
        for (i,m,y0,y1,ar,wd,ht) in lst:
            if i!=main[0] and y0>=main[3]-4 and ar<14000 and wd>=90: continue
            if i!=main[0] and ht<=95 and wd>=60 and wd/ht>=1.4: continue
            if i!=main[0] and (wd<=14 or ht<=14): continue
            tot|=m
        out[k]=tot
    return im,out
def hires(im,m):
    ys,xs=np.nonzero(m); sl=(slice(ys.min(),ys.max()+1),slice(xs.min(),xs.max()+1))
    a=np.array(im)[sl].copy(); mm=m[sl]; a[...,3]=np.where(mm,255,0)
    pad=np.pad(mm,1); edge=mm&~(pad[:-2,1:-1]&pad[2:,1:-1]&pad[1:-1,:-2]&pad[1:-1,2:])
    a[edge]=[16,13,20,255]
    return Image.fromarray(a.astype('uint8'),'RGBA')
if __name__=='__main__':
    icons,hi=sys.argv[1],sys.argv[2]; os.makedirs(icons,exist_ok=True); os.makedirs(hi,exist_ok=True)
    only=sys.argv[3:] or list(CFG)
    sheet=Image.new('RGBA',(12*100,len(only)*100),(70,70,78,255))
    allk=['sword','helmet','chestplate','pickaxe','leggings','boots','axe','spear','mace','trident','elytra']
    for ti,name in enumerate(only):
        im,acc=run(name); c=CFG[name]
        exp=6+len(c['names']); print(name,len(acc),'' if len(acc)==exp else '<<< EKSIK',sorted(set(allk)-set(acc)) if len(acc)!=exp else '')
        for ki,k in enumerate(allk):
            if k not in acc: continue
            t,_=E.texmask(im,acc[k]); t.save(f'{icons}/{name}_{k}.png')
            hires(im,acc[k]).save(f'{hi}/{name}_{k}.png')
            sheet.alpha_composite(t.resize((96,96),Image.NEAREST),(ki*100,ti*100))
    sheet.save('/home/claude/new9/sheet2.png')
