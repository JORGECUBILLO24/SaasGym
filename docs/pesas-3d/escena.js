import * as T from 'three';
import {RoomEnvironment} from 'three/examples/jsm/environments/RoomEnvironment.js';
import {RoundedBoxGeometry} from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';
const lienzo=(w,h,f)=>{const c=document.createElement('canvas');c.width=w;c.height=h;f(c.getContext('2d'),w,h);const t=new T.CanvasTexture(c);t.anisotropy=8;t.colorSpace=T.SRGBColorSpace;return t};
const SIN_COLOR=T.NoColorSpace;
let semilla=7;const azar=()=>(semilla=(semilla*16807)%2147483647)/2147483647;
const ruido=lienzo(512,512,(g,w,h)=>{const d=g.createImageData(w,h);for(let i=0;i<d.data.length;i+=4){const v=118+azar()*50;d.data[i]=d.data[i+1]=d.data[i+2]=v;d.data[i+3]=255}g.putImageData(d,0,0)});ruido.colorSpace=SIN_COLOR;ruido.wrapS=ruido.wrapT=T.RepeatWrapping;ruido.repeat.set(3,3);
const moleteado=lienzo(64,64,(g)=>{g.fillStyle='#888';g.fillRect(0,0,64,64);g.lineWidth=9;g.strokeStyle='#111';for(const s of[1,-1]){for(let k=-64;k<=128;k+=32){g.beginPath();g.moveTo(k,s>0?0:64);g.lineTo(k+64,s>0?64:0);g.stroke()}}});moleteado.colorSpace=SIN_COLOR;moleteado.wrapS=moleteado.wrapT=T.RepeatWrapping;moleteado.repeat.set(12,14);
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
// ——— Objetos del sistema ———
const fisico=(color,o={})=>new T.MeshPhysicalMaterial({color,roughness:.42,clearcoat:.4,clearcoatRoughness:.3,...o});
const oro=new T.MeshStandardMaterial({color:'#f0b63f',roughness:.24,metalness:1});
const losa=(w,h,r,d,b=.03)=>{const f=new T.Shape(),x=w/2,y=h/2;f.moveTo(-x+r,-y);f.lineTo(x-r,-y);f.quadraticCurveTo(x,-y,x,-y+r);f.lineTo(x,y-r);f.quadraticCurveTo(x,y,x-r,y);f.lineTo(-x+r,y);f.quadraticCurveTo(-x,y,-x,y-r);f.lineTo(-x,-y+r);f.quadraticCurveTo(-x,-y,-x+r,-y);const g=new T.ExtrudeGeometry(f,{depth:d,bevelEnabled:true,bevelSize:b,bevelThickness:b,bevelSegments:8,curveSegments:24});g.translate(0,0,-d/2);return g};
const caraPlana=(w,h,z,mat)=>{const m=new T.Mesh(new T.PlaneGeometry(w,h),mat);m.position.z=z;return m};
const envuelto=(...m)=>{const I=new T.Group();I.add(...m);return I};
const caja=(g,x,y,w,h,r,c)=>{g.fillStyle=c;g.beginPath();g.roundRect(x,y,w,h,r);g.fill()};
const pesita=(g,x,y,k,c)=>{caja(g,x,y-7*k,100*k,14*k,5*k,c);for(const[a,h]of[[10,58],[26,84],[60,84],[76,58]])caja(g,x+a*k,y-h/2*k,13*k,h*k,5*k,c)};
function credencial(){const w=3.5,h=2.2;
 const t=lienzo(1400,880,(g,W,H)=>{const d=g.createLinearGradient(0,0,W,H);d.addColorStop(0,'#3f86f0');d.addColorStop(.55,'#1c57b8');d.addColorStop(1,'#0c2a5c');g.fillStyle=d;g.beginPath();g.roundRect(0,0,W,H,70);g.fill();
  g.save();g.clip();g.globalAlpha=.1;g.fillStyle='#fff';for(let i=0;i<5;i++){g.beginPath();g.moveTo(700+i*190,0);g.lineTo(790+i*190,0);g.lineTo(390+i*190,H);g.lineTo(300+i*190,H);g.fill()}g.restore();
  pesita(g,90,140,1.7,'#fff');g.fillStyle='#fff';g.textBaseline='alphabetic';g.font='900 190px Archivo';g.fillText('SOCIO',84,560);
  caja(g,90,650,330,104,52,'#c9f5d9');g.fillStyle='#0c5a2e';g.font='800 56px Archivo';g.fillText('ACTIVO',148,722);
  caja(g,1010,90,300,300,34,'#fff');g.fillStyle='#0c2a5c';const q=qrDatos,n=q.length,c=250/n;q.forEach((f,y)=>f.forEach((v,x)=>v&&g.fillRect(1035+x*c,115+y*c,c+.6,c+.6)));
  g.globalAlpha=.75;g.fillStyle='#fff';for(let i=0;i<4;i++)caja(g,790+i*135,690,108,20,10,'#fff')});
 return envuelto(new T.Mesh(losa(w-.06,h-.06,.17,.05),fisico('#2a68c9')),caraPlana(w,h,.058,new T.MeshPhysicalMaterial({map:t,transparent:true,roughness:.34,clearcoat:.8,clearcoatRoughness:.18})))}
