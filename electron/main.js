// Scary Racers desktop shell: serves dist/ over an app:// origin (so fetch and storage work),
// opens full screen, and handles updates from GitHub Releases through electron-updater.
const {app,BrowserWindow,protocol,net,ipcMain,shell,screen}=require('electron');
const path=require('node:path');const {pathToFileURL}=require('node:url');
const {autoUpdater}=require('electron-updater');

protocol.registerSchemesAsPrivileged([{scheme:'app',privileges:{standard:true,secure:true,supportFetchAPI:true,stream:true}}]);
let win=null,comp=null,dualOn=true,updState={status:'idle'};
// Second monitor: show the companion view (map, standings, physics panel) full screen on it.
function updateCompanion(){
  if(!win||win.isDestroyed())return;
  const here=screen.getDisplayMatching(win.getBounds()),other=screen.getAllDisplays().find(d=>d.id!==here.id);
  if(!dualOn||!other){if(comp&&!comp.isDestroyed())comp.close();comp=null;return;}
  if(comp&&!comp.isDestroyed()){comp.setBounds(other.bounds);return;}
  comp=new BrowserWindow({x:other.bounds.x,y:other.bounds.y,width:other.bounds.width,height:other.bounds.height,frame:false,fullscreen:true,show:false,backgroundColor:'#0d0a18',autoHideMenuBar:true,title:'Scary Racers - second screen',focusable:true,skipTaskbar:true,webPreferences:{contextIsolation:true}});
  comp.loadURL('app://game/index.html#companion');comp.on('closed',()=>{comp=null;});
  comp.once('ready-to-show',()=>{comp.showInactive();if(win&&!win.isDestroyed())win.focus();});
}
function send(s){updState=s;if(win&&!win.isDestroyed())win.webContents.send('sr-update',s);}

function createWindow(){
  win=new BrowserWindow({width:1280,height:800,fullscreen:true,backgroundColor:'#0d0a18',autoHideMenuBar:true,title:'Scary Racers',
    webPreferences:{preload:path.join(__dirname,'preload.js'),contextIsolation:true,sandbox:false}});
  win.setMenuBarVisibility(false);
  win.loadURL('app://game/index.html');
  win.on('closed',()=>{if(comp&&!comp.isDestroyed())comp.close();});
  win.webContents.on('before-input-event',(e,i)=>{if(i.type==='keyDown'&&(i.key==='F11'||(i.alt&&i.key==='Enter'))){win.setFullScreen(!win.isFullScreen());e.preventDefault();}});
  win.webContents.setWindowOpenHandler(({url})=>{if(/^https?:/.test(url))shell.openExternal(url);return {action:'deny'};});
}

app.whenReady().then(()=>{
  const root=path.join(__dirname,'..','dist');
  protocol.handle('app',req=>{const u=new URL(req.url);let p=decodeURIComponent(u.pathname);if(p==='/'||!p)p='/index.html';
    const f=path.normalize(path.join(root,p));if(!f.startsWith(root))return new Response('Not found',{status:404});return net.fetch(pathToFileURL(f).toString());});
  createWindow();
  setTimeout(updateCompanion,1500);for(const ev of ['display-added','display-removed','display-metrics-changed'])screen.on(ev,()=>setTimeout(updateCompanion,500));
  autoUpdater.autoDownload=false;autoUpdater.autoInstallOnAppQuit=true;
  autoUpdater.on('checking-for-update',()=>send({status:'checking'}));
  autoUpdater.on('update-available',i=>send({status:'available',version:i.version,notes:typeof i.releaseNotes==='string'?i.releaseNotes:''}));
  autoUpdater.on('update-not-available',()=>send({status:'none'}));
  autoUpdater.on('download-progress',p=>send({status:'downloading',percent:Math.round(p.percent||0),version:updState.version}));
  autoUpdater.on('update-downloaded',i=>send({status:'ready',version:i.version}));
  autoUpdater.on('error',e=>send({status:'error',message:String(e&&e.message||e).slice(0,200)}));
  if(app.isPackaged)setTimeout(()=>autoUpdater.checkForUpdates().catch(()=>{}),4000);
});
ipcMain.handle('sr-update-get',()=>updState);
ipcMain.handle('sr-update-check',async()=>{if(!app.isPackaged){send({status:'none'});return;}try{await autoUpdater.checkForUpdates();}catch(e){send({status:'error',message:String(e.message||e)});}});
ipcMain.handle('sr-update-download',async()=>{try{await autoUpdater.downloadUpdate();}catch(e){send({status:'error',message:String(e.message||e)});}});
ipcMain.handle('sr-update-install',()=>{setImmediate(()=>autoUpdater.quitAndInstall(false,true));});
ipcMain.handle('sr-quit',()=>app.quit());
ipcMain.handle('sr-dual',(_e,on)=>{dualOn=!!on;updateCompanion();});
app.on('window-all-closed',()=>app.quit());
