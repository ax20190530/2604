import dayjs from "dayjs";
import utc from "dayjs/plugin/utc";

dayjs.extend(utc);

import { lonLatToDMS } from "./turfUtil";

import imageCompression from "browser-image-compression";
import { isEmptyObject, isNull } from "@/utils/ChecksUtils";

/**
 * 深拷贝
 * @param obj
 * @returns {any|null}
 */
const deepClone = (obj) => {
  try {
    let _obj = JSON.stringify(obj);
    return JSON.parse(_obj);
  } catch (e) {
    return null;
  }
};

/**
 * 判断列表是否相等
 * @param list1
 * @param list2
 * @returns {boolean}
 */
const isEqualList = (list1, list2) => {
  if (list1.length === 0 && list2.length === 0) return true;
  if (list1.length !== list2.length) return false;
  for (let i = 0; i < list1.length; i++) {
    if (list1[i] !== list2[i]) return false;
  }
  return true;
};

/**
 * 判断是否为字符串
 * @param str
 * @returns {boolean}
 */
const isString = (str) => {
  return typeof str === "string";
};

/**
 * 是否为空字符串
 * @param str
 * @returns {boolean}
 */
const isEmpty = (str) => {
  const replace = str.replace(/\s+/g, "");
  return replace.length === 0;
};

/**
 * 判断字符串是否为null或者空字符串
 * @param str
 * @returns {boolean}
 */
const isNullOrEmpty = (str) => {
  return isNull(str) || isEmpty(str);
};

/**
 * 判断数值大小（true:内容以大的为主，false:内容以小的为主）
 * @param num1
 * @param num2
 * @param boole
 * @returns {*}
 */
const isEqualNumber = (num1, num2, boole) => {
  if (boole) {
    if (num1 > num2) return num1;
    else return num2;
  } else {
    if (num1 > num2) return num2;
    else return num1;
  }
};
/**
 * 比较列表生成新列表（true:内容以大的为主，false:内容以小的为主）
 * @param list1
 * @param list2
 * @param boole
 * @returns {*|*[]}
 */
const compareList = (list1, list2, boole) => {
  let list = [];
  if (list1.length === 0) return list;
  if (list2.length === 0) return list1;
  if (list1.length !== list2.length) return list;
  if (isEqualList(list1, list2)) return list;
  for (let i = 0; i < list1.length; i++) {
    list.push(isEqualNumber(list1[i], list2[i], boole));
  }
  return list;
};

/**
 * 根据数值生成指定长度指定范围的随机数列表
 * @param min
 * @param max
 * @param length
 * @returns {*[]}
 */
const createList = (min, max, length) => {
  if (!length) return;
  let data = [];
  for (let i = 0; i < length; i++) {
    data.push(createNum(min, max));
  }
  return data;
};
/**
 * 根据范围生成随机数
 * @param n
 * @param m
 * @returns {number}
 */
const createNum = (n, m) => {
  let num = Math.floor(Math.random() * -(m - n) - 11);
  while (num === n) {
    num = Math.floor(Math.random() * -(m - n) - 11);
  }
  return num;
};

/**
 * 列表排序
 * @param list
 * @returns {*}
 */
const sortList = (list) => {
  list.sort(function (a, b) {
    return a - b;
  });
  return list;
};

/**
 * 列表内取最大值
 * @param list
 * @returns {number}
 */
const getMaxList = (list) => {
  return Math.max.apply(null, list);
};

/**
 * 列表内取最大值最小值
 * @param list
 * @returns {[number,number]|[number]}
 */
const getMaxMinList = (list) => {
  let minIndex, maxIndex;
  let min = Math.min.apply(null, list);
  let max = Math.max.apply(null, list);
  list.forEach((item, index) => {
    if (item === min) minIndex = index;
    if (item === max) maxIndex = index;
  });
  if (minIndex === maxIndex) return [min];
  if (minIndex < maxIndex) return [min, max];
  else return [max, min];
};
/**
 * 列表根据倍数缩减（multiple必须为整数）
 * @param list
 * @param multiple
 * @returns {*[]}
 */
const reduceList = (list, multiple) => {
  let arr = [];
  if (!isInteger(multiple)) return arr;
  let length = list.length;
  for (let i = 0; i < length; i += multiple) {
    arr.push(...getMaxMinList(lengthValueList(list, i, multiple)));
  }
  return arr;
};

