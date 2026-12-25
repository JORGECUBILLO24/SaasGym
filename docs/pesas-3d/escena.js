import * as T from 'three';
import {RoomEnvironment} from 'three/examples/jsm/environments/RoomEnvironment.js';
import {RoundedBoxGeometry} from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';
const lienzo=(w,h,f)=>{const c=document.createElement('canvas');c.width=w;c.height=h;f(c.getContext('2d'),w,h);const t=new T.CanvasTexture(c);t.anisotropy=8;return t};
let semilla=7;const azar=()=>(semilla=(semilla*16807)%2147483647)/2147483647;
const ruido=lienzo(512,512,(g,w,h)=>{const d=g.createImageData(w,h);for(let i=0;i<d.data.length;i+=4){const v=118+azar()*50;d.data[i]=d.data[i+1]=d.data[i+2]=v;d.data[i+3]=255}g.putImageData(d,0,0)});ruido.wrapS=ruido.wrapT=T.RepeatWrapping;ruido.repeat.set(3,3);
const moleteado=lienzo(64,64,(g)=>{g.fillStyle='#888';g.fillRect(0,0,64,64);g.lineWidth=9;g.strokeStyle='#111';for(const s of[1,-1]){for(let k=-64;k<=128;k+=32){g.beginPath();g.moveTo(k,s>0?0:64);g.lineTo(k+64,s>0?64:0);g.stroke()}}});moleteado.wrapS=moleteado.wrapT=T.RepeatWrapping;moleteado.repeat.set(12,14);
const goma=new T.MeshPhysicalMaterial({color:'#20252b',roughness:.52,metalness:.05,bumpMap:ruido,bumpScale:.6,clearcoat:.25,clearcoatRoughness:.45});
const azul=new T.MeshPhysicalMaterial({color:'#1f62cc',roughness:.4,metalness:.05,clearcoat:.5,clearcoatRoughness:.3});
const cromo=new T.MeshStandardMaterial({color:'#dfe5ec',roughness:.17,metalness:1});
const agarre=new T.MeshStandardMaterial({color:'#c3cbd4',roughness:.33,metalness:1,bumpMap:moleteado,bumpScale:3});
const rotulo=(txt,color='#eaf1fb')=>new T.MeshStandardMaterial({transparent:true,roughness:.5,polygonOffset:true,polygonOffsetFactor:-2,map:lienzo(512,512,(g)=>{g.fillStyle=color;g.textAlign='center';g.textBaseline='middle';g.font='900 270px Archivo';g.fillText(txt,256,236);g.font='800 92px Archivo';g.fillText('KG',256,400)})});
const torno=(pts,mat,seg=128)=>new T.Mesh(new T.LatheGeometry(pts.map(p=>new T.Vector2(...p)),seg),mat);
function mancuerna(){const G=new T.Group();
 const R=1.02,L=1.05;
 for(const s of[-1,1]){const f=new T.Shape();const q=.2;const P=[...Array(6)].map((_,i)=>[R*Math.cos(i*Math.PI/3),R*Math.sin(i*Math.PI/3)]);
  P.forEach((p,i)=>{const a=P[(i+5)%6],b=P[(i+1)%6];const m=(u,v,t)=>[u[0]+(v[0]-u[0])*t,u[1]+(v[1]-u[1])*t];const e=m(p,a,q),k=m(p,b,q);i?f.lineTo(...e):f.moveTo(...e);f.quadraticCurveTo(...p,...k)});f.closePath();
  const g=new T.ExtrudeGeometry(f,{depth:L-.36,bevelEnabled:true,bevelSize:.18,bevelThickness:.18,bevelSegments:10,curveSegments:14});g.translate(0,0,.18);
  const uv=g.attributes.uv;for(let i=0;i<uv.count;i++)uv.setXY(i,uv.getX(i)*.6,uv.getY(i)*.6);
  const h=new T.Mesh(g,goma);const H=new T.Group();H.add(h);
  // tapa azul hundida con aro
  const aro=torno([[.60,0],[.63,.035],[.70,.045],[.74,.02],[.75,-.02]],azul);aro.rotation.x=Math.PI/2;aro.position.z=L;H.add(aro);
  const tapa=new T.Mesh(new T.CircleGeometry(.62,96),new T.MeshPhysicalMaterial({color:'#171b20',roughness:.45,bumpMap:ruido,bumpScale:.4,clearcoat:.3}));tapa.position.z=L+.004;H.add(tapa);
  const n=new T.Mesh(new T.PlaneGeometry(.98,.98),rotulo('20'));n.position.z=L+.012;H.add(n);
  const cu=torno([[.24,0],[.42,0],[.44,-.02],[.44,-.1],[.40,-.14],[.2,-.14]],cromo);cu.rotation.x=Math.PI/2;cu.position.z=0;H.add(cu);
  H.position.z=.86;const K=new T.Group();K.add(H);K.rotation.y=s>0?0:Math.PI;G.add(K)}
 const pts=[];for(let i=0;i<=40;i++){const t=i/40*2-1;pts.push([.205+.035*Math.cos(t*Math.PI/2)-.0,t*.88])}
 const m=torno(pts,agarre);m.rotation.x=Math.PI/2;G.add(m);
 const I=new T.Group();G.rotation.y=Math.PI/2;I.add(G);return I}
