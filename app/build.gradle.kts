plugins {
    id("com.android.application")
}

val releaseStoreFile = providers.environmentVariable("RELEASE_KEYSTORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("RELEASE_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }
if (!hasReleaseSigning) {
    throw GradleException(
        "RELEASE_KEYSTORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS and RELEASE_KEY_PASSWORD " +
            "are required: all four variants use the production signing key"
    )
}

android {
    namespace = "io.github.kelebao.colorosclockseconds"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "io.github.kelebao.colorosclockseconds"
        minSdk = 29
        targetSdk = 35
        versionCode = 814
        versionName = "1.8.19"
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file(requireNotNull(releaseStoreFile))
            storePassword = requireNotNull(releaseStorePassword)
            keyAlias = requireNotNull(releaseKeyAlias)
            keyPassword = requireNotNull(releaseKeyPassword)
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("boolean", "ENABLE_DIAGNOSTICS", "false")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            versionNameSuffix = "-test.clockprobe"
            buildConfigField("boolean", "ENABLE_DIAGNOSTICS", "true")
            // debug 也使用生产 key 签名，便于直接覆盖现网 release 包；缺 RELEASE_* 环境变量时上面的门禁已让构建失败
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // 启用 BuildConfig 生成（AGP 8.x 默认关闭），release 构建由 BuildConfig.DEBUG 门控排查日志。

    flavorDimensions += "xposedapi"
    productFlavors {
        // legacy: old framework, entry = assets/xposed_init
        create("legacy") {
            dimension = "xposedapi"
        }
        // modern: libxposed API 102, entry = META-INF/xposed/java_init.list, separate appId
        create("modern") {
            dimension = "xposedapi"
            applicationIdSuffix = ".modern"
            versionNameSuffix = "-api102"
        }
    }
    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // 改用 legacy Xposed API（与 betterclock 一致，已在 ColorOS 15 真机验证不崩溃）
    add("legacyCompileOnly", "de.robv.android.xposed:api:82")
    add("modernCompileOnly", "io.github.libxposed:api:102.0.0")
    // 单元测试（纯函数测试，不依赖 Android 运行时）
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}