/**
 * 判断是否为整数
 * @param num
 * @returns {boolean}
 */
const isInteger = (num) => {
  return Math.floor(num) === num;
};

/**
 * 判断是否为负数
 * @param num
 * @returns {boolean}
 */
const isNegative = (num) => {
  return num < 0;
};

/**
 * 根据下标与长度生成list
 * @param list
 * @param index
 * @param multiple
 * @returns {*}
 */
const lengthValueList = (list, index, multiple) => {
  multiple = index + multiple;
  return list.slice(index, multiple);
};

/**
 * 根据长度拆分列表
 * @param list
 * @param length
 * @returns {*[]}
 */
const splitLengthList = (list, length) => {
  let int16Length = list.length;
  let arr = [];
  let arrLength = Math.floor(int16Length / length);
  for (let i = 0; i < arrLength; i++) {
    let slice = list.slice(i * length, i * length + length);
    for (let x = 0; x < slice.length; x++) {
      slice[x] = slice[x] / 128;
    }
    let sliceL = [...slice.slice(0, length / 2)];
    let sliceR = [...slice.slice(length / 2, length)];
    arr.push([...sliceR, ...sliceL]);
  }
  return arr;
};

/**
 * str字符串转json
 * @param str
 * @returns {any|null}
 */
const stringToJson = (str) => {
  try {
    return JSON.parse(str);
  } catch (e) {
    return null;
  }
};

/**
 * json转str字符串
 * @param json
 * @returns {null|string}
 */
const jsonToString = (json) => {
  try {
    return JSON.stringify(json);
  } catch (e) {
    return null;
  }
};

/**
 * 字符串转Float
 * @param str
 * @returns {number}
 */
const strToFloat = (str) => {
  try {
    if (!str) return 0;
    return parseFloat(str);
  } catch (e) {
    return 0;
  }
};

/**
 * 字符串转int
 * @param str
 * @returns {number|null}
 */
const strToInt = (str) => {
  try {
    if (!str) return null;
    return parseInt(str);
  } catch (e) {
    return null;
  }
};

/**
 * int转字符串
 * @param int
 * @returns {number|null}
 */
const intToStr = (int) => {
  try {
    if (!int) return null;
    return String(int);
  } catch (e) {
    return null;
  }
};

const convertLatLon = (lat, lon) => {
  return lonLatToDMS([lon, lat]);
  //弃用
  // const aLat = Math.abs(deepClone(lat))
  // const aLon = Math.abs(deepClone(lon))
  // return `${aLat}${lat > 0 ? 'N' : 'S'} ${aLon}${lon > 0 ? 'E' : 'W'}`
};

const convertLongitude = (str) => {
  if (!str) return 0;
  let wArr = str.split("W") || [];
  if (wArr.length > 1) return -strToFloat(wArr[0], 1);
  let eArr = str.split("E") || [];
  if (eArr.length > 1) return strToFloat(eArr[0], 1);
  return 0;
};

const camelToUnderscore = (str) => {
  return str.replace(/[A-Z]/g, (match) => {
    return "_" + match.toLowerCase();
  });
};

/**
 * 模糊匹配
 * @param data
 * @param list
 * @returns {boolean}
 */
const strContainList = (data, list) => {
  list = list || [];
  if (list.length === 0) return true;
  if (isNull(data)) return false;
  list = list.filter((item) => data.includes(item));
  return list.length > 0;
};

/**
 * 精准匹配
 * @param data
 * @param list
 * @returns {boolean}
 */
const strPreciseContainList = (data, list) => {
  list = list || [];
  if (list.length === 0) return true;
  if (isNull(data)) return false;
  list = list.filter((item) => data === item);
  return list.length > 0;
};

const formatTime = (seconds) => {
  // 计算小时、分钟和秒
  var hours = Math.floor(seconds / 3600);
  var minutes = Math.floor((seconds % 3600) / 60);
  var remainingSeconds = Math.floor(seconds % 60);

  function pad(num) {
    return (num < 10 ? "0" : "") + num;
  }

  return pad(hours) + ":" + pad(minutes) + ":" + pad(remainingSeconds);
};

