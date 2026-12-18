import { reactive } from "vue";

//登录表单验证
export const rulesLogin = reactive({
  account: [
    { required: true, message: "请输入账号", trigger: ["blur", "change"] },
  ],
  password: [
    { required: true, message: "请输入密码", trigger: ["blur", "change"] },
  ],
});

//系统配置表单验证
export const rulesConf = reactive({});

//
export const rulesChannel = reactive({
  centerFrequencyKHz: [
    { required: true, message: "请输入中心频率", trigger: ["blur", "change"] },
    { type: "number", message: "中心频率为数字", trigger: ["blur", "change"] },
  ],
});

//宽带采集
export const rulesWideBand = reactive({
  centerFrequencyKHz: [
    { required: true, message: "请输入中心频点", trigger: ["blur", "change"] },
    { type: "number", message: "中心频点为数字", trigger: ["blur", "change"] },
  ],
  samplingFreq: [
    { required: true, message: "请输入采样率", trigger: ["blur", "change"] },
    { type: "number", message: "采样率为数字", trigger: ["blur", "change"] },
  ],
  adChannel: [
    { required: true, message: "请选择AD通道", trigger: ["blur", "change"] },
  ],
  gatherGain: [
    { required: true, message: "请输入采集增益", trigger: ["blur", "change"] },
    { type: "number", message: "采集增益为数字", trigger: ["blur", "change"] },
  ],
  gatherMode: [
    { required: true, message: "请选择采集模式", trigger: ["change"] },
  ],
  gatherTime: [
    { required: true, message: "请输入采集时长", trigger: ["blur", "change"] },
    { type: "number", message: "采集时长为数字", trigger: ["blur", "change"] },
  ],
  gatherSize: [
    { required: true, message: "请输入数据总量", trigger: ["blur", "change"] },
    { type: "number", message: "数据总量为数字", trigger: ["blur", "change"] },
  ],
  exportMode: [
    { required: true, message: "请选择输出方式", trigger: ["change"] },
  ],
  folderName: [
    {
      required: true,
      message: "请输入文件夹名称",
      trigger: ["blur", "change"],
    },
  ],
  ipAddr: [
    { required: true, message: "服务器地址", trigger: ["blur", "change"] },
  ],
  segmentationMode: [
    { required: true, message: "请选择文件分割方式", trigger: ["change"] },
  ],
  segmentationTime: [
    {
      required: true,
      message: "请输入文件分割时间",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割时间为数字",
      trigger: ["blur", "change"],
    },
  ],
  segmentationSize: [
    {
      required: true,
      message: "请输入文件分割大小",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割大小为数字",
      trigger: ["blur", "change"],
    },
  ],
});

//窄带采集
export const rulesNarrowBand = reactive({
  channelData: [{ required: true, message: "请选择通道", trigger: ["change"] }],
  gatherMode: [
    { required: true, message: "请选择采集模式", trigger: ["change"] },
  ],
  gatherTime: [
    { required: true, message: "请输入采集时长", trigger: ["blur", "change"] },
    { type: "number", message: "采集时长为数字", trigger: ["blur", "change"] },
  ],
  gatherSize: [
    { required: true, message: "请输入数据总量", trigger: ["blur", "change"] },
    { type: "number", message: "数据总量为数字", trigger: ["blur", "change"] },
  ],
  exportMode: [
    { required: true, message: "请选择输出方式", trigger: ["change"] },
  ],
  folderName: [
    {
      required: true,
      message: "请输入文件夹名称",
      trigger: ["blur", "change"],
    },
  ],
  ipAddr: [
    { required: true, message: "服务器地址", trigger: ["blur", "change"] },
  ],
  segmentationMode: [
    { required: true, message: "请选择文件分割方式", trigger: ["change"] },
  ],
  segmentationTime: [
    {
      required: true,
      message: "请输入文件分割时间",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割时间为数字",
      trigger: ["blur", "change"],
    },
  ],
  segmentationSize: [
    {
      required: true,
      message: "请输入文件分割大小",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割大小为数字",
      trigger: ["blur", "change"],
    },
  ],
});

//检测数据
export const rulesDetectionData = reactive({
  channelData: [{ required: true, message: "请选择通道", trigger: ["change"] }],
  gatherMode: [
    { required: true, message: "请选择采集模式", trigger: ["change"] },
  ],
  gatherTime: [
    { required: true, message: "请输入采集时长", trigger: ["blur", "change"] },
    { type: "number", message: "采集时长为数字", trigger: ["blur", "change"] },
  ],
  gatherSize: [
    { required: true, message: "请输入数据总量", trigger: ["blur", "change"] },
    { type: "number", message: "数据总量为数字", trigger: ["blur", "change"] },
  ],
  exportMode: [
    { required: true, message: "请选择输出方式", trigger: ["change"] },
  ],
  folderName: [
    {
      required: true,
      message: "请输入文件夹名称",
      trigger: ["blur", "change"],
    },
  ],
  ipAddr: [
    { required: true, message: "服务器地址", trigger: ["blur", "change"] },
  ],
  segmentationMode: [
    { required: true, message: "请选择文件分割方式", trigger: ["change"] },
  ],
  segmentationTime: [
    {
      required: true,
      message: "请输入文件分割时间",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割时间为数字",
      trigger: ["blur", "change"],
    },
  ],
  segmentationSize: [
    {
      required: true,
      message: "请输入文件分割大小",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割大小为数字",
      trigger: ["blur", "change"],
    },
  ],
});

