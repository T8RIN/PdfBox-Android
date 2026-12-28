<div align="center">

<img src="./sample/src/main/ic_launcher-playstore.png" alt="PdfBox-Android" width="168" />

# PdfBox-Android

Android port of [Apache PDFBox](https://pdfbox.apache.org/), used in [Image Toolbox](https://github.com/T8RIN/ImageToolbox)

<a href="https://jitpack.io/#T8RIN/PdfBox-Android/3.0.8"><img alt="JitPack 3.0.8" src="https://img.shields.io/badge/JitPack-3.0.8-a1168e?style=for-the-badge&logo=github"/></a>
<a href="https://pdfbox.apache.org/3.0/"><img alt="Apache PDFBox 3.0.x" src="https://img.shields.io/badge/PDFBox-3.0.x-ff566f?style=for-the-badge&logo=apache&logoColor=white"/></a>
<img alt="Android API 24+" src="https://img.shields.io/badge/Api%2024+-50f270?logo=android&logoColor=black&style=for-the-badge"/>

[Sample app](sample/src/main) • [Migrating from 2.x](MIGRATION.md)

</div>

| Version | Android | Open a PDF | Branch |
| :--- | :--- | :--- | :--- |
| [3.0.8](https://github.com/T8RIN/PdfBox-Android/releases/tag/3.0.8) | 7.0+ | `Loader.loadPDF(file)` | [3.0.x](https://github.com/T8RIN/PdfBox-Android/tree/3.0.x) |
| [2.0.37](https://github.com/T8RIN/PdfBox-Android/releases/tag/2.0.37) | 4.0+ | `PDDocument.load(file)` | [master](https://github.com/T8RIN/PdfBox-Android/tree/master) |

Use **3.x** for new projects. If you're updating [Tom Roush's port](https://github.com/TomRoush/PdfBox-Android)
and want to keep `PDDocument.load()`, use [2.0.37](https://github.com/T8RIN/PdfBox-Android/tree/master).

## 📦 Installation

Keep only one PdfBox-Android dependency. Both versions use the same `com.tom_roush` packages.

`settings.gradle.kts`

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

`build.gradle.kts`

```kotlin
dependencies {
    implementation("com.github.T8RIN:PdfBox-Android:3.0.8")
}
```

## 🛠️ Usage

In `Application.onCreate()`

```kotlin
PDFBoxResourceLoader.init(applicationContext)
```

Render the first page from a `Uri` on a worker thread.

```kotlin
val preview = Loader.loadPDF(context, uri).use { document ->
    if (document.numberOfPages == 0) null
    else PDFRenderer(document).renderImageWithDPI(0, 144f)
}
```

<details>
<summary>Extract text</summary>

```kotlin
fun extractText(file: File): String = Loader.loadPDF(file).use { document ->
    PDFTextStripper().getText(document)
}
```

For rotated labels in drawings and tables, call `setHandleRotatedText(true)` before `getText()`.

</details>

[Merge PDFs](MIGRATION.md#merging-content-uris) • [Create a PDF, fill a form or add a password](sample/src/main/java/com/tom_roush/pdfbox/sample/MainActivity.java)

<details>
<summary>Print a PDF</summary>

Keep the document open until the print job finishes.

```kotlin
val adapter = PDFPageable(document).createPrintDocumentAdapter(activity, name)
val manager = activity.getSystemService(PrintManager::class.java)
manager?.print(name, adapter, null)
```

</details>

<details>
<summary>JPEG 2000</summary>

For PDFs with JPEG 2000 images (`JPXDecode`), add
[jp2decoder](https://github.com/T8RIN/ImageToolboxLibs/tree/master/libs/jp2decoder).
Skip this dependency if you already use the codec.

```kotlin
android {
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    implementation("com.github.T8RIN.ImageToolboxLibs:jp2decoder:9.0.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
```

See the [sample build configuration](sample/build.gradle) for the SDK settings used with this codec.

</details>

<details>
<summary>Running the tests</summary>

Build with JDK 21 and Android SDK 37.1. Run the Android tests with an emulator on API 24+.

```shell
./gradlew :library:testDebugUnitTest
./gradlew --no-parallel :library:connectedDebugAndroidTest :sample:connectedDebugAndroidTest
```

Some tests download sample files from Apache on first use. The sample app also tests
JPEG 2000 encoding and decoding with the native codec.

</details>

Android uses `Bitmap`, `Canvas` and `Path` in place of Java2D. Font substitution, transparency
and colors may differ from desktop PDFBox. Unsupported ICC profiles use their alternate color space.

## ❤️ Credits

Thanks to [Apache PDFBox](https://github.com/apache/pdfbox),
[Apache JBIG2 ImageIO](https://github.com/apache/pdfbox-jbig2),
[Adobe CMap Resources](https://github.com/adobe-type-tools/cmap-resources), [Tom Roush](https://github.com/TomRoush)
and everyone who contributed to the Android port. This fork builds on work by
[wiskeone](https://github.com/TomRoush/PdfBox-Android/pull/594),
[Tlanglord](https://github.com/TomRoush/PdfBox-Android/pull/561),
[4brunu](https://github.com/TomRoush/PdfBox-Android/pull/502),
[xsooy](https://github.com/TomRoush/PdfBox-Android/pull/445) and
[anyongjin](https://github.com/TomRoush/PdfBox-Android/pull/388).

## ⚖️ License

[Apache License 2.0](LICENSE.txt) • [Notices](NOTICE.txt)