const qrDatos=(()=>{const n=21,m=[...Array(n)].map(()=>Array(n).fill(0));for(let y=0;y<n;y++)for(let x=0;x<n;x++)m[y][x]=azar()>.52?1:0;const ojo=(a,b)=>{for(let y=-1;y<8;y++)for(let x=-1;x<8;x++){const Y=b+y,X=a+x;if(Y<0||X<0||Y>=n||X>=n)continue;const e=x<0||y<0||x>6||y>6;m[Y][X]=e?0:(x===0||y===0||x===6||y===6||(x>1&&x<5&&y>1&&y<5))?1:0}};ojo(0,0);ojo(n-7,0);ojo(0,n-7);return m})();
function qr(){const G=new T.Group(),n=21,c=.142;G.add(new T.Mesh(losa(3.5,3.5,.42,.34,.09),fisico('#f1f5fa',{roughness:.35})));
 const lista=[];qrDatos.forEach((f,y)=>f.forEach((v,x)=>v&&lista.push([x,y])));
 const g=new RoundedBoxGeometry(c*.97,c*.97,.3,3,.022);const ojo=(x,y)=>(x<7&&y<7)||(x>13&&y<7)||(x<7&&y>13);
 for(const[mat,sel]of[[fisico('#1f62cc',{clearcoat:.6}),true],[fisico('#141a22'),false]]){const l=lista.filter(p=>ojo(...p)===sel),m=new T.InstancedMesh(g,mat,l.length),M=new T.Matrix4();l.forEach(([x,y],i)=>m.setMatrixAt(i,M.makeTranslation((x-10)*c,(10-y)*c,sel?.4:.34)));G.add(m)}
 return envuelto(G)}
function monedas(){const una=()=>{const M=new T.Group();const r=1;
  M.add(torno([[0,.09],[.8,.09],[.84,.13],[.96,.13],[1,.1],[1,-.1],[.96,-.13],[.84,-.13],[.8,-.09],[0,-.09]],oro,160));
  const g=new T.BoxGeometry(.02,.19,.03),m=new T.InstancedMesh(g,oro,110),X=new T.Object3D();for(let i=0;i<110;i++){const a=i/110*Math.PI*2;X.position.set(Math.cos(a)*r,0,Math.sin(a)*r);X.rotation.y=-a;X.updateMatrix();m.setMatrixAt(i,X.matrix)}M.add(m);
  const t=lienzo(512,512,(c)=>{c.fillStyle='#7a4a06';c.textAlign='center';c.textBaseline='middle';c.font='900 230px Archivo';c.fillText('C$',256,268)});
  const l=new T.Mesh(new T.PlaneGeometry(1.6,1.6),new T.MeshStandardMaterial({map:t,transparent:true,roughness:.5,metalness:.4}));l.rotation.x=-Math.PI/2;l.position.y=.094;M.add(l);return M};
 const G=new T.Group();[[0,-.95,0,.1],[.09,-.68,.05,.9],[-.05,-.41,-.04,1.7],[.06,-.14,.03,.4]].forEach(([x,y,z,a])=>{const m=una();m.position.set(x,y,z);m.rotation.y=a;G.add(m)});
 const p=una();p.rotation.set(1.18,0,-.32,'ZXY');p.position.set(.35,1.12,.1);G.add(p);return envuelto(G)}
