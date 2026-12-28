const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('dayCoder', {
  getRuntimes: () => ipcRenderer.invoke('runtimes:status'),
  openFile: () => ipcRenderer.invoke('fs:openFile'),
  openFolder: () => ipcRenderer.invoke('fs:openFolder'),
  readFile: (p) => ipcRenderer.invoke('fs:readFile', p),
  saveFile: (opts) => ipcRenderer.invoke('fs:saveFile', opts),
  listDir: (dir) => ipcRenderer.invoke('fs:listDir', dir),
  createFileInDir: (opts) => ipcRenderer.invoke('fs:createFileInDir', opts),
  loadWorkspace: () => ipcRenderer.invoke('workspace:load'),
  saveWorkspace: (data) => ipcRenderer.invoke('workspace:save', data),
  runCode: (payload) => ipcRenderer.invoke('runner:run', payload),
  sendStdin: (line) => ipcRenderer.send('runner:stdin', line),
  stopRun: () => ipcRenderer.send('runner:stop'),
  openExternal: (url) => ipcRenderer.send('shell:openExternal', url),
  onTermData: (cb) => ipcRenderer.on('runner:data', (_e, payload) => cb(payload)),
  onRunDone: (cb) => ipcRenderer.on('runner:done', (_e, payload) => cb(payload)),
  winMinimize: () => ipcRenderer.send('win:minimize'),
  winMaximize: () => ipcRenderer.send('win:maximize'),
  winClose: () => ipcRenderer.send('win:close')
});
