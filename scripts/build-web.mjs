// Builds dist/ from game/index.html for the desktop and Android apps:
// three.js and the fonts are bundled locally so the game runs offline, and the app version is stamped in.
import fs from 'node:fs';import path from 'node:path';import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..'),dist=path.join(root,'dist'),nm=path.join(root,'node_modules');
const pkg=JSON.parse(fs.readFileSync(path.join(root,'package.json'),'utf8'));
fs.rmSync(dist,{recursive:true,force:true});fs.mkdirSync(path.join(dist,'vendor'),{recursive:true});fs.mkdirSync(path.join(dist,'fonts'),{recursive:true});
let html=fs.readFileSync(path.join(root,'game','index.html'),'utf8');
const rep=(a,b)=>{if(!html.includes(a))throw new Error('build-web: missing '+a);html=html.split(a).join(b);};
rep('<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>','<script src="vendor/three.min.js"></script>');
html=html.replace(/<link rel="preconnect"[^>]*>\n?/g,'');
html=html.replace(/<link rel="stylesheet" href="https:\/\/fonts\.googleapis\.com[^"]*">/,'<link rel="stylesheet" href="fonts/fonts.css">');
fs.copyFileSync(path.join(nm,'three','build','three.min.js'),path.join(dist,'vendor','three.min.js'));
let css='';
for(const [pk,fam,ws] of [['pixelify-sans','Pixelify Sans',[400,500,600,700]],['lilita-one','Lilita One',[400]]]){
  for(const w of ws){const f=`${pk}-latin-${w}-normal.woff2`,src=path.join(nm,'@fontsource',pk,'files',f);
    fs.copyFileSync(src,path.join(dist,'fonts',f));css+=`@font-face{font-family:'${fam}';font-style:normal;font-weight:${w};font-display:swap;src:url(${f}) format('woff2')}\n`;}}
fs.writeFileSync(path.join(dist,'fonts','fonts.css'),css);
const head=`<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<script>window.SR_VERSION=${JSON.stringify(pkg.version)};window.SR_REPO="keithburgun/scaryracers";</script></head><body>
`;
fs.writeFileSync(path.join(dist,'index.html'),head+html+'\n</body></html>\n');
fs.cpSync(path.join(root,'game','music'),path.join(dist,'music'),{recursive:true});
console.log('Built dist/ for version',pkg.version);