//解调数据
export const rulesDemodulatedData = reactive({
  channelData: [{ required: true, message: "请选择通道", trigger: ["change"] }],
  gatherMode: [
    { required: true, message: "请选择采集模式", trigger: ["change"] },
  ],
  gatherTime: [
    { required: true, message: "请输入采集时长", trigger: ["blur", "change"] },
    { type: "number", message: "采集时长为数字", trigger: ["blur", "change"] },
  ],
  gatherSize: [
    { required: true, message: "请输入数据总量", trigger: ["blur", "change"] },
    { type: "number", message: "数据总量为数字", trigger: ["blur", "change"] },
  ],
  exportMode: [
    { required: true, message: "请选择输出方式", trigger: ["change"] },
  ],
  folderName: [
    {
      required: true,
      message: "请输入文件夹名称",
      trigger: ["blur", "change"],
    },
  ],
  ipAddr: [
    { required: true, message: "服务器地址", trigger: ["blur", "change"] },
  ],
  segmentationMode: [
    { required: true, message: "请选择文件分割方式", trigger: ["change"] },
  ],
  segmentationTime: [
    {
      required: true,
      message: "请输入文件分割时间",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割时间为数字",
      trigger: ["blur", "change"],
    },
  ],
  segmentationSize: [
    {
      required: true,
      message: "请输入文件分割大小",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割大小为数字",
      trigger: ["blur", "change"],
    },
  ],
});

//译码数据
export const rulesDecodedData = reactive({
  gatherMode: [
    { required: true, message: "请选择采集模式", trigger: ["change"] },
  ],
  gatherTime: [
    { required: true, message: "请输入采集时长", trigger: ["blur", "change"] },
    { type: "number", message: "采集时长为数字", trigger: ["blur", "change"] },
  ],
  gatherSize: [
    { required: true, message: "请输入数据总量", trigger: ["blur", "change"] },
    { type: "number", message: "数据总量为数字", trigger: ["blur", "change"] },
  ],
  exportMode: [
    { required: true, message: "请选择输出方式", trigger: ["change"] },
  ],
  folderName: [
    {
      required: true,
      message: "请输入文件夹名称",
      trigger: ["blur", "change"],
    },
  ],
  ipAddr: [
    { required: true, message: "服务器地址", trigger: ["blur", "change"] },
  ],
  segmentationMode: [
    { required: true, message: "请选择文件分割方式", trigger: ["change"] },
  ],
  segmentationTime: [
    {
      required: true,
      message: "请输入文件分割时间",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割时间为数字",
      trigger: ["blur", "change"],
    },
  ],
  segmentationSize: [
    {
      required: true,
      message: "请输入文件分割大小",
      trigger: ["blur", "change"],
    },
    {
      type: "number",
      message: "文件分割大小为数字",
      trigger: ["blur", "change"],
    },
  ],
});

export const regExp = {
  isNumberLetter: function (value) {
    //匹配数字和字母
    let reg = new RegExp(/^[a-zA-z0-9]+$/);
    return reg.test(value);
  },
  isIp: function (value) {
    //匹配数字和字母
    let reg = new RegExp(
      /\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b/
    );
    return reg.test(value);
  },
  isPort: function (value) {
    let reg = new RegExp(
      /\b(?:[1-9]|[1-5]?[0-9]{2,4}|6[0-4][0-9]{3}|65[0-4][0-9]{2}|655[0-2][0-9]|6553[0-5])\b/
    );
    return reg.test(value);
  },
  isNumber: function (value) {
    let reg = new RegExp(/^-?\d+$/);
    return reg.test(value);
  },
};

//数据备份任务校验
export const rulesCreateDataTask = reactive({
  name: [
    { required: true, message: "请输入数据备份任务名称", trigger: ["blur"] },
  ],
  url: [{ required: true, message: "请输入数据备份路径", trigger: ["blur"] }],
  databaseList: [
    {
      validator: function (rule, value, callback) {
        if (value.length == 0) {
          return callback(new Error("请选择要备份的数据类型"));
        }
        return callback();
      },
      trigger: ["blur", "change"],
    },
  ],
});
