#!/usr/bin/env python3
"""Visor 3D del grillo (HTML unico, three.js): geometria de la replica previa_f2.py, atlas real y tintes por zona de cricket.json.

Uso: python3 -I tools/cricket/visor3d.py [salida.html]   (desde tinywildlife-3d)
No es el juego: sin iluminacion de Minecraft, sin animacion ni tornasol; las cintas (patas, antenas, cercos) miran a la camara
por eje mas cercano, como billboards.
"""
import base64
import json
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import previa_f2 as base  # noqa: E402

JSON = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "tinywildlife", "wildlife_species", "cricket.json")
SIZE = base.SIZE
AXES = [(0, 0, 1), (0, 0, -1), (1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0)]
HEAD, THORAX, ABDOMEN, LEGS, FIXED = 0, 1, 2, 3, 4


def zone(uv):
    x, y = uv[:, 0].mean() * SIZE, uv[:, 1].mean() * SIZE
    if x < 112 and y >= 158 or (52 <= x < 100 and y >= 158):
        return LEGS
    if x < 114:
        return HEAD if y < 52 else THORAX if y < 104 else ABDOMEN
    if y < 30 and x < 146:
        return HEAD
    if y < 20 and x >= 146:
        return FIXED
    if y < 60:
        return ABDOMEN
    if y < 93:
        return THORAX
    return HEAD if y < 98 else ABDOMEN


