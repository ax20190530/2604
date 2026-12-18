const onError = error => self.postMessage({error:error.message});
self.onmessage = ({data:url}) => {
  const socket = new WebSocket(url);
  let frequencies;
  let lastSequence = 0, lastTime = -Infinity;

  let channelNo = 0, revision = 0;
  socket.onopen = () => self.postMessage({connected:true});
  self.onmessage = ({data:command}) => {
    if (![0,1].includes(command?.channelNo) || socket.readyState !== WebSocket.OPEN) {
      onError(new Error('通道切换失败，连接未就绪或通道无效'));
      return;
    }
    socket.send(JSON.stringify({channelNo:command.channelNo}));
    channelNo = command.channelNo;
    revision = command.revision;
    frequencies = undefined; lastSequence = 0; lastTime = -Infinity;
  };
  socket.onmessage = ({data}) => {
    try {
      if (typeof data !== 'string') throw new TypeError('需要 JSON 文本帧');
      const msg = JSON.parse(data);
      const taggedChannel = msg?.channelNo ?? msg?.data?.channelNo;
      if (taggedChannel != null && taggedChannel !== channelNo) return;
      const points = msg?.data?.currentFFT;
      if (!points && (msg?.dataType === 0 || taggedChannel != null)) return;
      if (!Array.isArray(points) || points.length < 2) throw new RangeError('缺少有效的 data.currentFFT');
      if (frequencies && frequencies.length !== points.length) throw new RangeError('频率表已变化，请重新连接');
      const axis = frequencies ?? new Float64Array(points.length);
      const amplitudes = new Float64Array(points.length);
      for (let i = 0; i < points.length; i++) {
        const point = points[i];
        if (!Array.isArray(point) || !Number.isFinite(point[0]) || !Number.isFinite(point[1])) {
          throw new TypeError('无效频点，序号 '+(i+1));
        }
        if (frequencies && frequencies[i] !== point[0]) throw new RangeError('频率表已变化，请重新连接');
        if (!frequencies) axis[i] = point[0];
        amplitudes[i] = point[1];
      }
      const sequence = msg.sequence ?? lastSequence + 1;
      const timestampMs = msg.timestampMs ?? Math.max(Date.now(), lastTime);
      if (!Number.isSafeInteger(sequence) || sequence <= lastSequence ||
          !Number.isFinite(timestampMs) || !Number.isFinite(new Date(timestampMs).getTime()) || timestampMs < lastTime) {
        throw new RangeError('帧号或时间戳无效');
      }
      if (!frequencies) {
        if (!axis.every((v,i)=>i===0 || v>axis[i-1])) throw new RangeError('频率表需严格递增');
        frequencies = axis;
        self.postMessage({revision,frequencyKHz:axis});
      }
      self.postMessage({revision,frame:{sequence,timestampMs,amplitudes}}, [amplitudes.buffer]);
      lastSequence = sequence;
      lastTime = timestampMs;
    } catch (error) { onError(error); }
  };
  // 浏览器遇到网络错误后也会触发 close，统一在这里报告，避免重复提示。
  socket.onclose = ({code, reason}) => self.postMessage({connected:false,error:'WebSocket 已断开（'+code+'）'+(reason?'：'+reason:'')});
};
