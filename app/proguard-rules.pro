# ClockSeconds release shrinkage: keep only reflection/Xposed entry points.
-keep class io.github.kelebao.colorosclockseconds.hook.ClockSecondsModule {
    public <init>();
    public void handleLoadPackage(...);
}
-keep class io.github.kelebao.colorosclockseconds.hook.ClockSecondsModule$** { *; }
-keep class io.github.kelebao.colorosclockseconds.BuildConfig { *; }
-keep interface de.robv.android.xposed.** { *; }
-keep class de.robv.android.xposed.** { *; }
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
# API 102 入口：java_init.list 按类名反射加载 ModernEntry，绝不能混淆/移除。
-keep class io.github.kelebao.colorosclockseconds.ModernEntry { *; }
-keep class io.github.libxposed.api.** { *; }
