const bearTypeData = [
  {
    index: 0,
    id: 12,
    type: "Global",
    label: "全球波束",
  },
  {
    index: 1,
    id: 13,
    type: "FwdRegion",
    label: "前向区域",
  },
  {
    index: 2,
    id: 15,
    type: "FwdNarrow",
    label: "前向窄点",
  },
  {
    index: 3,
    id: 0,
    type: "RetRegion",
    label: "返向区域",
  },
  {
    index: 4,
    id: 1,
    type: "RetNarrow",
    label: "返向窄点",
  },
  {
    index: 5,
    id: -1,
    type: "RetSBB",
    label: "返向SBB",
  },
  {
    index: 6,
    id: -1,
    type: "RetHDR",
    label: "返向HDR",
  },
  {
    index: 7,
    id: -1,
    type: "FFT",
    label: "频谱分析",
  },
];

const getBearTypeById = (id) => {
  if (id === -1 || id === undefined || id === null) return null;
  if (id === 0 || id === 74) return bearTypeData[3];
  if (id > 0 && id < 12) return bearTypeData[4];
  if (id === 12) return bearTypeData[0];
  if (id === 13 || id === 14 || id === 72) return bearTypeData[1];
  if (id === 15 || id === 73) return bearTypeData[2];
  if (id === 75) return bearTypeData[4];
  return null;
};

const getBearTypeByType = (type) => {
  if (!type) return null;
  return bearTypeData.find((b) => b.type === type);
};

const getBearTypeByLabel = (label) => {
  if (!label) return null;
  return bearTypeData.find((b) => b.label === label);
};

export { getBearTypeById, getBearTypeByType, getBearTypeByLabel };
