const {contextBridge,ipcRenderer}=require('electron');
contextBridge.exposeInMainWorld('ScaryNative',{
  platform:'windows',
  version:require('../package.json').version,
  getUpdate:()=>ipcRenderer.invoke('sr-update-get'),
  checkUpdate:()=>ipcRenderer.invoke('sr-update-check'),
  downloadUpdate:()=>ipcRenderer.invoke('sr-update-download'),
  installUpdate:()=>ipcRenderer.invoke('sr-update-install'),
  onUpdate:cb=>ipcRenderer.on('sr-update',(_e,s)=>cb(s)),
  quit:()=>ipcRenderer.invoke('sr-quit'),
  setDual:on=>ipcRenderer.invoke('sr-dual',on)
});
