package io.github.kelebao.colorosclockseconds.hook;

/**
 * 一个时钟候选视图的静态/动态事实（纯 Java 数据对象）。
 *
 * <p>由 {@code ClockSecondsModule.collectClockFacts(View, CharSequence)} 采集，
 * 再交给 {@link ClockRoleClassifier} 判角色。这样分类逻辑不依赖 Android 运行时，
 * 可以用 JVM 单元测试覆盖 ColorOS / HyperOS / MIUI / OriginOS / AOSP 的典型夹具。
 */
public final class ClockViewFacts {

    public final int windowType;
    public final String rootClass;
    public final String parentChain;
    public final String resourceName;
    public final String className;
    public final String contentDescription;
    public final String text;

    public final boolean attached;
    public final boolean shown;
    public final boolean laidOut;
    public final boolean insideShade;
    public final boolean insideKeyguard;
    public final boolean insideNotificationRow;

    public final int width;
    public final int height;
    public final int alpha;
    public final int left;
    public final int top;
    public final int right;
    public final int bottom;
    public final float textSizeSp;
    public final float density;

    public final boolean statusBarWindow;
    public final boolean shadeWindow;
    public final boolean keyguardWindow;
    public final boolean aodWindow;
    public final boolean largeScreen;

    public final boolean hasStatusBarName;
    public final boolean hasClockName;
    public final boolean hasQsName;
    public final boolean hasDateName;

    private ClockViewFacts(Builder b) {
        this.windowType = b.windowType;
        this.rootClass = safe(b.rootClass);
        this.parentChain = safe(b.parentChain);
        this.resourceName = safe(b.resourceName);
        this.className = safe(b.className);
        this.contentDescription = safe(b.contentDescription);
        this.text = safe(b.text);
        this.attached = b.attached;
        this.shown = b.shown;
        this.laidOut = b.laidOut;
        this.insideShade = b.insideShade;
        this.insideKeyguard = b.insideKeyguard;
        this.insideNotificationRow = b.insideNotificationRow;
        this.width = b.width;
        this.height = b.height;
        this.alpha = b.alpha;
        this.left = b.left;
        this.top = b.top;
        this.right = b.right;
        this.bottom = b.bottom;
        this.textSizeSp = b.textSizeSp;
        this.density = b.density;
        this.statusBarWindow = b.statusBarWindow;
        this.shadeWindow = b.shadeWindow;
        this.keyguardWindow = b.keyguardWindow;
        this.aodWindow = b.aodWindow;
        this.largeScreen = b.largeScreen;
        this.hasStatusBarName = b.hasStatusBarName;
        this.hasClockName = b.hasClockName;
        this.hasQsName = b.hasQsName;
        this.hasDateName = b.hasDateName;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /** 是否真的可见、有尺寸、可写。 */
    public boolean live() {
        return attached && shown && laidOut && alpha >= 51
                && width > 0 && height > 0;
    }

    public boolean inTopBarArea() {
        return top >= 0 && top <= 220;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private int windowType = -1;
        private String rootClass = "";
        private String parentChain = "";
        private String resourceName = "";
        private String className = "";
        private String contentDescription = "";
        private String text = "";
        private boolean attached;
        private boolean shown;
        private boolean laidOut;
        private boolean insideShade;
        private boolean insideKeyguard;
        private boolean insideNotificationRow;
        private int width;
        private int height;
        private int alpha = 255;
        private int left;
        private int top;
        private int right;
        private int bottom;
        private float textSizeSp;
        private float density = 1f;
        private boolean statusBarWindow;
        private boolean shadeWindow;
        private boolean keyguardWindow;
        private boolean aodWindow;
        private boolean largeScreen;
        private boolean hasStatusBarName;
        private boolean hasClockName;
        private boolean hasQsName;
        private boolean hasDateName;

        public Builder windowType(int v) { this.windowType = v; return this; }
        public Builder rootClass(String v) { this.rootClass = v; return this; }
        public Builder parentChain(String v) { this.parentChain = v; return this; }
        public Builder resourceName(String v) { this.resourceName = v; return this; }
        public Builder className(String v) { this.className = v; return this; }
        public Builder contentDescription(String v) { this.contentDescription = v; return this; }
        public Builder text(String v) { this.text = v; return this; }
        public Builder attached(boolean v) { this.attached = v; return this; }
        public Builder shown(boolean v) { this.shown = v; return this; }
        public Builder laidOut(boolean v) { this.laidOut = v; return this; }
        public Builder insideShade(boolean v) { this.insideShade = v; return this; }
        public Builder insideKeyguard(boolean v) { this.insideKeyguard = v; return this; }
        public Builder insideNotificationRow(boolean v) { this.insideNotificationRow = v; return this; }
        public Builder width(int v) { this.width = v; return this; }
        public Builder height(int v) { this.height = v; return this; }
        public Builder alpha(int v) { this.alpha = v; return this; }
        public Builder left(int v) { this.left = v; return this; }
        public Builder top(int v) { this.top = v; return this; }
        public Builder right(int v) { this.right = v; return this; }
        public Builder bottom(int v) { this.bottom = v; return this; }
        public Builder textSizeSp(float v) { this.textSizeSp = v; return this; }
        public Builder density(float v) { this.density = v; return this; }
        public Builder statusBarWindow(boolean v) { this.statusBarWindow = v; return this; }
        public Builder shadeWindow(boolean v) { this.shadeWindow = v; return this; }
        public Builder keyguardWindow(boolean v) { this.keyguardWindow = v; return this; }
        public Builder aodWindow(boolean v) { this.aodWindow = v; return this; }
        public Builder largeScreen(boolean v) { this.largeScreen = v; return this; }
        public Builder hasStatusBarName(boolean v) { this.hasStatusBarName = v; return this; }
        public Builder hasClockName(boolean v) { this.hasClockName = v; return this; }
        public Builder hasQsName(boolean v) { this.hasQsName = v; return this; }
        public Builder hasDateName(boolean v) { this.hasDateName = v; return this; }

        public ClockViewFacts build() {
            return new ClockViewFacts(this);
        }
    }
}
