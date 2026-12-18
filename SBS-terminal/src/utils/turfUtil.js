import * as turf from "@turf/turf";

const getPoint = (lonLat) => {
  try {
    return turf.point(lonLat);
  } catch (e) {
    console.log("turfUtil getPoint error");
    return null;
  }
};

const getPolygon = (lonLats) => {
  try {
    return turf.polygon(lonLats);
  } catch (e) {
    console.log("turfUtil getPolygon error");
    console.log(e);
    return null;
  }
};

const parseLonLatStr = (str) => {
  if (!str) return null;
  let s = str.trim().toUpperCase();
  let num = parseFloat(s);
  if (s.includes("W")) return -Math.abs(num);
  if (s.includes("S")) return -Math.abs(num);
  return Math.abs(num);
};

const getDistancePointToPolygon = (lonLat, lonLats) => {
  try {
    const point = getPoint(lonLat);
    const polygon = getPolygon(lonLats);
    const line = turf.polygonToLine(polygon);
    return turf.pointToLineDistance(point, line, { units: "kilometers" });
  } catch (e) {
    console.log("turfUtil getDistancePointToPolygon error");
    return null;
  }
};

//判断一个点是否在矩形内
const booleanPointInPolygon = (lonLat, lonLats) => {
  const point = getPoint(lonLat);
  const polygon = getPolygon(lonLats);
  if (!point || !polygon) return null;
  return turf.booleanPointInPolygon(point, polygon);
};

//计算两个点的距离
const getPointsDistance = (point1, point2, units) => {
  try {
    const p1 = getPoint(point1);
    const p2 = getPoint(point2);
    if (!p1 || !p2) return;
    return turf.distance(p1, p2, units);
  } catch (e) {
    console.error("TURFUTIL GETPOINTSDISTANCE", e);
    return null;
  }
};

/**
 *
 * @param point1
 * @param point2
 * @param final(true:(0-360) false:(-180-180))
 */
const getPointsBearing = (point1, point2, final) => {
  try {
    const p1 = getPoint(point1);
    const p2 = getPoint(point2);
    if (!p1 || !p2) return;
    return turf.bearing(p1, p2, { final: final });
  } catch (e) {
    console.error("TURFUTIL GETPOINTSBEARING:", e);
    return null;
  }
};

// 经纬度转度分秒
function transformDMS(degree, direction) {
  var D = plusZeroAtHead(Math.floor(degree));
  var M = plusZeroAtHead(Math.floor((degree - D) * 60));
  var S = plusZeroAtHead(Math.floor(((degree - D) * 60 - M) * 60));
  var result;
  if (M || S) {
    result = D + "°" + M + "′" + S + "″";
  } else {
    result = D + "°";
  }

  // 如果是个位数， 则在首位加 0
  function plusZeroAtHead(num) {
    if (num > -10 && num < 0) {
      num = "-0" + Math.abs(num);
    }
    if (num > 0 && num < 10) {
      return "0" + num;
    }
    return num;
  }

  if (direction === "lon") {
    D > 0 ? (result += "E") : (result += "W");
    return result;
  }
  if (direction === "lat") {
    D > 0 ? (result += "N") : (result += "S");
    return result;
  }

  return result;
}

//转换经纬度格式
function lonLatToDMS(lonLat) {
  if (!lonLat[1] || !lonLat[0]) return "";
  return transformDMS(lonLat[1], "lat") + "/" + transformDMS(lonLat[0], "lon");
}

//计算距离

//计算方位角

//在一个范围内，随机一个点
function polygonRandomPoint(ranges) {
  if (!ranges.length) {
    return;
  }
  //接收参数为二维数组，转化为数组
  let r = [];
  ranges.forEach((range) => {
    r.push(range[0]);
    r.push(range[1]);
  });
  const result = turf.randomPosition(r);
  return result;
}

//在一个范围内，随机一个范围
function polygonRandomRange(max, ranges) {
  if (!ranges.length) {
    return;
  }
  //接收参数为二维数组，转化为数组
  let r = [];
  ranges.forEach((range) => {
    r.push(range[0]);
    r.push(range[1]);
  });
  const result = turf.randomPolygon(max, { bbox: r });
  return result;
}

//矩形缩放
function polygonScaleRange(scale, ranges) {
  if (!ranges.length) {
    return;
  }

  //首尾一个点
  ranges.push(ranges[0]);
  let poly = turf.polygon([ranges]);

  return turf.transformScale(poly, scale);
}

export {
  getPoint,
  booleanPointInPolygon,
  getDistancePointToPolygon,
  getPointsDistance,
  getPointsBearing,
  lonLatToDMS,
  polygonRandomPoint,
  polygonRandomRange,
  polygonScaleRange,
  parseLonLatStr
};