// 时间戳转换工具
export const formatDate = (data, format) => {
  const newData = new Date(data);
  const year = newData.getFullYear();
  const month = String(newData.getMonth() + 1).padStart(2, "0");
  const day = String(newData.getDate()).padStart(2, "0");
  const hours = String(newData.getHours()).padStart(2, "0");
  const minutes = String(newData.getMinutes()).padStart(2, "0");
  const seconds = String(newData.getSeconds()).padStart(2, "0");
  const milliseconds = String(newData.getMilliseconds()).padStart(2, "0");

  if (format == "YYYY-MM-DD") {
    return `${year}-${month}-${day}`;
  } else if (format == "MM-SS-SSS") {
    return `${minutes}:${seconds}.${Math.ceil(milliseconds / 100)}`;
  } else if (format == "HH:mm:ss") {
    return `${hours}:${minutes}:${seconds}`;
  } else if (format == "mm:ss") {
    `${minutes}:${seconds}`;
  }
};

// 时分秒
export const formatTimeAuto = (seconds) => {
  if (!seconds || seconds < 0) return "0秒";
  const hours = Math.floor(seconds / 3600);
  const minute = Math.floor((seconds % 3600) / 60);
  const secs = Math.floor(seconds % 60);

  let result = "";
  if (hours > 0) {
    result += `${hours}小时`;
  }
  if (minute > 0) {
    result += `${minute}分`;
  }
  if (secs > 0 || (hours === 0 && minute === 0)) {
    result += `${secs}秒`;
  }

  return result;
};

const strTimeToYMDHms = (strTime) => {
  try {
    return new dayjs(strTime).format("YYYY-MM-DD HH:mm:ss");
  } catch (e) {
    console.log("strTimeToYMDHms", e);
    return null;
  }
};

const strTimeToDayjs = (strTime) => {
  try {
    return new dayjs(strTime);
  } catch (e) {
    console.log("strTimeToDayjs", e);
    return null;
  }
};

const intTimeToHms = (intTime) => {
  try {
    intTime = Math.floor(intTime / 1000);
    let hour = Math.floor(intTime / 3600)
      .toString()
      .padStart(2, "0");
    let minute = Math.floor((intTime % 3600) / 60)
      .toString()
      .padStart(2, "0");
    let second = (intTime % 60).toString().padStart(2, "0");
    return `${hour}:${minute}:${second}`;
  } catch (e) {
    console.log("intTimeToHms", e);
    return null;
  }
};

const intTimeToDayjs = (intTime) => {
  try {
    return new dayjs(intTime).format("YYYY-MM-DD HH:mm:ss");
  } catch (e) {
    console.log("intTimeToDayjs", e);
    return null;
  }
};

/**
 * 切割逗号（去除空格）
 * @param str
 * @returns {*[]}
 */

const cutComma = (str) => {
  str = str.replace(/\s/g, "");
  let strArr = str.split(/[，,\s]+/);
  let list = [];
  strArr.forEach((item) => {
    if (item !== "") list.push(item);
  });
  return list;
};

const mergeObjects = (oldObj, newObj) => {
  return Object.keys(oldObj).reduce(
    (acc, key) => {
      acc[key] = newObj[key] !== null ? newObj[key] : oldObj[key];
      return acc;
    },
    { ...newObj }
  );
};

//将秒转换为00:00:00
function formatMinutesAndSeconds(seconds) {
  seconds = parseInt(seconds);
  var hours = Math.floor(seconds / 3600);
  seconds %= 3600;
  var minutes = Math.floor(seconds / 60);
  seconds %= 60;

  if (hours < 10) {
    hours = "0" + hours;
  }
  if (minutes < 10) {
    minutes = "0" + minutes;
  }
  if (seconds < 10) {
    seconds = "0" + seconds;
  }
  return hours + ":" + minutes + ":" + seconds;
}

function throttle(fun, delay) {
  let last, deferTimer;
  return function () {
    let that = this;
    let _args = arguments;
    let now = +new Date();
    if (last && now < last + delay) {
      clearTimeout(deferTimer);
      deferTimer = setTimeout(function () {
        last = now;
        fun.apply(that, _args);
      }, delay);
    } else {
      last = now;
      fun.apply(that, _args);
    }
  };
}

