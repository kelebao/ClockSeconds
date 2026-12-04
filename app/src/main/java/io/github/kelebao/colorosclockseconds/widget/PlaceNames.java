package io.github.kelebao.colorosclockseconds.widget;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 反地理地名的统一归一化（纯 Java，可单测）。
 *
 * <p>vc575 曾为了修「金华市 · 义乌市」把两个市合成一个；vc589 按用户新要求改回
 * 「两个市都显示」：地址里同时存在地级市与县级市时，输出「金华市 · 义乌市」。
 * 区县场景（深圳市 · 龙华区）保持不变。所有输出统一转简体，
 * 完全相同的名字只显示一次。</p>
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

        // 按行政层级从粗到细收集「市」级名称，再补上 city / locality。
        List<String> cities = new ArrayList<String>();
        List<Integer> cityLevels = new ArrayList<Integer>();
        addCity(cities, cityLevels, c, 0);
        for (int i = 0; i < n; i++) {
            String nm = simplify(names[i]);
            if (nm.endsWith("市")) addCity(cities, cityLevels, nm, levels[i]);
        }
        addCity(cities, cityLevels, l, 0);
        // 按层级升序稳定排序（同层级保持收集顺序）。
        for (int i = 1; i < cities.size(); i++) {
            for (int j = i; j > 0 && cityLevels.get(j) < cityLevels.get(j - 1); j--) {
                String ts = cities.get(j); cities.set(j, cities.get(j - 1)); cities.set(j - 1, ts);
                Integer tl = cityLevels.get(j); cityLevels.set(j, cityLevels.get(j - 1)); cityLevels.set(j - 1, tl);
            }
        }

        String place = "";
        String district = "";
        if (!cities.isEmpty()) {
            place = cities.get(0);
            // 第二个市（县级市）也算 district：用户要求两个市都显示。
            if (cities.size() > 1) district = cities.get(1);
        } else {
            place = !c.isEmpty() ? c : l;
        }
        if (place.isEmpty()) return new String[]{"", ""};

        // 没有第二个市时，再找更细一级的区县（locality 优先，其次层级表）。
        if (district.isEmpty() && !l.isEmpty() && !l.equals(place) && !l.endsWith("市")) {
            district = l;
        }
        if (district.isEmpty()) {
            int placeLevel = levelOf(cities, cityLevels, place);
            for (int i = 0; i < n; i++) {
                String nm = simplify(names[i]);
                if (nm.isEmpty() || nm.equals(place) || nm.endsWith("市")) continue;
                if (levels[i] > placeLevel) { district = nm; break; }
            }
        }
        if (district.equals(place)) district = "";
        return new String[]{place, district};
    }

    private static void addCity(List<String> cities, List<Integer> levels, String name, int level) {
        if (name == null) return;
        String nm = simplify(name);
        if (nm.isEmpty() || !nm.endsWith("市")) return;
        if (cities.contains(nm)) return;
        cities.add(nm);
        levels.add(level);
    }

    private static int levelOf(List<String> cities, List<Integer> levels, String name) {
        for (int i = 0; i < cities.size(); i++) {
            if (cities.get(i).equals(name)) return levels.get(i);
        }
        return 0;
    }

    /** 旧缓存兼容：繁简归一化、去重；两个不同的市都保留。 */
    public static String[] fromCache(String place, String district) {
        String p = simplify(place);
        String d = simplify(district);
        if (d.equals(p)) d = "";
        return new String[]{p, d};
    }

    /** 繁体转简体：先做常见地名字符映射，再做兜底替换。 */
    public static String simplify(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            out.append(simpleChar(s.charAt(i)));
        }
        return out.toString();
    }

    private static char simpleChar(char c) {
        switch (c) {
            case '義': return '义';
            case '烏': return '乌';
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
