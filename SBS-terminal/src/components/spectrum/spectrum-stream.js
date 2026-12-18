// HTTP 二进制流和 WebSocket JSON 文本帧的浏览器接收适配器。
import {createSpectrumViewer, createWaitingSpectrum} from './spectrum-viewer.js';

export function connectSpectrum(container, {baseURL = './', onError = console.error} = {}) {
  const controller = new AbortController();
  const base = new URL(baseURL, document.baseURI);
  let viewer;
  async function get(path) {
    const response = await fetch(new URL(path, base), {signal:controller.signal, cache:'no-store'});
    if (!response.ok) throw new Error(path+' 返回 HTTP '+response.status);
    return response;
  }
  async function run() {
    const meta = await (await get('axis')).json();
    const response = await get('frames');
    if (controller.signal.aborted) return;
    viewer = createSpectrumViewer(container, {
      frequencyKHz:meta.frequency, levelRange:meta.levelRange, fps:meta.fps,
      source:meta.source, simulated:meta.simulated === true
    });
    const reader = response.body.getReader();
    const packet = new Uint8Array(16 + meta.frequency.length * 8);
    const view = new DataView(packet.buffer);
    const samples = new Float64Array(meta.frequency.length);
    let used = 0;
    try {
      while (true) {
        const {value, done} = await reader.read();
        if (done) throw new Error(used ? '推送结束时有不完整帧' : '推送已结束');
        for (let offset = 0; offset < value.length;) {
          const n = Math.min(packet.length-used, value.length-offset);
          packet.set(value.subarray(offset,offset+n),used);
          used += n; offset += n;
          if (used === packet.length) {
            for (let i=0; i<samples.length; i++) samples[i] = view.getFloat64(16+i*8,true);
            viewer.pushFrame({sequence:view.getFloat64(0,true),timestampMs:view.getFloat64(8,true),amplitudes:samples});
            used = 0;
          }
        }
      }
    } finally { reader.releaseLock(); }
  }
  run().catch(error => {
    if (!controller.signal.aborted) { controller.abort(); onError(error); }
  });
  return () => {controller.abort();viewer?.destroy();};
}

// 每条 WebSocket 文本消息是一帧，data.currentFFT 为 [kHz, dB] 数组。
export function connectSpectrumWebSocket(container, {
  url, levelRange, fps = 10, source = '设备实时频谱',
  simulated = false, onError = console.error
} = {}) {
  const address = new URL(url, document.baseURI);
  const worker = new Worker(new URL('./spectrum-ws-worker.js', import.meta.url), {type:'module'});
  const control = document.createElement('label');
  const select = document.createElement('select');
  select.add(new Option('卫星信号接收链路','0'));
  select.add(new Option('终端信号接收链路','1'));
  select.disabled = true;
  control.append(' 通道 ',select);
  let revision = 0;
  let removeWaiting = createWaitingSpectrum(container,control);
  select.onchange = () => {
    const channelNo = Number(select.value);
    viewer?.destroy(); viewer = undefined; removeWaiting();
    removeWaiting = createWaitingSpectrum(container,control);
    worker.postMessage({channelNo,revision:++revision});
  };
  let viewer;
  worker.onerror = event => onError(new Error(event.message || 'WebSocket Worker 加载失败'));
  worker.onmessage = ({data}) => {
    try {
      if (typeof data.connected==='boolean') select.disabled=!data.connected;
      if (data.revision!=null && data.revision!==revision) return;
      if (data.error) throw new Error(data.error);
      if (data.frequencyKHz) {
        viewer = createSpectrumViewer(container, {
          frequencyKHz:data.frequencyKHz, levelRange, fps, source, simulated,channelControl:control
        });
        removeWaiting();
      } else if (viewer) {
        viewer.pushFrame(data.frame);
      }
    } catch (error) { onError(error); }
  };
  worker.postMessage(address.href);
  return () => {
    worker.onmessage = null;
    worker.onerror = null;
    worker.terminate();
    removeWaiting();
    viewer?.destroy();
  };
}
