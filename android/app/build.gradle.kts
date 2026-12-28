plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "jp.personal.ginga"
    compileSdk = 36

    defaultConfig {
        applicationId = "jp.personal.ginga"
        minSdk = 29
        targetSdk = 36
        // CI では実行番号を使い、ビルドごとに増やす（上書き更新できるように）
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "3.3.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // 署名を固定する（更新のたびにアンインストールしなくて済むように）。鍵は公開していないので、無ければ手元の既定の鍵で署名する
        val key = file("signing/debug.p12")
        if (key.exists()) getByName("debug") {
            storeFile = key
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "pkcs12"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

/** Web 版の index.html と JS をそのまま取り込み、外部から読む部分だけ同梱版に差し替える */
abstract class WebAssets : DefaultTask() {
    @get:InputFiles abstract val web: ConfigurableFileCollection
    @get:InputFiles abstract val works: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction
    fun run() {
        val dir = out.get().asFile.resolve("ginga").apply { deleteRecursively(); mkdirs() }
        web.files.forEach { f ->
            if (f.extension != "html") { f.copyTo(dir.resolve(f.name)); return@forEach }
            val html = f.readText()
                .replace(Regex("""<link [^>]*fonts\.[^>]*>\s*"""), "")
                .replace(Regex("""<script src="https://[^"]*three\.min\.js"[^>]*>"""), """<script src="three.min.js">""")
                .replace("</style>", "@font-face{font-family:\"Zen Antique\";src:url(../zen-antique.ttf)}\n.wall #quote{font-family:var(--display)}\n</style>")
                // 壁紙の印は、本文より先に付ける。作品の JS が付けるのを待つと、読み込みの間だけ Web 版のボタンが見える
                .replace("<head>", "<head>\n<script>if(location.hash==='#wallpaper')document.documentElement.classList.add('wall')</script>")
            check("classList.add('wall')</script>" in html) { "${f.name} に <head> がありません" }
            check("https://" !in html && """<script src="three.min.js">""" in html) { "${f.name} に外部の読み込みが残っています" }
            if (f.name != "index.html") { dir.resolve(f.name).writeText(html); return@forEach }   // 独立した作品
            dir.resolve("ginga.html").writeText(html)
            // 物語メーカー: works/ の部品を全部読み込み、組み合わせる
            val tag = "<script src=\"works/ginga.js\"></script>"
            check(tag in html)
            dir.resolve("mix.html").writeText(html.replace(tag, "<script src=\"mix.js\"></script>\n" + works.files.joinToString("\n") { "<script src=\"works/${it.name}\"></script>" } + "\n<script>Mix.make()</script>"))
        }
        works.files.forEach { it.copyTo(dir.resolve("works/${it.name}")) }
    }
}

val webAssets = tasks.register<WebAssets>("webAssets") {
    val root = rootProject.projectDir.parentFile
    web.from(listOf("index.html", "kit.js", "shaders.js", "sound.js", "main.js", "mix.js", "shell.js", "meter.js", "ukishima.html",
        "taketori.html", "tanabata.html", "urashima.html", "snowqueen.html", "kaitei.html", "senya.html", "ningyo.html", "alice.html", "peterpan.html",
        "yodaka.html", "kumonoito.html", "saiyuki.html", "nutcracker.html", "icarus.html", "jack.html", "ibarahime.html", "takarajima.html", "hakugei.html", "getsusekai.html", "chitei.html").map { root.resolve(it) })
    web.from(file("vendor/three.min.js"))
    works.from(root.resolve("works").listFiles { f -> f.extension == "js" }!!.sorted())
}

androidComponents {
    onVariants { it.sources.assets?.addGeneratedSourceDirectory(webAssets, WebAssets::out) }
}
