// 浏览器 ES 模块。每次挂载创建独立的图形、交互状态和历史缓冲。
const template = document.createElement("template");
template.innerHTML = `<style>
*{box-sizing:border-box}:host{display:block;background:#0c131c;color:#dbe7ec;font:15px system-ui,sans-serif}main{max-width:1440px;margin:auto;padding:30px clamp(14px,4vw,60px)}header,.bar,.axis{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}header{border-bottom:1px solid #344452;padding-bottom:19px}h1{font-size:28px;margin:0}h2{font-size:17px;margin:0}small,#status,.axis{color:#acc0cd}section{background:#101d28;border:1px solid #2a404e;margin:16px 0;border-radius:10px;padding:18px}button{background:#203744;color:#edfaff;border:1px solid #46616d;border-radius:5px;padding:7px 14px;cursor:pointer}canvas{display:block;width:100%;height:clamp(200px,36vh,390px);touch-action:none;cursor:crosshair}#water{height:clamp(105px,18vh,180px)}.axis,output,#stats{font:13px ui-monospace,monospace;font-variant-numeric:tabular-nums}#stats{color:#66dfce;margin:18px 0}output{display:block;min-height:20px;color:#a4eee0}.legend{display:inline-block;width:72px;height:8px;background:linear-gradient(90deg,#112239,#247680,#65cc96,#ffe895)}.plot{position:relative}#brush{position:absolute;top:8px;bottom:26px;background:#7de9d826;border-inline:1px solid #7de9d8;pointer-events:none}.small-tip{ font-size: 11px;margin-right:10px}.mark-calss{display: flex;align-items: center;gap:10px;margin-bottom: 5px;}

.legend{background:linear-gradient(90deg,hsl(215 48% 11%),hsl(133 62% 43%),hsl(50 76% 75%))}
small label{margin-right:12px;white-space:nowrap}input{accent-color:currentColor}#readout,.measure,#markText{margin-top:9px;line-height:1.65}.measure{color:#cddceb}.measure:empty,#markText:empty{display:none}

#water{height:clamp(220px,27vh,330px)}
.card{position:absolute;z-index:1;pointer-events:none;background:#0b1926f5;color:#e0ecee;border:1px solid #568e92;border-radius:5px;padding:5px 8px;font:11px/1.4 ui-monospace,monospace;white-space:pre;max-width:100%;margin:0}
.card[hidden]{display:none}#markText{display:flex;gap:6px;flex-wrap:wrap}#markText>div{display:flex;align-items:center;gap:12px;justify-content:space-between;border-top:1px solid #30424f;padding:4px 0}#markText button,#batch button{font-size:11px;line-height:16px;padding:1px 5px;border-radius:4px}
button:disabled{opacity:.45;cursor:default}#markText label{display:flex;align-items:center;gap:3px}#batch{margin-top:5px}section{margin:4px 0;padding-block:10px}#tip{z-index:2;color:#fff1a5}#readout:empty{display:none}
:host{width:100%;height:var(--spectrum-height,640px);min-width:0}
main{display:flex;flex-direction:column;gap:4px;height:100%;max-width:none;margin:0;padding:0;overflow:auto}
section{display:flex;flex:3 0 auto;flex-direction:column;gap:3px;margin:0;min-width:0}
#waterPanel{flex:2 0 auto}#waterPanel[hidden]{display:none}
.plot{min-height:100px;flex:1 0 100px}
.plot canvas,.plot #water{position:absolute;inset:0;width:100%;height:100%}
.waiting .plot::before {
  content: ''; position: absolute; inset: 12px 17px 26px 70px;
  border: 1px solid #263946; pointer-events: none;
  background-image: linear-gradient(to right, #263946 1px, transparent 1px),
                    linear-gradient(to bottom, #263946 1px, transparent 1px);
  background-size: 10% 10%;
}
</style>
<main>
<section><div><div class="bar"><h2>实时频谱图</h2><div><small class="small-tip">点击添加 Mark（最多 5 条） · 拖动轴刻度平移 · 框外单击取消测量 · 拖框测量 · Alt + 拖选缩放</small><button id="toggleWater" aria-controls="waterPanel" aria-expanded="true">隐藏瀑布图</button> <button id="reset">复位双轴</button></div></div><small id="curves"></small><small id="readout"></small><div class="mark-calss"><div id="markText"></div><div id="batch" hidden><button id="deleteChosen" disabled>删除所选</button> <button id="deleteAll">清空 Mark</button></div></div><div class="axis"><span>幅度（dB）</span><span>频率（MHz）</span></div></div><div class="plot"><canvas id="line"></canvas><output class="card" id="lineResult" hidden></output><output class="card" id="tip" hidden></output></div></section>
<section id="waterPanel"><div class="bar"><h2>实时瀑布图</h2><small>弱 <i class="legend"></i> 强</small></div><div class="plot"><canvas id="water"></canvas><output class="card" id="waterResult" hidden></output></div><div class="axis"><span>本地时间 · 最新帧在顶部 · 最近 30 秒</span><span>频率（MHz）</span></div></section></main>`;

