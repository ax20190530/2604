import {fromLonLat} from "ol/proj";

/**
 * 深拷贝
 * @param obj
 * @returns {any|null}
 */
export const deepClone = (obj) => {
    try {
        let _obj = JSON.stringify(obj)
        return JSON.parse(_obj)
    } catch (e) {
        console.error("CommonUtils deepClone exception:", e)
        return null;
    }
}

/**
 * 处理波束列表
 * @param list
 */
export const handleSpotBeamInfoList = (list) => {
    list = list || []
    list = list.map(item => {
        let lonLats = stringToJson(item?.position) || []
        lonLats = lonLats.map(lonLat => [handleLat(lonLat[1]), lonLat[0]])
        return {
            ...item,
            position: lonLats,
            retFreq: stringToJson(item?.retFreq) || []
        }
    })
    return list;
}

/**
 * str字符串转json
 * @param str
 * @returns {any|null}
 */
export const stringToJson = (str) => {
    try {
        return JSON.parse(str)
    } catch (e) {
        return null;
    }
}

/**
 * json转str字符串
 * @param json
 * @returns {null|string}
 */
export const jsonToString = (json) => {
    try {
        return JSON.stringify(json);
    } catch (e) {
        return null;
    }
}

/**
 * 处理纬度
 * @param lat
 * @returns {*}
 */
export const handleLat = (lat) => {
    if (lat < 0) return lat + 360
    return lat;
}

/**
 * 处理纬度
 * @param lon
 * @returns {*}
 */
export const handleLon = (lon) => {
    if (lon < 0) return lon + 360
    return lon;
}

/**
 * 切割逗号（去除空格）
 * @param str
 * @param type 为1时，返回数值列表
 * @returns {*[]}
 */
export const cutComma = (str, type) => {
    str = str.replace(/\s/g, '')
    let strArr = str.split(/[，,\s]+/)
    let list = []
    strArr.forEach(item => {
        if (item !== '') {
            if (!type) list.push(item)
            else list.push(Number(item))
        }
    })
    return list;
}

export const locationToLongitude = (location) => {
    const match = location.match(/^([\d.]+)([EW])$/i);
    if (!match) return null;
    let degree = parseFloat(match[1]);
    const direction = match[2].toUpperCase();
    // 西经为负，东经为正
    if (direction === 'W') degree = -degree;
    return handleLon(degree);
}

export const fromLonLatList = (list) => {
    list = list || []
    return list.map(item => fromLonLat(item))
}

/**
 * 字符串转int
 * @param str
 * @returns {number|null}
 */
export const strToInt = (str) => {
    try {
        if (!str) return null;
        return parseInt(str);
    } catch (e) {
        return null;
    }
}

export const numToExponential = (num) => {
    try {
        return num.toExponential(2);
    } catch (e) {
        console.log("NumToExponential e", e)
    }
}

export const formatLongitude = (lon,precision = 3) => {
    if (lon == null || isNaN(lon))return '--'
    const abs = Math.abs(lon)
    const val = abs.toFixed(precision).replace(/\.?0+$/,'')
    return lon >=0 ? `${val}E` : `${val}W`
}

// 历史记录 Map，用于跨次调用追踪状态
const historyChannelMap = new Map();

/**
 * 判断锁状态
 */
export const checkChannelLock = (id, num) => {
    const prev = historyChannelMap.get(id) || {lastNum: null, count: 0};
    if (num === prev.lastNum){
        prev.count += 1
    }else {
        prev.count = 1
    }

    prev.lastNum = num
    historyChannelMap.set(id,prev)
    const  isUnlocked = num === 0 || prev.count >= 5
    return isUnlocked ? "失锁" : "已锁定"
}

export const fileSuffixToType = (fileSuffix) => {
    switch (fileSuffix){
        case ".dat":
            return "宽带采集";
        case ".ddc":
            return "窄带采集";
        case ".det":
            return "监测数据";
        case ".dem":
            return "解调数据";
        case ".dec":
            return "译码数据";
        default:
            return null;
    }

}


