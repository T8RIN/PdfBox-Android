# Migrating from 2.x

PdfBox-Android 3.0.8 requires Android 7.0 (API 24). For the old API or earlier Android
versions, use [2.0.37](https://github.com/T8RIN/PdfBox-Android/tree/master).

Replace your existing dependency with [3.0.8](README.md#-installation).
Keep the `com.tom_roush` imports and `PDFBoxResourceLoader.init(applicationContext)`.

```kotlin
import com.tom_roush.pdfbox.Loader

Loader.loadPDF(context, uri, password).use { document ->
    // Save to a different file
    document.save(output)
}
```

| 2.x | 3.x |
| --- | --- |
| `PDDocument.load(file)` | `Loader.loadPDF(file)` |
| `PDDocument.load(bytes, password)` | `Loader.loadPDF(bytes, password)` |
| `PDDocument.load(stream)` | `Loader.loadPDF(RandomAccessReadBuffer(stream))` |
| `PDDocument(memory)` | `PDDocument(memory.streamCache)` |
| `merger.addSource(stream)` | `merger.addSource(context, uri)` or `merger.addSource(RandomAccessReadBuffer(stream))` |
| `merger.mergeDocuments(memory)` | `merger.mergeDocuments(memory.streamCache)` |
| `PDType1Font.HELVETICA` | `PDType1Font(Standard14Fonts.FontName.HELVETICA)` |
| `TTFParser(false, true).parse(stream)` | `TTFParser().parse(RandomAccessReadBuffer(stream))` |
| `parser.parse()` followed by `parser.tokens` | `val tokens = parser.parse()` |

### Files and streams

- `Loader.loadPDF(file)` reads on demand. Keep the file available until the document is closed.
- `Loader.loadPDF(context, uri)` copies the input, including asset slices and pipes, before closing the provider. The default stream cache keeps up to 16 MiB in memory and writes the rest to `context.cacheDir`.
- `RandomAccessReadBuffer(stream)` copies the input to memory. Close the stream yourself or use `RandomAccessReadBuffer.createBufferFromStream(stream)`.

### Merging content URIs

```kotlin
fun merge(context: Context, sources: List<Uri>, output: File) {
    val cache = MemoryUsageSetting.setupMixed(16L * 1024 * 1024)
        .setTempDir(context.cacheDir)
    PDFMergerUtility().apply {
        sources.forEach { addSource(context, it) }
        destinationFileName = output.absolutePath
        mergeDocuments(cache.streamCache)
    }
}
```

Use a separate output file. URI sources are opened one at a time when the merge runs.
Keep read access to them until it finishes.

### Editing

- Color components now take floats in the range `0f..1f`. Divide 8-bit RGB values by `255f`.
- In custom stream engines, override `showGlyph(matrix, font, code, displacement)` and call `font.toUnicode(code)` when you need text. Path winding rules are integers.
- Saving uses compressed objects by default. Use `document.save(output, CompressParameters.NO_COMPRESSION)` when you need the classic cross-reference table.

See the [Apache PDFBox 3 migration guide](https://pdfbox.apache.org/3.0/migration.html) for other API changes.
