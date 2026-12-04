package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** vc589：地名归一化改为「两个市都显示」，并保留繁简、区县与去重。 */
public class PlaceNamesTest {

    @Test
    public void countyLevelCity_keepsBothCities() {
        String[] names = {"中华人民共和国", "浙江省", "金华市", "義烏市"};
        int[] levels = {2, 4, 5, 6};
        String[] out = PlaceNames.fromApi("金华市", "義烏市", names, levels);
        assertEquals("金华市", out[0]);
        assertEquals("义乌市", out[1]);
    }

    @Test
    public void countyLevelCity_twoCitiesWinOverFinerDistrict() {
        String[] names = {"中华人民共和国", "浙江省", "金华市", "義烏市", "凌云区"};
        int[] levels = {2, 4, 5, 6, 7};
        String[] out = PlaceNames.fromApi("金华市", "義烏市", names, levels);
        assertEquals("金华市", out[0]);
        assertEquals("义乌市", out[1]);
    }

    @Test
    public void shenzhen_keepsCityDistrict() {
        String[] names = {"中华人民共和国", "广东省", "深圳市", "龍華區", "龙华街道"};
        int[] levels = {2, 4, 5, 6, 8};
        String[] out = PlaceNames.fromApi("深圳市", "龍華區", names, levels);
        assertEquals("深圳市", out[0]);
        assertEquals("龙华区", out[1]);
    }

    @Test
    public void noAdmin_keepsBothCities() {
        String[] out = PlaceNames.fromApi("金华市", "義烏市", null, null);
        assertEquals("金华市", out[0]);
        assertEquals("义乌市", out[1]);
    }

    @Test
    public void oldCache_keepsTwoCities() {
        String[] yiwu = PlaceNames.fromCache("金华市", "義烏市");
        assertEquals("金华市", yiwu[0]);
        assertEquals("义乌市", yiwu[1]);
        String[] sz = PlaceNames.fromCache("深圳市", "龍華區");
        assertEquals("深圳市", sz[0]);
        assertEquals("龙华区", sz[1]);
    }

    @Test
    public void duplicateCity_shownOnce() {
        String[] out = PlaceNames.fromCache("深圳市", "深圳市");
        assertEquals("深圳市", out[0]);
        assertEquals("", out[1]);
    }

    @Test
    public void simplify_traditionalPlaceChars() {
        assertEquals("义乌市", PlaceNames.simplify("義烏市"));
        assertEquals("龙华区", PlaceNames.simplify("龍華區"));
        assertEquals("", PlaceNames.simplify(null));
    }
}
