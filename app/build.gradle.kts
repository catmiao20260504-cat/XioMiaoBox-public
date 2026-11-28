import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.util.Locale
import java.util.Random

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

abstract class GenerateLauncherIcon : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Input
    abstract val fixedSeed: Property<String>

    init {

        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun generate() {
        val seed = fixedSeed.get().toLongOrNull() ?: System.nanoTime()
        val rnd = Random(seed)

        val shell = ArrayList<Triple<Int, Int, Int>>()
        for (i in 0..2) for (j in 0..2) for (k in 0..2) {
            if (i == 2 || j == 2 || k == 2) shell.add(Triple(i, j, k))
        }
        shell.shuffle(rnd)
        val missingCount = 3 + rnd.nextInt(3)
        val missing = shell.take(missingCount).toSet()

        val cubes = ArrayList<Triple<Int, Int, Int>>()
        for (i in 0..2) for (j in 0..2) for (k in 0..2) {
            val c = Triple(i, j, k)
            if (c !in missing) cubes.add(c)
        }
        cubes.sortBy { it.first + it.second + it.third }

        fun f(v: Double): String = String.format(Locale.ROOT, "%.2f", v)

        val a = 11.0
        val cx = 54.0
        val cy = 54.0
        val s = 0.86
        val pad = (1.0 - s) / 2.0

        fun px(x: Double, y: Double) = cx + (x - y) * 0.8660254 * a
        fun py(x: Double, y: Double, z: Double) = cy + (x + y) * 0.5 * a - z * a
        fun pt(x: Double, y: Double, z: Double) = f(px(x, y)) + "," + f(py(x, y, z))

        fun face(p: List<Triple<Double, Double, Double>>, fill: String, stroke: String?): String {
            val d = StringBuilder()
            p.forEachIndexed { n, v -> d.append(if (n == 0) "M" else "L").append(pt(v.first, v.second, v.third)) }
            d.append("Z")
            val sb = StringBuilder("    <path\n        android:fillColor=\"").append(fill).append("\"\n")
            if (stroke != null) {
                sb.append("        android:strokeColor=\"").append(stroke).append("\"\n")
                sb.append("        android:strokeWidth=\"0.4\"\n")
                sb.append("        android:strokeLineJoin=\"round\"\n")
            }
            sb.append("        android:pathData=\"").append(d).append("\" />\n")
            return sb.toString()
        }

        fun cubeXml(c: Triple<Int, Int, Int>, top: String, left: String, right: String, stroke: String?): String {
            val x0 = c.first + pad
            val y0 = c.second + pad
            val z0 = c.third + pad
            val x1 = x0 + s
            val y1 = y0 + s
            val z1 = z0 + s
            val sb = StringBuilder()

            sb.append(face(listOf(Triple(x0, y1, z0), Triple(x1, y1, z0), Triple(x1, y1, z1), Triple(x0, y1, z1)), left, stroke))
            sb.append(face(listOf(Triple(x1, y0, z0), Triple(x1, y1, z0), Triple(x1, y1, z1), Triple(x1, y0, z1)), right, stroke))
            sb.append(face(listOf(Triple(x0, y0, z1), Triple(x1, y0, z1), Triple(x1, y1, z1), Triple(x0, y1, z1)), top, stroke))
            return sb.toString()
        }

        val head = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
            "    android:width=\"108dp\"\n    android:height=\"108dp\"\n" +
            "    android:viewportWidth=\"108\"\n    android:viewportHeight=\"108\">\n"

        val fg = StringBuilder(head)
        for (c in cubes) fg.append(cubeXml(c, "#66E8F8FF", "#389FD8FF", "#4DC9B8FF", "#99FFFFFF"))
        fg.append("</vector>\n")

        val mono = StringBuilder(head)
        for (c in cubes) mono.append(cubeXml(c, "#FFFFFFFF", "#B3FFFFFF", "#66FFFFFF", null))
        mono.append("</vector>\n")

        fun glow(cxx: Double, cyy: Double, r: Double, color: String): String =
            "    <path android:pathData=\"M" + f(cxx - r) + "," + f(cyy) +
                "a" + f(r) + "," + f(r) + " 0 1,0 " + f(2 * r) + ",0" +
                "a" + f(r) + "," + f(r) + " 0 1,0 -" + f(2 * r) + ",0Z\">\n" +
                "        <aapt:attr name=\"android:fillColor\">\n" +
                "            <gradient\n                android:type=\"radial\"\n" +
                "                android:centerX=\"" + f(cxx) + "\"\n                android:centerY=\"" + f(cyy) + "\"\n" +
                "                android:gradientRadius=\"" + f(r) + "\">\n" +
                "                <item android:offset=\"0\" android:color=\"#99" + color + "\" />\n" +
                "                <item android:offset=\"1\" android:color=\"#00" + color + "\" />\n" +
                "            </gradient>\n        </aapt:attr>\n    </path>\n"

        val bg = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
            "    xmlns:aapt=\"http://schemas.android.com/aapt\"\n" +
            "    android:width=\"108dp\"\n    android:height=\"108dp\"\n" +
            "    android:viewportWidth=\"108\"\n    android:viewportHeight=\"108\">\n" +
            "    <path android:pathData=\"M0,0h108v108h-108z\">\n" +
            "        <aapt:attr name=\"android:fillColor\">\n" +
            "            <gradient\n                android:type=\"linear\"\n" +
            "                android:startX=\"0\"\n                android:startY=\"0\"\n" +
            "                android:endX=\"108\"\n                android:endY=\"108\">\n" +
            "                <item android:offset=\"0\" android:color=\"#FF0B1230\" />\n" +
            "                <item android:offset=\"1\" android:color=\"#FF1B0B3A\" />\n" +
            "            </gradient>\n        </aapt:attr>\n    </path>\n" +
            glow(22.0, 24.0, 62.0, "2EE6A6") +
            glow(92.0, 30.0, 52.0, "4C6DFF") +
            glow(84.0, 92.0, 60.0, "B04CFF") +
            "</vector>\n"

        val adaptive = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<adaptive-icon xmlns:android=\"http://schemas.android.com/apk/res/android\">\n" +
            "    <background android:drawable=\"@drawable/ic_launcher_background\" />\n" +
            "    <foreground android:drawable=\"@drawable/ic_launcher_foreground\" />\n" +
            "    <monochrome android:drawable=\"@drawable/ic_launcher_monochrome\" />\n" +
            "</adaptive-icon>\n"

        val root = outputDir.get().asFile
        root.deleteRecursively()
        val drawable = File(root, "drawable").also { it.mkdirs() }
        val mipmap = File(root, "mipmap-anydpi").also { it.mkdirs() }
        File(drawable, "ic_launcher_foreground.xml").writeText(fg.toString())
        File(drawable, "ic_launcher_monochrome.xml").writeText(mono.toString())
        File(drawable, "ic_launcher_background.xml").writeText(bg)
        File(mipmap, "ic_launcher.xml").writeText(adaptive)

        logger.lifecycle(
            "[icon] seed=" + seed + "  缺 " + missing.size + " 塊: " +
                missing.joinToString(" ") { "(" + it.first + "," + it.second + "," + it.third + ")" }
        )
    }
}