function debounce(fun, delay) {
  return function (args) {
    let that = this;
    let _args = arguments;
    clearTimeout(fun.id);
    fun.id = setTimeout(function () {
      fun.call(that, ..._args);
    }, delay);
  };
}

/**
 * 列表去重
 * @param array
 */
const deepUniqueObjects = (array) => {
  array = array || [];
  if (array.length === 0) return array;
  const seen = new Set();
  return array.filter((item) => {
    const json = JSON.stringify(item);
    if (seen.has(json)) {
      return false;
    }
    seen.add(json);
    return true;
  });
};

/**
 * UTC时间转化成本地时间
 * 根据时区去加减
 * @param utcTime
 */
const utcToLocalTime = (utcTime) => {
  const utc = dayjs.utc(utcTime);
  return utc.local().format("YYYY-MM-DD HH:mm:ss.SSS");
};

/**
 * UTC时间转化成本地时间
 * 根据时区去加减
 * @param utcTime
 */
const utcToLocalTime1 = (utcTime) => {
  const utc = dayjs.utc(utcTime);
  return utc.local().format("YYYY-MM-DD HH:mm:ss");
};

/**
 * 本地时间转化成utc时间
 * @param localTime
 */
const localToUtcTime = (localTime) => {
  return dayjs(localTime).utc().format("YYYY-MM-DD HH:mm:ss");
};

/**
 * 判断是否超时(仅支持毫秒级处理)
 * @param bTime 被比较的时间
 * @param time 时间
 * @param num 超时时间值单位为 分
 */
const isTimeout = (bTime, time, num) => {
  if (!bTime || !time || !num) return false;
  const d1 = strTimeToDayjs(bTime);
  const d2 = strTimeToDayjs(time);
  if (!d1 || !d2) return false;
  return d2.valueOf() - d1.valueOf() > num * 60 * 1000;
};

//jsonList 转 list
const jsonToOptions = (json) => {
  let arr = [];
  for (let key in json) {
    arr.push({
      label: json[key],
      value: Number(key),
    });
  }
  return arr || [];
};

/**
 * 判断是否为对象
 * @param obj
 * @returns {boolean}
 */
const isObject = (obj) => {
  return obj !== null && typeof obj === "object";
};

const imageFileCompression = async (url, options) => {
  if (isNull(url) || isEmptyObject(options)) return null;
  try {
    const res = await fetch(url);
    const file = await res.blob();
    // 压缩图片
    const compressedFile = await imageCompression(file, options);
    // 获取压缩后的图片URL
    return URL.createObjectURL(compressedFile);
  } catch (error) {
    console.log("压缩异常:", error);
    return null;
  }
};

// 格式化经度
function formatLongitude(lng) {
  if (lng === null || lng === undefined || isNaN(lng)) return "";
  const num = Number(lng);
  const absLng = Math.abs(num);
  const suffix = num >= 0 ? "E" : "W";
  return `${absLng.toFixed(4)}°${suffix}`;
}
//格式化纬度
function formatLatitude(lat) {
  if (lat === null || lat === undefined || isNaN(lat)) return "";
  const num = Number(lat);
  const absLat = Math.abs(num);
  const suffix = num >= 0 ? "N" : "S";
  return `${absLat.toFixed(4)}°${suffix}`;
}

export {
  formatLongitude,
  formatLatitude,
  mergeObjects,
  cutComma,
  deepClone,
  isNegative,
  isEqualList,
  isEmpty,
  isNullOrEmpty,
  isString,
  compareList,
  createList,
  createNum,
  sortList,
  getMaxList,
  getMaxMinList,
  reduceList,
  splitLengthList,
  stringToJson,
  jsonToString,
  strToFloat,
  strToInt,
  intToStr,
  convertLatLon,
  convertLongitude,
  camelToUnderscore,
  strContainList,
  strPreciseContainList,
  formatTime,
  intTimeToHms,
  strTimeToDayjs,
  intTimeToDayjs,
  formatMinutesAndSeconds,
  throttle,
  debounce,
  utcToLocalTime,
  utcToLocalTime1,
  localToUtcTime,
  isTimeout,
  jsonToOptions,
  deepUniqueObjects,
  isObject,
  imageFileCompression,
  strTimeToYMDHms,
};
