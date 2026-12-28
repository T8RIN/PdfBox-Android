<div align="center">

<img src="./sample/src/main/ic_launcher-playstore.png" alt="PdfBox-Android" width="168" />

# PdfBox-Android

Android port of [Apache PDFBox](https://pdfbox.apache.org/), used in [Image Toolbox](https://github.com/T8RIN/ImageToolbox)

<a href="https://jitpack.io/#T8RIN/PdfBox-Android/2.0.37"><img alt="JitPack 2.0.37" src="https://img.shields.io/badge/JitPack-2.0.37-a1168e?style=for-the-badge&logo=github"/></a>
<a href="https://pdfbox.apache.org/2.0/"><img alt="Apache PDFBox 2.0.x" src="https://img.shields.io/badge/PDFBox-2.0.x-ff566f?style=for-the-badge&logo=apache&logoColor=white"/></a>
<img alt="Android API 14+" src="https://img.shields.io/badge/Api%2014+-50f270?logo=android&logoColor=black&style=for-the-badge"/>

[Sample app](sample/src/main) • [Migrating from 2.x](https://github.com/T8RIN/PdfBox-Android/blob/3.0.x/MIGRATION.md)

</div>

| Version | Android | Open a PDF | Branch |
| :--- | :--- | :--- | :--- |
| [3.0.8](https://github.com/T8RIN/PdfBox-Android/releases/tag/3.0.8) | 7.0+ | `Loader.loadPDF(file)` | [3.0.x](https://github.com/T8RIN/PdfBox-Android/tree/3.0.x) |
| [2.0.37](https://github.com/T8RIN/PdfBox-Android/releases/tag/2.0.37) | 4.0+ | `PDDocument.load(file)` | [master](https://github.com/T8RIN/PdfBox-Android/tree/master) |

This is the **2.x** branch. If you use [Tom Roush's library](https://github.com/TomRoush/PdfBox-Android),
replace `com.tom-roush:pdfbox-android` with the dependency below. Keep your `com.tom_roush` imports.

For new projects on Android 7.0+ see [3.0.x](https://github.com/T8RIN/PdfBox-Android/tree/3.0.x).
It uses the new Apache API and saves compressed PDFs by default.

## 📦 Installation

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
    implementation("com.github.T8RIN:PdfBox-Android:2.0.37")
}
```

The library supports Android 4.0+ (API 14). Some features require Android 4.4+ (API 19).

## 🛠️ Usage

Initialize the resource loader once in `Application.onCreate()`, before using any PDFBox classes.

```kotlin
PDFBoxResourceLoader.init(applicationContext)
```

### Render the first page

```kotlin
fun renderPreview(file: File): Bitmap? = PDDocument.load(file).use { document ->
    if (document.numberOfPages == 0) return null
    PDFRenderer(document).renderImageWithDPI(0, 144f)
}
```

### Extract text

```kotlin
fun extractText(file: File): String = PDDocument.load(file).use { document ->
    PDFTextStripper().getText(document)
}
```

For drawings and tables with rotated labels, try `setHandleRotatedText(true)` on the
stripper before calling `getText()`. It's disabled by default to preserve reading order.

Run PDF operations off the main thread. For more examples, check out the [sample app](sample/src/main).

## 🖼️ JPEG 2000

For PDFs with JPEG 2000 images (`JPXDecode`), add
[jp2decoder](https://github.com/T8RIN/ImageToolboxLibs/tree/master/libs/jp2decoder).
The native codec is optional. Apps that already use it need no extra dependency.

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

## ✨ What's new

- PDFBox and FontBox 2.0.37, with fixes for page splitting, bookmarks and form appearances.
- Text extraction honors `ActualText` replacements, including ligatures.
- Repeated page renders keep glyph outlines intact.
- Indexed, Separation, DeviceN and Pattern colors, stencil masks and tiling patterns.
- All seven PDF shading types, from function-based, axial and radial gradients to Gouraud, Coons and tensor meshes.
- Bouncy Castle 1.87 for encryption and signatures, without replacing Android's security provider.

Android rendering has a few limits. ICC profiles use their alternate color space and CMYK
JPEG output depends on the platform decoder. Curved patches are approximated
with triangles, so fine details can differ at high zoom.

## 🧪 Tests

Build with JDK 21 and Android SDK 37.1. Run the Android tests with an emulator on API 24+.

```shell
./gradlew :library:testDebugUnitTest
./gradlew --no-parallel :library:connectedDebugAndroidTest :sample:connectedDebugAndroidTest
```

Some tests download sample files from Apache on first use. The sample app also tests
JPEG 2000 encoding and decoding with the native codec.

## ❤️ Credits

Thanks to [Apache PDFBox](https://github.com/apache/pdfbox), [Tom Roush](https://github.com/TomRoush)
and everyone who contributed to the Android port. This fork builds on work by
[wiskeone](https://github.com/TomRoush/PdfBox-Android/pull/594),
[Tlanglord](https://github.com/TomRoush/PdfBox-Android/pull/561),
[4brunu](https://github.com/TomRoush/PdfBox-Android/pull/502),
[xsooy](https://github.com/TomRoush/PdfBox-Android/pull/445) and
[anyongjin](https://github.com/TomRoush/PdfBox-Android/pull/388).

## ⚖️ License

[Apache License 2.0](LICENSE.txt) • [Notices](NOTICE.txt)
