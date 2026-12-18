<template>
  <SpectrumViewer ref="chart" :initial-water-visible="initialWaterVisible" :options="options" :width="width" :height="height">
    <template #channel>
      <label class="channel">
        <select aria-label="接收通道" :value="channelNo" :disabled="!connected" @change="selectChannel(Number($event.target.value))">
          <option :value="0">卫星信号接收链路</option>
          <option :value="1">终端信号接收链路</option>
        </select>
      </label>
    </template>
  </SpectrumViewer>
</template>

<script setup>
import {ref, shallowRef, watch, onMounted, onBeforeUnmount} from 'vue'
import SpectrumViewer from './SpectrumViewer.vue'

const props = defineProps({
  initialWaterVisible: {type: Boolean, default: true},
  url: {type: String, required: true},
  fps: {type: Number, default: 1},
  levelRange: Array,
  width: {type: [String,Number], default:'100%'},
  height: {type: [String,Number], default:640}
})
const emit = defineEmits(['error'])
const options = shallowRef(null)
const chart = ref(null)
const channelNo = ref(0)
const connected = ref(false)
let revision = 0
let worker
function selectChannel(value){
  if(!connected.value || value === channelNo.value)return
  channelNo.value=value
  options.value=null
  worker.postMessage({channelNo:value,revision:++revision})
}

function close(){
  connected.value=false;channelNo.value=0;revision=0
  if(worker){worker.onmessage=null;worker.onerror=null;worker.terminate();worker=null}
  options.value=null
}
function connect(){
  close()
  if(!props.url)return
  const current=new Worker(new URL('./spectrum-ws-worker.js',import.meta.url),{type:'module'})
  worker=current
  current.onerror=e=>emit('error',new Error(e.message || '无法加载频谱 Worker'))
  current.onmessage=({data})=>{
    if(worker!==current)return
    try{
      if(typeof data.connected==='boolean')connected.value=data.connected
      if(data.revision!=null && data.revision!==revision)return
      if(data.error)throw new Error(data.error)
      if(data.frequencyKHz){
        options.value={frequencyKHz:data.frequencyKHz,levelRange:props.levelRange,fps:props.fps}
      }else if(data.frame){
        chart.value.pushFrame(data.frame)
      }
    }catch(error){emit('error',error)}
  }
  current.postMessage(new URL(props.url,document.baseURI).href)
}
onMounted(connect)
watch(()=>[props.url,props.fps,props.levelRange],connect)
onBeforeUnmount(close)
</script>

<style scoped>
.channel { display:inline-flex; align-items:center; gap:6px; color:var(--spectrum-muted, #acc0cd); font-size:13px; }
select { background:var(--spectrum-btn-bg, #203744); color:var(--spectrum-btn-text, #edfaff); border:1px solid var(--spectrum-btn-border, #46616d); border-radius:5px; padding:6px; }
select:disabled { opacity:.55; }
</style>
