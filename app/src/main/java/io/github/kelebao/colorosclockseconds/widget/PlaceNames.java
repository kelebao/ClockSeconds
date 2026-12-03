package io.github.kelebao.colorosclockseconds.widget;

import java.util.Locale;

/**
 * vc575：反地理地名的统一归一化（纯 Java，可单测）。
 *
 * BigDataCloud 的 zh 数据有两类坑：
 * 1. 县级市（如义乌）的 city 是地级市（金华市），locality 是县级市（義烏市），
 *    原逻辑两者都显示就成了「金华市 · 義烏市」两个市；
 * 2. zh 数据混用繁体（義烏市 / 龍華區），各组件各自兜底替换表不一致。
 *
 * 规则：从行政层级里选「最细的一级市」做 place（义乌场景取义乌市而非金华市），
 * 下一级更细的名字做 district（如龙华区）；若没有更细一级，则只显示 place。
 * 所有输出统一转简体，且永不让 place/district 同时为「市」级。
 */
public final class PlaceNames {
    private PlaceNames() {}

    /** 返回 {place, district}，永远两项且不为 null；district 可能为空串。 */
    public static String[] fromApi(String city, String locality, String[] adminNames, int[] adminLevels) {
        String c = simplify(city);
        String l = simplify(locality);
        String[] names = adminNames == null ? new String[0] : adminNames;
        int[] levels = adminLevels == null ? new int[0] : adminLevels;
        int n = Math.min(names.length, levels.length);

        // 最细的一级「市」：从 adminLevel 列表里取级别最高（最后）的市级名称。
        String place = c;
        int placeLevel = 0;
        for (int i = 0; i < n; i++) {
            String nm = simplify(names[i]);
            if (nm.isEmpty()) continue;
            if (nm.endsWith("市") && levels[i] >= placeLevel) {
                place = nm;
                placeLevel = levels[i];
            }
        }
        // 没有行政层级表时：两个市并存取更细的 locality（义乌场景）；否则退回 city 再退回 locality。
        if (placeLevel == 0 && c.endsWith("市") && l.endsWith("市") && !c.equals(l)) place = l;
        if (place.isEmpty()) place = c.isEmpty() ? l : c;
        if (place.isEmpty()) return new String[]{"", ""};

        // 区县：优先 locality（若它比 place 更细且不是另一个市），否则取层级表里 level 更高的一项。
        String district = "";
        if (!l.isEmpty() && !l.equals(place) && !l.endsWith("市")) district = l;
        if (district.isEmpty()) {
            for (int i = 0; i < n; i++) {
                String nm = simplify(names[i]);
                if (nm.isEmpty() || nm.equals(place) || nm.endsWith("市")) continue;
                if (levels[i] > placeLevel) { district = nm; break; }
            }
        }
        if (district.equals(place)) district = "";
        return new String[]{place, district};
    }

    /** 旧缓存兼容：把已有的 place/district 做同样的繁简+去重（不依赖行政层级表）。 */
    public static String[] fromCache(String place, String district) {
        String p = simplify(place);
        String d = simplify(district);
        if (p.endsWith("市") && d.endsWith("市") && !p.equals(d)) {
            // 两个市并存时取更靠近用户的一级：locality 对应的 district。
            return new String[]{d, ""};
        }
        if (d.equals(p)) d = "";
        return new String[]{p, d};
    }

    /** 繁体转简体：先做常见地名字符映射，再做兜底替换。 */
    public static String simplify(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            out.append(simpleChar(ch));
        }
        return out.toString();
    }

    private static char simpleChar(char c) {
        switch (c) {
            // 本次义乌问题的两个字
            case '義': return '义';
            case '烏': return '乌';
            // 常见地名繁体字（深圳样本及历史兜底表覆盖）
            case '龍': return '龙';
            case '華': return '华';
            case '區': return '区';
            case '寶': return '宝';
            case '長': return '长';
            case '國': return '国';
            case '陽': return '阳';
            case '東': return '东';
            case '門': return '门';
            case '馬': return '马';
            case '鳥': return '鸟';
            case '風': return '风';
            case '雲': return '云';
            case '電': return '电';
            case '視': return '视';
            case '現': return '现';
            case '縣': return '县';
            case '鎮': return '镇';
            case '鄉': return '乡';
            case '開': return '开';
            case '關': return '关';
            case '樓': return '楼';
            case '總': return '总';
            case '數': return '数';
            case '臺': return '台';
            case '瀋': return '沈';
            case '廣': return '广';
            case '寧': return '宁';
            case '蘇': return '苏';
            case '無': return '无';
            case '揚': return '扬';
            case '溫': return '温';
            case '廈': return '厦';
            case '貴': return '贵';
            case '蘭': return '兰';
            case '慶': return '庆';
            case '濟': return '济';
            case '煙': return '烟';
            case '鄭': return '郑';
            case '遼': return '辽';
            default: return c;
        }
    }
}