// WebSocket 尚未收到频率表时，先使用同一份布局预留绘图区。
export function createWaitingSpectrum(container, channelControl) {
  const host = document.createElement('div');
  const root = host.attachShadow({mode:'open'});
  root.append(template.content.cloneNode(true));
  root.querySelector('main').classList.add('waiting');
  root.querySelectorAll('button').forEach(button => button.disabled = true);
  for (const [name, color] of [['当前','#ffe33b'],['最大保持','#ff7497'],['最小保持','#65b6ff'],['平均保持','#70dea6']]) {
    const label=document.createElement('label'), input=document.createElement('input');
    input.type='checkbox'; input.disabled=true; input.checked=name==='当前';
    label.style.color=color; label.append(input,name); root.getElementById('curves').append(label);
  }
  if(channelControl)root.getElementById('reset').after(channelControl);
  container.append(host);
  return () => host.remove();
}

export function createSpectrumViewer(container, {
  frequencyKHz, levelRange, fps = 10, channelControl
} = {}) {
  if (!(container instanceof HTMLElement)) throw new TypeError('需要有效的挂载元素');
  const frequencies = Float64Array.from(frequencyKHz ?? [], value => value / 1000);
  if (frequencies.length < 2 || !frequencies.every((value, i) =>
      Number.isFinite(value) && (i === 0 || value > frequencies[i-1]))) {
    throw new RangeError('频率表至少需要两个严格递增的有限数值（kHz）');
  }
  if (!Number.isFinite(fps) || fps <= 0) throw new RangeError('fps 必须大于 0');
  if (levelRange != null && (levelRange.length !== 2 || !levelRange.every(Number.isFinite) || levelRange[0] >= levelRange[1])) {
    throw new RangeError('levelRange 必须为递增的两个有限 dB 值');
  }
  const fixedRange = levelRange == null ? null : Array.from(levelRange);
  const host = document.createElement('div');
  const root = host.attachShadow({mode:'open'});
  root.append(template.content.cloneNode(true));
  if(channelControl)root.getElementById('reset').after(channelControl);
  container.append(host);
  let destroyed = false, lastSequence = 0;
  const el = id => root.getElementById(id);
  const line = el('line'), water = el('water');
  let history = [], lo = 0, hi = frequencies.length-1, drag = null, groups = [], floor, ceiling, fullFloor, fullCeiling;
  const margins = {left:70,right:17,top:12,bottom:26};
  function surface(canvas) {
    const w=canvas.clientWidth,h=canvas.clientHeight,d=devicePixelRatio;
    if(canvas.width!==Math.round(w*d)||canvas.height!==Math.round(h*d)){
      canvas.width=Math.round(w*d);canvas.height=Math.round(h*d);
    }
    const ctx=canvas.getContext('2d');ctx.setTransform(d,0,0,d,0,0);ctx.clearRect(0,0,w,h);
    const x=margins.left,y=margins.top,width=Math.max(1,Math.floor(w-x-margins.right)),height=h-y-margins.bottom;
    return {ctx,x,y,width,height};
  }
  function partition(p,a) {
    const span=frequencies[hi]-frequencies[lo];
    const cols=[];
    for(let i=lo;i<=hi;i++){
      const column=Math.min(p.width-1,Math.floor((frequencies[i]-frequencies[lo])/span*p.width));
      let g=cols.at(-1);
      if(!g||g.column!==column){g={column,start:i,end:i,min:i,max:i};cols.push(g);}
      g.end=i;

      if(a[i]<a[g.min])g.min=i;
      if(a[i]>a[g.max])g.max=i;
    }
    return cols;
  }
  function axes(p,amps){
    const {ctx,x,y,width,height}=p;ctx.font='11px monospace';ctx.fillStyle='#9aafbb';ctx.strokeStyle='#263946';ctx.lineWidth=1;
    const start=frequencies[lo], span=frequencies[hi]-start, step=span/10;
    for(let k=0;k<=10;k++){
      const tick=k===10?frequencies[hi]:start+k*step;
      const px=x+k*width/10, py=y+k*height/10;
      if(k===0 || k===10 || (width>=740 || k%2===0)){
        ctx.textAlign=k===0?'left':k===10?'right':'center';
        const decimals=k===0||k===10?7:Math.min(7,Math.max(0,-Math.floor(Math.log10(step))));
        const label=String(+tick.toFixed(decimals));
        if(k===0 || k===10 || (px-x>ctx.measureText(String(start)).width+12 && x+width-px>ctx.measureText(String(frequencies[hi])).width+12))ctx.fillText(label,px,y+height+17);
      }
      if(amps){
        ctx.beginPath();ctx.moveTo(px,y);ctx.lineTo(px,y+height);ctx.moveTo(x,py);ctx.lineTo(x+width,py);ctx.stroke();
        if(k%2===0){ctx.textAlign='right';ctx.fillText((ceiling-k*(ceiling-floor)/10).toFixed(ceiling-floor<1?3:1),x-6,py+4);}
      }
    }
  }
  let count=0, highest, lowest, average, nextMark=1;
  const marks=new Map(), selections=new Map();
  function addMark(index){
    if(marks.has(index))return;
    if(marks.size>=5){el('readout').textContent='已达 5 条 Mark 上限，删除一条后可继续添加。';return;}
    const id=nextMark++,label=document.createElement('label'),check=document.createElement('input'),remove=document.createElement('button');
    check.type='checkbox';check.setAttribute('aria-label','选择 M'+id);check.onchange=updateBatch;
    remove.textContent='删除 M'+id;remove.onclick=()=>deleteMarks([index]);
    label.append(check,'M'+id);el('markText').append(label,remove);
    marks.set(index,{id,check,label,remove});updateBatch();
  }
  function updateBatch(){
    el('batch').hidden=marks.size===0;
    el('deleteChosen').disabled=![...marks.values()].some(m=>m.check.checked);
  }
  function deleteMarks(indices){
    for(const index of indices){
      const m=marks.get(index);m.label.remove();m.remove.remove();marks.delete(index);
    }
    if(marks.size<5)el('readout').textContent='';
    if(marks.size===0)nextMark=1;
    updateBatch();draw();
  }
  el('deleteChosen').onclick=()=>deleteMarks([...marks.keys()].filter(i=>marks.get(i).check.checked));
  el('deleteAll').onclick=()=>deleteMarks([...marks.keys()]);
  el('toggleWater').onclick=()=>{
    const panel=el('waterPanel');panel.hidden=!panel.hidden;
    el('toggleWater').textContent=panel.hidden?'显示瀑布图':'隐藏瀑布图';
    el('toggleWater').setAttribute('aria-expanded',String(!panel.hidden));draw();
  };
  const series=[['当前','#ffe33b'],['最大保持','#ff7497'],['最小保持','#65b6ff'],['平均保持','#70dea6']];
  const switches=series.map(([name,color])=>{
    const label=document.createElement('label'), input=document.createElement('input');
    input.type='checkbox';input.checked=name==='当前';input.onchange=draw;label.style.color=color;
    label.append(input,name);el('curves').append(label);return input;
  });
  function accumulate(v){
    count++;
    if(count===1){highest=v.slice();lowest=v.slice();average=v.slice();return;}
    for(let i=0;i<v.length;i++){
      highest[i]=Math.max(highest[i],v[i]);lowest[i]=Math.min(lowest[i],v[i]);
      average[i]+=(v[i]-average[i])/count;
    }
  }
  function nearest(f){
    let a=lo,b=hi;
    while(a<b){const m=(a+b)>>1;if(f>(frequencies[m]+frequencies[m+1])/2)a=m+1;else b=m;}
    return a;
  }
  const fmt=v=>String(+v.toFixed(7));
  // 预先计算每 16 个点的峰值，平移时只需精查像素列两端的零散点。
  const blocks=new WeakMap(),stripes=new WeakMap();
  let mapping=null;
  const palette=Array.from({length:256},(_,i)=>{
    const t=i/255;
    const l=(11+64*t)/100,h=(215-165*t)/30,s=(48+28*t)/100;
    return [0,8,4].map(n=>{
      const k=(n+h)%12;
      return Math.round(255*(l-s*Math.min(l,1-l)*Math.max(-1,Math.min(k-3,9-k,1))));
    });
  });
  function stripeFor(values,w){
    const key=[lo,hi,w.width,fullFloor,fullCeiling].join('/');
    if(mapping?.key!==key){
      const ranges=partition(w,values);
      mapping={key,ranges:ranges.map((g,j)=>[g.start,g.end,
        j===0?0:Math.round((ranges[j-1].column+g.column)/2),
        j===ranges.length-1?w.width:Math.round((g.column+ranges[j+1].column)/2)])};
    }
    let entry=stripes.get(values);
    if(entry?.key===key)return entry.canvas;
    let maxima=blocks.get(values);
    if(!maxima){
      maxima=new Float64Array(Math.ceil(values.length/16)).fill(-Infinity);
      for(let i=0;i<values.length;i++)maxima[i>>4]=Math.max(values[i],maxima[i>>4]);
      blocks.set(values,maxima);
    }
    if(!entry){entry={canvas:document.createElement('canvas')};entry.canvas.height=1;stripes.set(values,entry);}
    if(entry.canvas.width!==w.width)entry.canvas.width=w.width;
    const ctx=entry.canvas.getContext('2d'),image=ctx.createImageData(w.width,1);
    for(const [start,end,left,right] of mapping.ranges){
      let i=start,max=-Infinity;
      while(i<=end && (i&15))max=Math.max(max,values[i++]);
      while(i+15<=end){max=Math.max(max,maxima[i>>4]);i+=16;}
      while(i<=end)max=Math.max(max,values[i++]);
      const rgb=palette[Math.max(0,Math.min(255,Math.round(255*(max-fullFloor)/(fullCeiling-fullFloor))))];
      for(let x=left;x<right;x++){
        const o=4*x;image.data[o]=rgb[0];image.data[o+1]=rgb[1];image.data[o+2]=rgb[2];image.data[o+3]=255;
      }
    }
    ctx.putImageData(image,0,0);entry.key=key;return entry.canvas;
  }
  let hover=null;
  function showTip(){
    const tip=el('tip');tip.hidden=true;
    if(!hover||pan||drag||!history.length)return;
    const x=hover.x,y=hover.y,width=line.clientWidth,height=line.clientHeight;
    if(x<margins.left||x>width-margins.right||y<margins.top||y>height-margins.bottom)return;
    const ratio=(x-margins.left)/(width-margins.left-margins.right);
    const i=nearest(frequencies[lo]+ratio*(frequencies[hi]-frequencies[lo]));
    tip.textContent='频点序号 '+(i+1)+'  '+fmt(frequencies[i])+' MHz\n'+fmt(history[0].values[i])+' dB';
    tip.hidden=false;
    tip.style.left=Math.max(0,x+12+tip.offsetWidth<width?x+12:x-12-tip.offsetWidth)+'px';
    tip.style.top=Math.max(0,y+12+tip.offsetHeight<height?y+12:y-12-tip.offsetHeight)+'px';
  }
  line.onpointerleave=()=>{hover=null;showTip();};
  function draw(){
    if(!history.length)return;
    const p=surface(line),v=history[0].values;
    const x=i=>p.x+p.width*(frequencies[i]-frequencies[lo])/(frequencies[hi]-frequencies[lo]);
    const y=val=>p.y+p.height*(ceiling-val)/(ceiling-floor);
    axes(p,true);groups=partition(p,v);showTip();
    const ctx=p.ctx;ctx.save();ctx.beginPath();ctx.rect(p.x,p.y,p.width,p.height);ctx.clip();
    const curves=[v,highest,lowest,average];
    for(const n of [1,2,3,0]){
      if(!switches[n].checked)continue;
      const values=curves[n], cols=n===0?groups:partition(p,values);
      ctx.beginPath();ctx.strokeStyle=series[n][1];
      for(const g of cols){
        for(const i of [g.start,Math.min(g.min,g.max),Math.max(g.min,g.max),g.end])ctx.lineTo(x(i),y(values[i]));
      }
      ctx.stroke();
      if(n===0 && hi-lo<p.width/5){ctx.fillStyle=series[n][1];for(let i=lo;i<=hi;i++)ctx.fillRect(x(i)-1.5,y(v[i])-1.5,3,3);}
    }
    let labelRow=0;
    for(const [index,{id}] of marks){
      const visible=lo<=index&&index<=hi;
      if(visible){
        const mx=x(index),my=y(v[index]);ctx.strokeStyle='#041222';ctx.lineWidth=4;ctx.fillStyle='#3af3ff';
        ctx.beginPath();ctx.moveTo(mx,p.y);ctx.lineTo(mx,p.y+p.height);ctx.stroke();
        ctx.strokeStyle=ctx.fillStyle;ctx.lineWidth=2;ctx.stroke();
        ctx.beginPath();ctx.arc(mx,my,3,0,2*Math.PI);ctx.fill();
        const caption='M'+id+'  '+fmt(frequencies[index])+' MHz  '+fmt(v[index])+' dB';
        ctx.font='12px monospace';
        const width=ctx.measureText(caption).width+10;
        const left=Math.max(p.x,Math.min(mx+4,p.x+p.width-width));
        const top=p.y+3+labelRow++*20;
        ctx.fillStyle='#142330';ctx.fillRect(left,top,width,18);
        ctx.fillStyle='#3af3ff';ctx.textAlign='left';ctx.fillText(caption,left+5,top+13);
      }
    }
    ctx.restore();
    const rows=drag?.canvas===water?drag.rows:history;
    drawSelection(line,p,rows);
    if(!el('waterPanel').hidden){
      const w=surface(water);axes(w,false);
      for(const row of rows){
        const age=(rows[0].time-row.time)/1000, top=Math.floor(age*w.height/30);
        const bottom=Math.min(w.height,Math.ceil((age+row.duration/1000)*w.height/30));
        if(bottom>top)w.ctx.drawImage(stripeFor(row.values,w),w.x,w.y+top,w.width,bottom-top);
      }
      w.ctx.font='11px monospace';w.ctx.textAlign='right';w.ctx.fillStyle='#aec2cd';
      for(let age=0;age<=30;age+=5){
        const py=w.y+age*w.height/30;
        w.ctx.fillText(clockLabel(rows[0].time-age*1000),w.x-7,py+3);
      }
      drawSelection(water,w,rows);
    }
    if(drag){
      const c=drag.canvas.getContext('2d'),a=drag.a,b=drag.b;
      c.fillStyle='#6ae0d22b';c.strokeStyle='#85e7d9';c.fillRect(a.x,a.y,b.x-a.x,b.y-a.y);c.strokeRect(a.x,a.y,b.x-a.x,b.y-a.y);
    }
  }
  function position(canvas,e){
    const r=canvas.getBoundingClientRect(),width=canvas.clientWidth-margins.left-margins.right,height=canvas.clientHeight-margins.top-margins.bottom;
    const u=Math.max(0,Math.min(1,(e.clientX-r.left-margins.left)/width));
    const t=Math.max(0,Math.min(1,(e.clientY-r.top-margins.top)/height));
    return {x:margins.left+u*width,y:margins.top+t*height,f:frequencies[lo]+u*(frequencies[hi]-frequencies[lo]),level:ceiling-t*(ceiling-floor),age:30000*t};
  }
  function pickPoint(point){
    const g=groupAt(point.x-margins.left),v=history[0].values;
    let best=g.start;
    for(let i=g.start+1;i<=g.end;i++)if(Math.abs(v[i]-point.level)<Math.abs(v[best]-point.level))best=i;
    return best;
  }
  const clockLabel=ms=>new Date(ms).toLocaleTimeString('en-GB',{hour12:false});
  function drawSelection(canvas,p,rows){
    const sel=selections.get(canvas);
    if(!sel)return;
    const card=el(canvas===line?'lineResult':'waterResult');
    const x=f=>p.x+(f-frequencies[lo])*p.width/(frequencies[hi]-frequencies[lo]);
    const y=point=>p.y+p.height*(canvas===line?(ceiling-point.level)/(ceiling-floor):point.age/30000);
    const left=Math.max(p.x,Math.min(x(sel.a.f),x(sel.b.f))),right=Math.min(p.x+p.width,Math.max(x(sel.a.f),x(sel.b.f)));
    const top=Math.max(p.y,Math.min(y(sel.a),y(sel.b))),bottom=Math.min(p.y+p.height,Math.max(y(sel.a),y(sel.b)));
    card.hidden=right<left||bottom<top;
    if(card.hidden)return;
    const ctx=p.ctx;ctx.fillStyle='#6ae0d223';ctx.strokeStyle='#86eddb';
    ctx.fillRect(left,top,right-left,bottom-top);ctx.strokeRect(left,top,right-left,bottom-top);
    const content=measurement(sel,rows);
    if(card.textContent!==content)card.textContent=content;
    const cw=card.offsetWidth,ch=card.offsetHeight,edge=p.x+p.width;
    const cx=right+6+cw<=edge?right+6:left-6-cw>=p.x?left-6-cw:Math.max(0,Math.min(left,edge-cw));
    let cy=top;
    if(cx<right&&cx+cw>left){if(bottom+6+ch<=p.y+p.height)cy=bottom+6;else if(top-6-ch>=p.y)cy=top-6-ch;}
    card.style.left=cx+'px';card.style.top=Math.max(0,Math.min(cy,canvas.clientHeight-ch))+'px';
  }
  function measurement(sel,rows){
    const {canvas,a,b,indices}=sel;
    let levels=[a.level,(a.level+b.level)/2,b.level], span=Math.abs(a.level-b.level);
    if(canvas===water){
      const times=[a.age,(a.age+b.age)/2,b.age].map(age=>rows[0].time-age);
      const rowAt=t=>rows.find(r=>r.time>=t && r.time-r.duration<t);
      levels=times.map((t,j)=>rowAt(t)?.values[indices[j]]);
      let min=Infinity,max=-Infinity;
      const seen=new Set();
      for(const r of rows){
        if(r.time<Math.min(...times)||r.time-r.duration>Math.max(...times)||seen.has(r.values))continue;
        seen.add(r.values);
        for(let i=Math.min(indices[0],indices[2]);i<=Math.max(indices[0],indices[2]);i++){
          min=Math.min(min,r.values[i]);max=Math.max(max,r.values[i]);
        }
      }
      span=max>=min?max-min:undefined;
    }
    const level=v=>v===undefined?'无数据':fmt(v)+' dB';
    const freq=indices.map(i=>fmt(frequencies[i])+' MHz');
    const lines=['开始频点 '+freq[0]+'   开始电平 '+level(levels[0]),
                 '中心频点 '+freq[1]+'   中心电平 '+level(levels[1]),
                 '结束频点 '+freq[2]+'   结束电平 '+level(levels[2]),
                 '频率范围 '+fmt(Math.abs(frequencies[indices[2]]-frequencies[indices[0]]))+' MHz   电平范围 '+level(span)];
    if(canvas===water)lines.unshift(clockLabel(rows[0].time-a.age)+' → '+clockLabel(rows[0].time-b.age));
    return lines.join('\n');

  }
  function clearSelection(canvas){
    selections.delete(canvas);
    el(canvas===line?'lineResult':'waterResult').hidden=true;
  }
  function dismissOutside(canvas,point){
    let cleared=false;
    for(const [owner,{a,b}] of selections){
      const between=(n,x,y)=>n>=Math.min(x,y)&&n<=Math.max(x,y);
      const vertical=owner===line?'level':'age';
      if(owner===canvas && between(point.f,a.f,b.f) && between(point[vertical],a[vertical],b[vertical]))continue;
      clearSelection(owner);cleared=true;
    }
    return cleared;
  }
  root.addEventListener('click',e=>{
    if(e.target===line || e.target===water || !selections.size)return;
    for(const owner of selections.keys())clearSelection(owner);
    draw();
  });
  function groupAt(px){
    let left=0,right=groups.length-1;
    while(left<right){const mid=(left+right)>>1;if(px>(groups[mid].column+groups[mid+1].column)/2)left=mid+1;else right=mid;}
    return groups[left];
  }
  let pan=null;
  function axisAt(canvas,e){
    const r=canvas.getBoundingClientRect(),x=e.clientX-r.left,y=e.clientY-r.top;
    if(y>=r.height-margins.bottom && x>=margins.left && x<=r.width-margins.right)return 'x';
    if(canvas===line && x<margins.left && y>=margins.top && y<=r.height-margins.bottom)return 'y';
    return null;
  }
  function moveAxis(e){
    const {canvas,axis,startX,startY,low,high,min,max}=pan;
    if(axis==='x'){
      const span=high-low, width=canvas.clientWidth-margins.left-margins.right;
      lo=Math.max(0,Math.min(frequencies.length-1-span,low-Math.round((e.clientX-startX)*span/width)));
      hi=lo+span;
    }else{
      const span=max-min,height=canvas.clientHeight-margins.top-margins.bottom;
      floor=Math.max(fullFloor,Math.min(fullCeiling-span,min+(e.clientY-startY)*span/height));
      ceiling=floor+span;
    }
    draw();
  }
  for(const canvas of [line,water]){
    canvas.onpointerdown=e=>{
      if(!groups.length||e.button!==0||drag||pan)return;
      const axis=axisAt(canvas,e);
      if(axis){
        pan={canvas,axis,id:e.pointerId,startX:e.clientX,startY:e.clientY,low:lo,high:hi,min:floor,max:ceiling};
        canvas.setPointerCapture(e.pointerId);return;
      }
      const a=position(canvas,e);
      drag={canvas,a,b:a,rows:canvas===water?history.slice():[],zoom:e.altKey};
      canvas.setPointerCapture(e.pointerId);
    };
    canvas.onpointermove=e=>{
      if(!groups.length)return;
      if(canvas===line){const r=line.getBoundingClientRect();hover={x:e.clientX-r.left,y:e.clientY-r.top};showTip();}
      if(pan){if(pan.canvas===canvas&&pan.id===e.pointerId)moveAxis(e);return;}
      const axis=axisAt(canvas,e);
      canvas.style.cursor=axis==='x'?'ew-resize':axis==='y'?'ns-resize':'crosshair';
      if(axis&&!drag)return;
      const b=position(canvas,e);
      if(drag?.canvas===canvas){drag.b=b;draw();return;}

    };
    canvas.onpointerup=e=>{
      if(pan?.canvas===canvas && pan.id===e.pointerId){moveAxis(e);pan=null;return;}
      if(drag?.canvas!==canvas)return;
      const sel=drag;sel.b=position(canvas,e);drag=null;
      if(Math.hypot(sel.b.x-sel.a.x,sel.b.y-sel.a.y)<4){
        const cleared=dismissOutside(canvas,sel.b);
        if(!cleared && canvas===line && !selections.has(line))addMark(pickPoint(sel.b));
      }else if(sel.zoom){
        const a=nearest(Math.min(sel.a.f,sel.b.f)),b=nearest(Math.max(sel.a.f,sel.b.f));if(a<b){lo=a;hi=b;}
      }else{
        const {a,b}=sel;
        selections.set(canvas,{canvas,a,b,indices:[a.f,(a.f+b.f)/2,b.f].map(nearest)});
      }
      draw();
    };
    canvas.onpointercancel=()=>{pan=null;drag=null;draw();};
  }
  function wheelZoom(e){
    if(!groups.length||drag||pan)return;
    e.preventDefault();
    const box=e.currentTarget.getBoundingClientRect();
    const px=e.clientX-box.left, py=e.clientY-box.top;
    const delta=(e.deltaY||e.deltaX)*(e.deltaMode===1?16:e.deltaMode===2?box.height:1);
    if(!delta)return;
    const factor=Math.exp(Math.max(-1,Math.min(1,delta*0.003)));
    const clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
    if(e.currentTarget===line && (px<margins.left || e.shiftKey)){
      const ratio=clamp((py-margins.top)/(box.height-margins.top-margins.bottom),0,1);
      const span=ceiling-floor, next=clamp(span*factor,0.1,fullCeiling-fullFloor);
      ceiling=clamp(ceiling-ratio*span+ratio*next,fullFloor+next,fullCeiling);
      floor=ceiling-next;
    }else{
      const ratio=clamp((px-margins.left)/(box.width-margins.left-margins.right),0,1);
      const span=hi-lo, last=frequencies.length-1;
      const next=clamp(factor<1?Math.floor(span*factor):Math.ceil(span*factor),1,last);
      lo=clamp(Math.round(lo+ratio*(span-next)),0,last-next);hi=lo+next;
    }
    draw();
    if(e.currentTarget===line && px>=margins.left)line.onpointermove(e);
  }
  for(const canvas of [line,water])canvas.addEventListener('wheel',wheelZoom,{passive:false});
  el('reset').onclick=()=>{floor=fullFloor;ceiling=fullCeiling;lo=0;hi=frequencies.length-1;draw();el('readout').textContent='';};
  const observer = new ResizeObserver(draw);
  observer.observe(host);
  observer.observe(line);
  observer.observe(water);
  function pushFrame({sequence, timestampMs, amplitudes}) {
    if (destroyed) throw new Error('组件已销毁');
    if (!Number.isSafeInteger(sequence) || sequence <= lastSequence ||
        !Number.isFinite(timestampMs) || !Number.isFinite(new Date(timestampMs).getTime()) ||
        (history.length && timestampMs < history[0].time)) {
      throw new RangeError('帧号需从正整数递增，时间戳需有效且不可倒退');
    }
    if (amplitudes?.length !== frequencies.length) throw new RangeError('幅度个数与频率表不一致');
    const values = Float64Array.from(amplitudes);
    let frameMin = Infinity, frameMax = -Infinity;
    for (let i = 0; i < values.length; i++) {
      if (!Number.isFinite(values[i])) throw new RangeError('幅度含非有限数值');
      if (!fixedRange) {
        frameMin = Math.min(frameMin, values[i]);
        frameMax = Math.max(frameMax, values[i]);
      }
    }
    if (fixedRange && !count) {
      [floor, ceiling] = [fullFloor, fullCeiling] = fixedRange;
    } else if (!fixedRange) {
      const follow = !count || (floor === fullFloor && ceiling === fullCeiling);
      const padding = Math.max(1, (frameMax - frameMin) * 0.05);
      if (!count || frameMin < fullFloor) fullFloor = Math.floor(frameMin - padding);
      if (!count || frameMax > fullCeiling) fullCeiling = Math.ceil(frameMax + padding);
      if (follow) { floor = fullFloor; ceiling = fullCeiling; }
    }
    const period = 1000 / fps;
    const interval = history.length ? timestampMs - history[0].time : period;
    const continuous = sequence === lastSequence + 1 && interval <= 1.5 * period;
    const duration = continuous ? interval : Math.min(interval, period);
    lastSequence = sequence;
    accumulate(values);
    history.unshift({time:timestampMs, duration, values});
    history = history.filter(row => timestampMs - row.time < 30000);
    draw();
  }
  function destroy() {
    if (destroyed) return;
    destroyed = true;
    observer.disconnect();
    history = []; groups = []; highest = lowest = average = null; drag = pan = mapping = null;
    marks.clear(); selections.clear(); host.remove(); root.replaceChildren();
  }
  return {pushFrame, destroy};
}
