plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "hr.juso.triode"
    compileSdk = 35
    defaultConfig { applicationId = "hr.juso.triode"; minSdk = 26; targetSdk = 35; versionCode = 10; versionName = "0.6.0" }
    val key = file(System.getenv("TRIODE_KEY") ?: "../key.jks")      // your own key, not in the source
    signingConfigs { if (key.exists()) create("rel") { storeFile = key; storePassword = System.getenv("TRIODE_PASS"); keyAlias = "triode"; keyPassword = System.getenv("TRIODE_PASS") } }
    buildTypes { release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"); signingConfig = signingConfigs.findByName("rel") ?: signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } ; it.maxHeapSize = "2g" } } }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("firmware"))
    lint { checkReleaseBuilds = false }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
tasks.withType<Test> { System.getenv("ROBO_DIR")?.let { systemProperty("robolectric.offline", "true"); systemProperty("robolectric.dependency.dir", it) }; systemProperty("robolectric.graphicsMode", "NATIVE"); maxHeapSize = "3g"; outputs.upToDateWhen { false } }
// the firmware the app puts on the FM-1: the package ./build.sh --release left, without which the app only takes files
val firmware = tasks.register<Copy>("firmware") { from("../../app/build") { include("triode.fwsc") }; into(layout.buildDirectory.dir("firmware")) }
tasks.named("preBuild") { dependsOn(firmware) }
