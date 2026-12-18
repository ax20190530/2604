import { Feature } from "ol";
import { Point, Polygon, Circle as CircleGeom } from "ol/geom";
import { fromLonLat, toLonLat } from "ol/proj";
import { Fill, Stroke, Style, Text } from "ol/style";

/**
 * 绘制Marker
 * @param source
 * @param markerStyle
 * @param data
 * @returns {Feature<Point>}
 */
export const createMarker = (source, markerStyle, type, data) => {
  if (!source || !markerStyle || !data) return;
  const marker = new Feature({
    geometry: new Point(fromLonLat([data.longitude, 0])),
    type: type,
    data: data,
  });
  if (data.id) marker.setId(data.id);
  marker.setStyle(markerStyle);
  source.addFeature(marker);

  const labelFeature = new Feature(new Point(fromLonLat([data.longitude, 0])));
  labelFeature.set("data", data);
  labelFeature.set("type", type);
  labelFeature.setStyle(
    new Style({
      text: new Text({
        font: "24px Calibri,sans-serif",
        text: data?.satelliteNo.toString(),
        stroke: new Stroke({
          color: "black",
          width: 3,
        }),
        fill: new Fill({
          color: "#fccd62",
        }),
      }),
    })
  );
  source.addFeature(labelFeature);
  return marker;
};

//创建椭圆
export const createCircle = (source, circleStyle, type, beam) => {
  if (!source || !circleStyle || !beam) return;
  const centerLat = beam.centerLatitude;
  const diameter = beam.diameter;

  //动态计算长短轴半径
  const { semiMinor, semiMajor } = calculateEllipseAxis(diameter, centerLat);
  const centerLonLonLat = [beam.centerLongitude, centerLat];
  // 生成椭圆坐标（在 EPSG:3857 下）
  const { coords, centerMercator } = createEllipse(
    centerLonLonLat,
    semiMajor,
    semiMinor,
    30 // 旋转 30 度（可选）
  );
  const beamFeature = new Feature(new Polygon([coords]));
  beamFeature.set("data", beam);
  beamFeature.set("type", type);
  beamFeature.setStyle(circleStyle);
  source.addFeature(beamFeature);

  const labelFeature = new Feature(new Point(centerMercator));
  labelFeature.set("data", beam);
  labelFeature.set("type", type);
  labelFeature.setStyle(
    new Style({
      text: new Text({
        font: "24px Calibri,sans-serif",
        text: beam?.spotBeamId.toString(),
        stroke: new Stroke({
          color: "black",
          width: 3,
        }),
        fill: new Fill({
          color: "deepskyblue",
        }),
      }),
    })
  );
  source.addFeature(labelFeature);

  // const interiorPoint = fromLonLat([data.centerLongitude,data.centerLatitude])
  // const circle = new CircleGeom(interiorPoint,data?.radius)
  // const circleFeature = new Feature({
  //     geometry: circle,
  //     type: type,
  //     data: data
  // });
  // circleFeature.setStyle(circleStyle);
  // source.addFeature(circleFeature)
  // const labelFeature = new Feature(new Point(interiorPoint))
  // labelFeature.setStyle(
  //     new Style({
  //         text: new Text({
  //             font: '24px Calibri,sans-serif',
  //             text: data?.spotBeamId.toString(),
  //             stroke: new Stroke({
  //                 color: 'black',
  //                 width: 3
  //             }),
  //             fill: new Fill({
  //                 color: 'deepskyblue'
  //             })
  //         })
  //     })
  // )
  // source.addFeature(labelFeature)
};
// 动态计算椭圆长/短轴半径
const calculateEllipseAxis = (diameter, centerLat) => {
  // 直径转米，计算实际半径（D/2)
  const actualiRadius = (diameter * 500) / 2;
  //纬度转弧度
  const latRad = (centerLat * Math.PI) / 180;
  //计算纬度缩放系数
  const cosLat = Math.cos(latRad);
  const scaleFactor = cosLat === 0 ? 1 : 1 / cosLat;

  //推到长、短轴半径
  return {
    semiMajor: actualiRadius, //纬度（长轴）
    semiMinor: actualiRadius * scaleFactor, //经度(短轴)
  };
};
// 创建椭圆坐标（在 EPSG:3857 下计算）
function createEllipse(
  centerLonLat,
  semiMajor,
  semiMinor,
  rotation = 0,
  points = 100
) {
  // 1. 将中心点从 EPSG:4326 (经纬度) 转为 EPSG:3857 (米制)
  const centerMercator = fromLonLat(centerLonLat);

  const coords = [];
  const rad = (rotation * Math.PI) / 180;
  for (let i = 0; i <= points; i++) {
    const angle = (2 * Math.PI * i) / points;
    // 椭圆参数方程（在米制平面）
    let x = semiMajor * Math.cos(angle);
    let y = semiMinor * Math.sin(angle);

    // 应用旋转（可选）
    if (rotation !== 0) {
      // const rad = (rotation * Math.PI) / 180
      const xRot = x * Math.cos(rad) - y * Math.sin(rad);
      const yRot = x * Math.sin(rad) + y * Math.cos(rad);
      x = xRot;
      y = yRot;
    }

    // 加到中心点（EPSG:3857）
    const pointMercator = [centerMercator[0] + x, centerMercator[1] + y];
    coords.push(pointMercator);
  }
  coords.push(coords[0]);
  return {
    coords,
    centerMercator,
  };
}
//创建多边形
export const createPolygon = (source, polygonStyle, type, data) => {
  if (!source || !polygonStyle || !data) return;
  const polygon = new Polygon([data.list]);
  const polygonFeature = new Feature({
    geometry: polygon,
    type: type,
    data: data,
  });
  polygonFeature.setStyle(polygonStyle);
  source.addFeature(polygonFeature);
  const interiorPoint = polygonFeature
    .getGeometry()
    .getInteriorPoint()
    .getCoordinates();
  const labelFeature = new Feature({
    geometry: new Point(interiorPoint),
    type: type,
    data: data,
  });
  labelFeature.setStyle(
    new Style({
      text: new Text({
        font: "24px Calibri,sans-serif",
        text: data?.spotBeamId.toString(),
        stroke: new Stroke({
          color: "black",
          width: 3,
        }),
        fill: new Fill({
          color: data?.beamType === 1 ? "deepskyblue" : "greenyellow",
        }),
      }),
    })
  );
  source.addFeature(labelFeature);
};

/**
 * 根据type获取多边形样式
 * @param type
 * @returns {Style}
 */
export const getPolygonStyle = (type) => {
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
        color: "rgba(0,0,255,.15)",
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
        color: "rgba(0,0,255,.15)",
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
};