function disco(){const G=new T.Group();const e=.27;
 const perfil=[[.26,e*.75],[.6,e*.75],[.66,e*.6],[.72,e*.5],[1.5,e*.5],[1.56,e*.62],[1.62,e*.95],[1.68,e],[1.88,e],[1.95,e*.9],[2,e*.68],[2,-e*.68],[1.95,-e*.9],[1.88,-e],[1.68,-e],[1.62,-e*.95],[1.56,-e*.62],[1.5,-e*.5],[.72,-e*.5],[.66,-e*.6],[.6,-e*.75],[.26,-e*.75]];
 G.add(torno(perfil,new T.MeshPhysicalMaterial({color:'#1c58b8',roughness:.5,bumpMap:ruido,bumpScale:.4,clearcoat:.35,clearcoatRoughness:.4}),180));
 G.add(torno([[.25,e*.6],[.25,e*.86],[.30,e*.92],[.44,e*.92],[.5,e*.8],[.5,-e*.8],[.44,-e*.92],[.3,-e*.92],[.25,-e*.86],[.25,-e*.6],[.25,e*.6]],Object.assign(cromo.clone(),{side:T.DoubleSide})));
 const t=lienzo(2048,2048,(g)=>{g.translate(1024,1024);g.fillStyle='#f2f6fc';g.textAlign='center';g.textBaseline='middle';
  for(const a of[0,Math.PI]){g.save();g.rotate(a);g.font='900 250px Archivo';g.fillText('20 KG',0,-560);g.restore()}
  g.strokeStyle='#f2f6fc';g.lineWidth=22;for(const a of[0,Math.PI]){g.beginPath();g.arc(0,0,560,a-.62,a+.62);g.stroke()}});
 for(const s of[1,-1]){const c=new T.Mesh(new T.RingGeometry(.73,1.49,160),new T.MeshStandardMaterial({map:t,transparent:true,roughness:.5}));const u=c.geometry.attributes.uv,p=c.geometry.attributes.position;for(let i=0;i<u.count;i++)u.setXY(i,p.getX(i)/3+.5,p.getY(i)/3+.5);c.rotation.x=-s*Math.PI/2;c.position.y=s*(e*.5+.004);G.add(c)}
 const I=new T.Group();G.rotation.x=Math.PI/2;I.add(G);return I}
function rusa(){const G=new T.Group();const p=[[0,-1.12],[.62,-1.12],[.72,-1.09]];for(let i=0;i<=40;i++){const a=-.92+i/40*(1.32+.92);p.push([1.16*Math.cos(a),1.16*Math.sin(a)])}p.push([.0,1.13]);
 const hierro=new T.MeshPhysicalMaterial({color:'#23282e',roughness:.5,metalness:.35,bumpMap:ruido,bumpScale:.9,clearcoat:.2,clearcoatRoughness:.5});
 G.add(torno(p,hierro,160));
 const c=new T.CatmullRomCurve3([[-.62,.72,0],[-.84,1.2,0],[-.86,1.72,0],[-.62,2.05,0],[-.25,2.13,0],[.25,2.13,0],[.62,2.05,0],[.86,1.72,0],[.84,1.2,0],[.62,.72,0]].map(v=>new T.Vector3(...v)));
 G.add(new T.Mesh(new T.TubeGeometry(c,200,.2,40),hierro));
 for(const [a,b] of[[.13,.2],[.8,.87]]){const pts=[];for(let i=0;i<=20;i++)pts.push(c.getPointAt(a+(b-a)*i/20));G.add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(pts),60,.212,40),azul))}
 // rótulo curvado sobre la esfera
 const n=new T.Mesh(new T.SphereGeometry(1.168,64,64,Math.PI/2-.52,1.04,Math.PI/2-.5,1.04),rotulo('16'));G.add(n);
 G.position.y=-.45;const I=new T.Group();I.add(G);return I}
const r=new T.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true});r.toneMapping=T.ACESFilmicToneMapping;document.body.append(r.domElement);
const sc=new T.Scene();sc.environment=new T.PMREMGenerator(r).fromScene(new RoomEnvironment(),.03).texture;sc.environmentIntensity=.75;
const luz=(c,i,x,y,z)=>{const l=new T.DirectionalLight(c,i);l.position.set(x,y,z);sc.add(l)};luz('#ffffff',2.6,3,5,4);luz('#5f9cff',5,-5,2,-4);luz('#8fbaff',3,5,-1,-4);luz('#4f86e8',1,0,-5,2);
const O={mancuerna,disco,rusa};const cache={};
window.pinta=async(q,w,h,rot,dist,fov=24)=>{await document.fonts.load('900 40px Archivo');for(const k in cache)cache[k].visible=false;const o=cache[q]??=(()=>{const x=O[q]();sc.add(x);return x})();o.visible=true;o.rotation.set(...rot,'ZXY');
 r.setPixelRatio(1);r.setSize(w,h);const c=new T.PerspectiveCamera(fov,w/h,.1,100);c.position.z=dist;r.render(sc,c);return r.domElement.toDataURL('image/png')};
window.listo=true;
