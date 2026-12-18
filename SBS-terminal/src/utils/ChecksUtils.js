/**
 * @module ChecksUtils.js - 常用 JavaScript 判断工具
 */

/**
 * 判断是否为数组
 * @param value
 * @returns {arg is any[]}
 */
export const isArray = (value) => Array.isArray(value);

/**
 * 判断是否为对象（非 null 且非数组）
 * @param value
 * @returns {boolean}
 */
export const isObject = (value) => value && typeof value === 'object' && !Array.isArray(value);

/**
 * 判断是否为函数
 * @param value
 * @returns {boolean}
 */
export const isFunction = (value) => typeof value === 'function';

/**
 * 判断是否为字符串
 * @param value
 * @returns {boolean}
 */
export const isString = (value) => typeof value === 'string';

/**
 * 判断是否为数字
 * @param value
 * @returns {boolean}
 */
export const isNumber = (value) => typeof value === 'number' && !isNaN(value);

/**
 * 判断是否为布尔值
 * @param value
 * @returns {boolean}
 */
export const isBoolean = (value) => typeof value === 'boolean';

/**
 * 判断是否为 null 或 undefined
 * @param value
 * @returns {boolean}
 */
export const isNull = (value) => value === null || value === undefined;

/**
 * 判断是否为 undefined
 * @param value
 * @returns {boolean}
 */
export const isUndefined = (value) => typeof value === 'undefined';

/**
 * 判断是否为空对象
 * @param obj
 * @returns {boolean}
 */
export const isEmptyObject = (obj) => isObject(obj) && Object.keys(obj).length === 0;

/**
 * 判断是否为空数组
 * @param arr
 * @returns {boolean}
 */
export const isEmptyArray = (arr) => Array.isArray(arr) && arr.length === 0;

/**
 * 判断是否为空字符串
 * @param str
 * @returns {boolean}
 */
export const isEmptyString = (str) => isString(str) && str.trim().length === 0;

/**
 * 判断是否为合法的数字
 * @param value
 * @returns {boolean}
 */
export const isValidNumber = (value) => !isNaN(parseFloat(value)) && isFinite(value);

/**
 * 判断是否为正整数
 * @param num
 * @returns {boolean}
 */
export const isPositiveInteger = (num) => Number.isInteger(num) && num > 0;

/**
 * 判断是否为负数
 * @param num
 * @returns {boolean}
 */
export const isNegative = (num) => isNumber(num) && num < 0;

/**
 * 判断是否为合法的 JSON 字符串
 * @param str
 * @returns {boolean}
 */
export const isJsonString = (str) => {
    try {
        JSON.parse(str);
        return true;
    } catch (e) {
        return false;
    }
};

/**
 * 判断是否为 DOM 元素
 * @param el
 * @returns {boolean}
 */
export const isElement = (el) => el instanceof Element;

/**
 * 判断是否为 Node
 * @param node
 * @returns {boolean}
 */
export const isNode = (node) => node instanceof Node;

/**
 * 判断是否为浏览器环境
 * @returns {boolean}
 */
export const isBrowser = () => typeof window !== 'undefined' && typeof document !== 'undefined';

/**
 * 判断是否为移动设备
 * @returns {boolean}
 */
export const isMobile = () => /Mobi|Android|iPhone/i.test(navigator.userAgent);

/**
 * 判断是否支持本地存储
 * @returns {boolean}
 */
export const supportsLocalStorage = () => typeof localStorage !== 'undefined';

/**
 * 判断是否支持 Session Storage
 * @returns {boolean}
 */
export const supportsSessionStorage = () => typeof sessionStorage !== 'undefined';

/**
 * 判断数组中是否包含某个值
 * @param arr
 * @param value
 * @returns {*}
 */
export const includes = (arr, value) => Array.isArray(arr) && arr.includes(value);

/**
 * 判断对象是否包含某个键
 * @param obj
 * @param key
 * @returns {boolean}
 */
export const hasKey = (obj, key) => isObject(obj) && Object.prototype.hasOwnProperty.call(obj, key);

/**
 * 判断是否是空值（null、undefined、空字符串、空对象、空数组）
 * @param value
 * @returns {boolean}
 */
export const isEmpty = (value) => {
    if (isNull(value)) return true;
    if (isString(value) && value.trim() === '') return true;
    if (isArray(value) && value.length === 0) return true;
    if (isObject(value) && Object.keys(value).length === 0) return true;
    return false;
};

/**
 * 判断两个值是否相等（深度比较）
 * @param a
 * @param b
 * @returns {boolean}
 */
export const isEqual = (a, b) => JSON.stringify(a) === JSON.stringify(b);