function termo(){const G=new T.Group();
 const vaso=torno([[0,-1.75],[.7,-1.75],[.77,-1.7],[.8,-1.6],[.98,1.02],[.98,1.1]],fisico('#1b5bc4',{roughness:.28,clearcoat:.7}),160);
 const t=lienzo(2048,1024,(g)=>{g.fillStyle='#fff';for(let i=0;i<7;i++){const y=170+i*100;caja(g,300,y,i%2?70:120,12,6,'#fff');if(!(i%2)){g.font='800 54px Archivo';g.textBaseline='middle';g.fillText(String(600-i*100),440,y+6)}}pesita(g,860,470,3.4,'#fff')});
 const et=new T.Mesh(new T.CylinderGeometry(.985,.842,2.3,160,1,true,-Math.PI*.62,Math.PI*1.24),new T.MeshStandardMaterial({map:t,transparent:true,roughness:.5}));et.position.y=-.28;
 const tapa=torno([[1.0,1.0],[1.07,1.03],[1.08,1.1],[1.08,1.46],[1.04,1.54],[.9,1.6],[0,1.63]],goma,160);
 const pico=torno([[0,0],[.3,0],[.3,.34],[.27,.4],[0,.42]],fisico('#e8edf3'));pico.position.set(-.42,1.58,0);
 const asa=new T.Mesh(new T.TorusGeometry(.4,.075,24,80,Math.PI),goma);asa.position.set(.38,1.56,0);
 G.add(vaso,et,tapa,pico,asa);return envuelto(G)}
function tarro(){const G=new T.Group();
 const cuerpo=torno([[0,-1.3],[1.12,-1.3],[1.2,-1.24],[1.22,-1.15],[1.22,.85],[1.17,.98],[1.02,1.05]],fisico('#15191f',{roughness:.36}),160);
 const t=lienzo(2400,900,(g,W,H)=>{const d=g.createLinearGradient(0,0,0,H);d.addColorStop(0,'#2f74de');d.addColorStop(1,'#123f8a');g.fillStyle=d;g.fillRect(0,0,W,H);g.globalAlpha=.14;g.fillStyle='#fff';for(let i=0;i<9;i++){g.beginPath();g.moveTo(i*300,0);g.lineTo(i*300+90,0);g.lineTo(i*300-210,H);g.lineTo(i*300-300,H);g.fill()}g.globalAlpha=1;g.fillStyle='#fff';g.textAlign='center';g.font='900 128px Archivo';g.fillText('PROTEÍNA',W/2,500);g.font='700 64px Archivo';g.fillText('VAINILLA  ·  1 KG',W/2,610);pesita(g,W/2-85,220,1.7,'#fff')});
 const et=new T.Mesh(new T.CylinderGeometry(1.226,1.226,1.55,160,1,true,-Math.PI,Math.PI*2),new T.MeshPhysicalMaterial({map:t,roughness:.4,clearcoat:.5}));et.position.y=-.2;
 const tapa=torno([[1.12,1.0],[1.2,1.02],[1.22,1.08],[1.22,1.48],[1.16,1.56],[1.0,1.58],[.96,1.54],[0,1.54]],goma,160);
 const e=new T.InstancedMesh(new T.BoxGeometry(.03,.36,.05),goma,90),X=new T.Object3D();for(let i=0;i<90;i++){const a=i/90*Math.PI*2;X.position.set(Math.cos(a)*1.225,1.28,Math.sin(a)*1.225);X.rotation.y=-a;X.updateMatrix();e.setMatrixAt(i,X.matrix)}
 G.add(cuerpo,et,tapa,e);return envuelto(G)}
