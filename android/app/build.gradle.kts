import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---------- config ----------
// المصدر الوحيد للحقيقة: android/app-config.properties
val appConfig = Properties().apply {
    val f = file("../app-config.properties")
    if (f.exists()) f.reader(Charsets.UTF_8).use { load(it) }
}
fun cfg(key: String, def: String): String = (appConfig.getProperty(key) ?: def).trim().ifEmpty { def }

fun resEscape(s: String): String = s
    .replace("\\", "\\\\")
    .replace("'", "\\'")
    .replace("\"", "\\\"")
    .replace("&", "&amp;")
    .replace("<", "&lt;")

val appId = cfg("appId", "com.magmo3t.page")
val appName = cfg("appName", "صفحة")
val baseUrl = cfg("baseUrl", "https://magmo3t-el3mal-build.ct.ws/")
val appVersionCode = cfg("versionCode", "1").toIntOrNull() ?: 1
val appVersionName = cfg("versionName", "1.0")

// keystore: من ملف keystore.properties (يكتبه الـworkflow من الأسرار) أو من -P
val ksProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.reader(Charsets.UTF_8).use { load(it) }
}
fun ks(key: String): String? =
    (ksProps.getProperty(key) ?: (project.findProperty(key) as String?))?.takeIf { it.isNotBlank() }

val ksFile = ks("storeFile")?.let { file(it) }
val hasKeystore = ksFile != null && ksFile.exists()

// ---------- android ----------
android {
    namespace = "com.magmo3t.page"
    compileSdk = 35

    defaultConfig {
        applicationId = appId
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        resValue("string", "app_name", resEscape(appName))
        resValue("string", "base_url", resEscape(baseUrl))
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = ksFile
                storePassword = ks("storePassword")
                keyAlias = ks("keyAlias")
                keyPassword = ks("keyPassword")
                // HIS 16 Dec: مفاتيح المشاريع الجديدة PKCS12 مش JKS، لازم النوع يتحدد.
                storeType = ks("storeType") ?: "JKS"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // من غير keystore (أول تجربة) بنوقّع بمفتاح الـdebug عشان الملف يتنصب ويتجرب.
            signingConfig = if (hasKeystore) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = false
    }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module")
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
}