val generateLauncherIcon = tasks.register<GenerateLauncherIcon>("generateLauncherIcon") {
    outputDir.set(layout.buildDirectory.dir("generated/icon/res"))
    fixedSeed.set(providers.gradleProperty("iconSeed").orElse(""))
}

tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(generateLauncherIcon) }

android {
    namespace = "com.xiomiao.box"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xiomiao.box"
        minSdk = 33
        targetSdk = 35
        versionCode = 28
        versionName = "0.12.0"
        buildConfigField("boolean", "CDEBUG", "false")
    }

    val xioKeystore = System.getenv("XIO_KEYSTORE_PATH")
    if (xioKeystore != null) {
        signingConfigs {
            create("xio") {
                storeFile = file(xioKeystore)
                storePassword = System.getenv("XIO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("XIO_KEY_ALIAS")
                keyPassword = System.getenv("XIO_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("xio")?.let { signingConfig = it }
        }

        create("cdebug") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".cdebug"
            versionNameSuffix = "-cdebug"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
            signingConfigs.findByName("xio")?.let { signingConfig = it }
            buildConfigField("boolean", "CDEBUG", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("xio")?.let { signingConfig = it }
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
        compose = true
        buildConfig = true
    }
    sourceSets.getByName("main").res.srcDir(generateLauncherIcon.flatMap { it.outputDir })
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs {

            useLegacyPackaging = true
            keepDebugSymbols += "**/*.so"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("com.termux.termux-app:terminal-view:0.118.0")

    implementation("org.apache.commons:commons-compress:1.26.1")
    implementation("org.tukaani:xz:1.10")

    implementation("org.osmdroid:osmdroid-android:6.1.20")

    implementation("androidx.exifinterface:exifinterface:1.3.7")
}
