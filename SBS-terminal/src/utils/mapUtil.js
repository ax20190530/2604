import { Fill, Stroke, Style } from "ol/style";

/**
 * 创建多边形
 */
const createPolygon = (map) => {
  const layers = getLayers(map);
  console.log(layers);
};

/**
 * 更新多边形
 */
const updatePolygon = (map) => {};

/**
 * 创建标记
 */
const createMarker = (map) => {};

/**
 * 更新标记
 */
const updateMarker = (map) => {};

/**
 * 创建标记
 */
const createPoint = (map) => {};

/**
 * 更新标记
 */
const updatePoint = (map) => {};

/**
 * 创建线
 */
const createLine = (map) => {};

/**
 * 更新线
 */
const updateLine = (map) => {};

/**
 * 根据id寻找layers
 */
const getLayers = (map) => {
  if (!map) return [];
  return map.getLayers() || [];
};

/**
 * 根据type获取多边形样式
 * @param type
 * @returns {Style}
 */
const getPolygonStyle = (type) => {
  if (!type)
    return new Style({
      stroke: new Stroke({
        color: "rgba(0,0,0,1)",
        width: 1,
      }),
      fill: new Fill({
        color: "rgba(0,0,0,.2)",
      }),
    });
  if (type === 1)
    return new Style({
      stroke: new Stroke({
        color: "rgba(0,0,255,1)",
        width: 1,
      }),
      fill: new Fill({
        color: "rgba(0,0,255,.2)",
      }),
    });
  if (type === 2)
    return new Style({
      stroke: new Stroke({
        color: "rgba(0,255,0,1)",
        width: 1,
      }),
      fill: new Fill({
        color: "rgba(0,255,0,.2)",
      }),
    });
  if (type === 3)
    return new Style({
      stroke: new Stroke({
        color: "rgba(0,0,255,1)",
        width: 5,
      }),
      fill: new Fill({
        color: "rgba(0,0,255,.2)",
      }),
    });
  if (type === 4)
    return new Style({
      stroke: new Stroke({
        color: "rgba(0,255,0,1)",
        width: 5,
      }),
      fill: new Fill({
        color: "rgba(0,255,0,.2)",
      }),
    });
  if (type === 5)
    return new Style({
      stroke: new Stroke({
        color: "rgba(231, 64, 50,1)",
        width: 1,
      }),
      fill: new Fill({
        color: "rgba(231, 64, 50,.2)",
      }),
    });
  if (type === "G")
    return new Style({
      stroke: new Stroke({
        color: "rgba(252, 196, 36,1)",
        width: 1,
      }),
      fill: new Fill({
        color: "rgba(252, 196, 36,.2)",
      }),
    });
  if (type === "G4")
    return new Style({
      stroke: new Stroke({
        color: "rgba(252, 196, 36,1)",
        width: 5,
      }),
      fill: new Fill({
        color: "rgba(252, 196, 36,.2)",
      }),
    });
};

export {
  createPolygon,
  updatePolygon,
  createMarker,
  updateMarker,
  createPoint,
  updatePoint,
  createLine,
  updateLine,
  getLayers,
  getPolygonStyle,
};
