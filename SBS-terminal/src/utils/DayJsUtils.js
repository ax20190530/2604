import {isNull} from "@/utils/ChecksUtils";
import dayjs from "dayjs";

/**
 * 时间转换成指定格式（默认YYYY-MM-DD HH:mm:ss）
 * @param date
 * @param format
 */
export const dateToStr = (date,format) => {
    try {
        if (isNull(date))return null;
        if (isNull(format))format = "YYYY-MM-DD HH:mm:ss"
        return dayjs(date).format(format)
    }catch (e) {
        console.error("DayJsUtils dateToStr exception:",e)
        return null;
    }
}

export const createFolderName = () => {
    try {
        const now = new Date()
        return dayjs(now).format("YYYYMMDD")
    }catch (e) {
        console.error("DayJsUtils createFolderName exception:",e)
        return null;
    }
}