function cronometro(){const G=new T.Group();
 const c=torno([[0,-.24],[1.3,-.24],[1.46,-.16],[1.52,0],[1.46,.2],[1.36,.27],[1.27,.27],[1.22,.17],[0,.17]],cromo,180);c.rotation.x=Math.PI/2;G.add(c);
 const t=lienzo(1024,1024,(g)=>{g.fillStyle='#f6f9fc';g.beginPath();g.arc(512,512,512,0,7);g.fill();g.translate(512,512);for(let i=0;i<60;i++){g.save();g.rotate(i*Math.PI/30);caja(g,i%5?-4:-9,-480,i%5?8:18,i%5?34:62,4,i%5?'#7b8896':'#10161d');g.restore()}g.fillStyle='#10161d';g.textAlign='center';g.textBaseline='middle';g.font='900 120px Archivo';[['60',0,-345],['15',345,0],['30',0,350],['45',-345,0]].forEach(p=>g.fillText(...p));g.strokeStyle='#1f62cc';g.lineWidth=34;g.beginPath();g.arc(0,0,228,-Math.PI/2,Math.PI*.42);g.stroke()});
 const f=new T.Mesh(new T.CircleGeometry(1.235,128),new T.MeshPhysicalMaterial({map:t,roughness:.4,clearcoat:.9,clearcoatRoughness:.08}));f.position.z=.18;G.add(f);
 const aguja=new T.Mesh(new T.BoxGeometry(.05,1.15,.03),fisico('#1f62cc'));aguja.geometry.translate(0,.4,0);aguja.rotation.z=-Math.PI*.92;aguja.position.z=.23;G.add(aguja);
 const eje=torno([[0,.05],[.09,.05],[.1,0]],cromo);eje.rotation.x=Math.PI/2;eje.position.z=.235;G.add(eje);
 const cuello=torno([[.17,0],[.17,.3]],cromo),boton=torno([[.27,.28],[.3,.32],[.3,.55],[.26,.6],[0,.6]],azul);cuello.position.y=boton.position.y=1.46;G.add(cuello,boton);
 for(const s of[-1,1]){const b=envuelto(torno([[.11,0],[.11,.2]],cromo),(()=>{const k=torno([[.18,.18],[.2,.21],[.2,.36],[.16,.4],[0,.4]],goma);return k})());b.position.set(s*1.06,1.06,0);b.rotation.z=-s*Math.PI/4;G.add(b)}
 G.position.y=-.25;return envuelto(G)}
const r=new T.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true});r.toneMapping=T.ACESFilmicToneMapping;document.body.append(r.domElement);
const sc=new T.Scene();sc.environment=new T.PMREMGenerator(r).fromScene(new RoomEnvironment(),.03).texture;sc.environmentIntensity=.75;
const luz=(c,i,x,y,z)=>{const l=new T.DirectionalLight(c,i);l.position.set(x,y,z);sc.add(l)};luz('#ffffff',2.6,3,5,4);luz('#5f9cff',5,-5,2,-4);luz('#8fbaff',3,5,-1,-4);luz('#4f86e8',1,0,-5,2);
const O={mancuerna,disco,rusa,credencial,qr,monedas,termo,tarro,cronometro};const cache={};
window.pinta=async(q,w,h,rot,dist,fov=24)=>{await document.fonts.load('900 40px Archivo');for(const k in cache)cache[k].visible=false;const o=cache[q]??=(()=>{const x=O[q]();sc.add(x);return x})();o.visible=true;o.rotation.set(...rot,'ZXY');
 r.setPixelRatio(1);r.setSize(w,h);const c=new T.PerspectiveCamera(fov,w/h,.1,100);c.position.z=dist;r.render(sc,c);return r.domElement.toDataURL('image/png')};
window.listo=true;
