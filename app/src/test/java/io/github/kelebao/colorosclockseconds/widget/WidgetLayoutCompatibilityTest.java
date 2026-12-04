package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * vc483 护栏：桌面组件的布局只能用 RemoteViews 支持的控件。
 *
 * <p>踩过的坑：布局里写了 {@code <View>}（android.view.View 不在 RemoteViews 白名单里），
 * 编译与安装都正常，但拖到桌面时 Launcher 展开布局失败，直接报「载入窗口小部件时出现问题」。
 * 这类问题单元测试能静态拦住。</p>
 */
public class WidgetLayoutCompatibilityTest {

    /** RemoteViews 允许的标准控件（这里只列本项目会用到的）。 */
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
            "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "TableLayout",
            "TableRow", "TextView", "ImageView", "ImageButton", "Button", "ProgressBar",
            "AnalogClock", "Chronometer", "TextClock", "ViewFlipper", "ListView", "GridView", "StackView",
            "AdapterViewFlipper", "Space"));

    private static final String LAYOUT_DIR = "src/main/res/layout";

    private static void check(String layoutFile) throws Exception {
        File f = new File(LAYOUT_DIR, layoutFile);
        assertTrue("布局文件不存在: " + f.getAbsolutePath(), f.isFile());
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f);
        NodeList all = doc.getElementsByTagName("*");
        StringBuilder bad = new StringBuilder();
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            String tag = e.getTagName();
            if (tag.contains("Inflated")) continue;
            if (!ALLOWED.contains(tag)) bad.append(tag).append(' ');
        }
        assertTrue("布局 " + layoutFile + " 含 RemoteViews 不支持的控件: " + bad,
                bad.length() == 0);
    }

    @Test
    public void allWidgetLayouts_onlyRemoteViewsWidgets() throws Exception {
        File dir = new File(LAYOUT_DIR);
        assertTrue("widget layout directory missing: " + dir.getAbsolutePath(), dir.isDirectory());
        String[] names = dir.list((d, name) -> name.startsWith("widget_") && name.endsWith(".xml"));
        assertNotNull("widget layout directory is unreadable: " + dir.getAbsolutePath(), names);
        List<String> layouts = new ArrayList<>(Arrays.asList(names));
        Collections.sort(layouts);

        Set<String> required = new TreeSet<>(Arrays.asList(
                "widget_weather_clock.xml",
                "widget_coast_ticket.xml",
                "widget_lime_weather.xml",
                "widget_desktop_clock.xml",
                "widget_autumn_tree_clock.xml"));
        layouts.addAll(required);
        Collections.sort(layouts);

        assertFalse("no widget_*.xml layouts found", layouts.isEmpty());
        for (String layout : layouts) {
            check(layout);
        }
    }

    @Test
    public void coastTicketLayout_onlyRemoteViewsWidgets() throws Exception {
        check("widget_coast_ticket.xml");
    }

    @Test
    public void weatherClockLayout_onlyRemoteViewsWidgets() throws Exception {
        check("widget_weather_clock.xml");
    }

    @Test
    public void limeWeatherLayout_onlyRemoteViewsWidgets() throws Exception {
        check("widget_lime_weather.xml");
    }
}