def pack(toward):
    pos, uvs, zones, shades = [], [], [], []
    for pts, uv, shade, color in base.build(np.array(toward, float)):
        pos += [round(float(v), 4) for v in pts.reshape(-1)]
        uvs += [round(float(v), 5) for v in uv.reshape(-1)]
        zones.append(FIXED if color is not None else zone(uv))
        shades.append(round(float(shade), 3))
    return {"p": pos, "u": uvs, "z": zones, "s": shades}


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "/mnt/user-data/outputs/visor_grillo.html"
    sets = [pack(a) for a in AXES]
    varieties = json.load(open(JSON))["varieties"]
    keep = ("id", "tint_head", "tint_thorax", "tint_abdomen", "tint_legs")
    varieties = [{k: v[k] for k in keep} for v in varieties]
    atlas = base64.b64encode(open(base.ATLAS, "rb").read()).decode()
    page = TEMPLATE.replace("__SETS__", json.dumps(sets, separators=(",", ":"))).replace("__VARIETIES__", json.dumps(varieties)) \
        .replace("__ATLAS__", atlas).replace("__AXES__", json.dumps(AXES)).replace("__SIZE__", str(SIZE))
    open(out, "w").write(page)
    print(out, len(page) // 1024, "KB")


TEMPLATE = r"""<!doctype html>
<html lang="es"><head><meta charset="utf-8"><title>Grillo 0.1.50 — visor 3D</title>
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<style>
:root{--bg:#3c4e60;--fg:#f2f4f7;--bar:rgba(20,26,34,.82);--line:rgba(255,255,255,.18);box-sizing:border-box;
padding-top:env(safe-area-inset-top,0px);padding-bottom:env(safe-area-inset-bottom,0px)}
@media (prefers-color-scheme:dark){:root:not([data-theme="light"]){--bg:#2b3948}}
:root[data-theme="dark"]{--bg:#2b3948}
html,body{height:100%;margin:0;background:var(--bg);color:var(--fg);font:14px/1.4 system-ui,-apple-system,"Segoe UI",sans-serif;overflow:hidden}
#c{position:fixed;inset:0;width:100%;height:100%;display:block;touch-action:none;cursor:grab}
#bar{position:fixed;left:8px;right:8px;top:calc(env(safe-area-inset-top,0px) + 8px);display:flex;flex-wrap:wrap;gap:6px;align-items:center;
background:var(--bar);border:1px solid var(--line);border-radius:10px;padding:6px 8px}
button,select{font:inherit;color:var(--fg);background:rgba(255,255,255,.08);border:1px solid var(--line);border-radius:7px;padding:5px 10px}
button:active{background:rgba(255,255,255,.22)}
#hint{position:fixed;left:0;right:0;bottom:calc(env(safe-area-inset-bottom,0px) + 8px);text-align:center;opacity:.75;font-size:12px;pointer-events:none}
</style></head><body>
<canvas id="c"></canvas>
<div id="bar"><select id="v" aria-label="Variedad"></select>
<button data-v="0,89">arriba</button><button data-v="90,3">lado</button><button data-v="35,22">3/4 delantero</button>
<button data-v="145,24">3/4 trasero</button><button data-v="180,5">atrás</button><button id="r">girar solo</button></div>
<div id="hint">Arrastrá para girar · rueda o pellizco para acercar · réplica de la geometría, no es el juego</div>
<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>
<script>
const SETS=__SETS__, VARS=__VARIETIES__, AXES=__AXES__, SIZE=__SIZE__;
const EYE=[38/255,30/255,28/255];
const hex=h=>[1,3,5].map(i=>parseInt(h.substr(i,2),16)/255);
const canvas=document.getElementById('c');
const renderer=new THREE.WebGLRenderer({canvas,antialias:false});
const scene=new THREE.Scene();scene.background=new THREE.Color(0x3c4e60);
const cam=new THREE.PerspectiveCamera(32,1,0.01,20);cam.up.set(0,0,1);
const target=new THREE.Vector3(-0.2,0,0.12);
let yaw=145,pitch=24,dist=1.9,auto=false;
const tex=new THREE.TextureLoader().load('data:image/png;base64,__ATLAS__');
tex.flipY=false;tex.magFilter=tex.minFilter=THREE.NearestFilter;
const mat=new THREE.MeshBasicMaterial({map:tex,vertexColors:true,alphaTest:0.5,side:THREE.DoubleSide});
const ground=new THREE.Mesh(new THREE.PlaneGeometry(6,6),new THREE.MeshBasicMaterial({color:0x4f6f3a}));
ground.position.z=-0.004;scene.add(ground);
let mesh=null,current=-1,variety=VARS[0];
function build(si){
  const S=SETS[si],n=S.z.length,col=new Float32Array(n*9);
  const L=new THREE.Vector3(0.35,-0.25,0.9).normalize();
  const z4=[variety.tint_head,variety.tint_thorax,variety.tint_abdomen,variety.tint_legs].map(hex);
  for(let t=0;t<n;t++){
    const p=S.p,o=t*9,a=new THREE.Vector3(p[o+3]-p[o],p[o+4]-p[o+1],p[o+5]-p[o+2]),b=new THREE.Vector3(p[o+6]-p[o],p[o+7]-p[o+1],p[o+8]-p[o+2]);
    const nrm=a.cross(b).normalize(),lam=0.72+0.28*Math.abs(nrm.dot(L));
    const c=S.z[t]===4?EYE:z4[S.z[t]],k=S.s[t]*lam;
    for(let v=0;v<3;v++){col[o+v*3]=c[0]*k;col[o+v*3+1]=c[1]*k;col[o+v*3+2]=c[2]*k;}
  }
  const g=new THREE.BufferGeometry();
  g.setAttribute('position',new THREE.BufferAttribute(new Float32Array(S.p),3));
  g.setAttribute('uv',new THREE.BufferAttribute(new Float32Array(S.u),2));
  g.setAttribute('color',new THREE.BufferAttribute(col,3));
  if(mesh){scene.remove(mesh);mesh.geometry.dispose();}
  mesh=new THREE.Mesh(g,mat);scene.add(mesh);current=si;
}
function pickSet(){
  const y=yaw*Math.PI/180,p=pitch*Math.PI/180,d=[Math.cos(p)*Math.cos(y),Math.cos(p)*Math.sin(y),Math.sin(p)];
  let best=0,bd=-9;AXES.forEach((a,i)=>{const s=a[0]*d[0]+a[1]*d[1]+a[2]*d[2];if(s>bd){bd=s;best=i;}});return best;
}
const sel=document.getElementById('v');
VARS.forEach((v,i)=>{const o=document.createElement('option');o.value=i;o.textContent=v.id;sel.appendChild(o);});
sel.onchange=()=>{variety=VARS[+sel.value];build(pickSet());};
document.querySelectorAll('button[data-v]').forEach(b=>b.onclick=()=>{[yaw,pitch]=b.dataset.v.split(',').map(Number);dist=1.9;});
document.getElementById('r').onclick=()=>{auto=!auto;};
let drag=null,pinch=null;
canvas.addEventListener('pointerdown',e=>{canvas.setPointerCapture(e.pointerId);drag={x:e.clientX,y:e.clientY};canvas.style.cursor='grabbing';});
canvas.addEventListener('pointerup',()=>{drag=null;canvas.style.cursor='grab';});
canvas.addEventListener('pointermove',e=>{if(!drag)return;yaw-=(e.clientX-drag.x)*0.4;pitch=Math.max(-80,Math.min(89,pitch+(e.clientY-drag.y)*0.4));drag={x:e.clientX,y:e.clientY};});
canvas.addEventListener('wheel',e=>{e.preventDefault();dist=Math.max(0.5,Math.min(5,dist*(e.deltaY>0?1.08:0.92)));},{passive:false});
canvas.addEventListener('touchmove',e=>{if(e.touches.length===2){const d=Math.hypot(e.touches[0].clientX-e.touches[1].clientX,e.touches[0].clientY-e.touches[1].clientY);if(pinch)dist=Math.max(0.5,Math.min(5,dist*pinch/d));pinch=d;}},{passive:true});
canvas.addEventListener('touchend',()=>{pinch=null;});
function frame(){
  const w=innerWidth,h=innerHeight,dpr=Math.min(devicePixelRatio||1,2);
  if(canvas.width!==w*dpr||canvas.height!==h*dpr){renderer.setPixelRatio(dpr);renderer.setSize(w,h,false);cam.aspect=w/h;cam.updateProjectionMatrix();}
  if(auto)yaw+=0.6;
  const y=yaw*Math.PI/180,p=pitch*Math.PI/180;
  cam.position.set(target.x+dist*Math.cos(p)*Math.cos(y),target.y+dist*Math.cos(p)*Math.sin(y),target.z+dist*Math.sin(p));
  cam.lookAt(target);
  const si=pickSet();if(si!==current)build(si);
  renderer.render(scene,cam);requestAnimationFrame(frame);
}
build(pickSet());frame();
</script></body></html>
"""

if __name__ == "__main__":
    main()
