'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('tunecloudConnect', {
  getState: () => ipcRenderer.invoke('connect:get-state'),
  testAndConnect: (payload) => ipcRenderer.invoke('connect:submit', payload),
  saveSettings: (patch) => ipcRenderer.invoke('desktop:update-config', patch),
  openExternal: (url) => ipcRenderer.invoke('desktop:open-external', url),
});
