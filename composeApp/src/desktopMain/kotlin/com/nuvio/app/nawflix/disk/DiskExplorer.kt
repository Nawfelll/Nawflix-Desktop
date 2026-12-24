package com.nuvio.app.nawflix.disk

import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import java.awt.Desktop
import java.io.File

/** Shows files where they are, in the Windows file explorer. */
internal object DiskExplorer {
    /** Opens the folder of [file] with [file] selected. Returns false when it is no longer there. */
    fun show(file: File): Boolean {
        if (!file.exists()) return false
        // Windows wants its own thread for this, and a slow disk must not freeze the app.
        Thread({
            if (!select(file)) runCatching { Desktop.getDesktop().open(file.parentFile ?: file) }
        }, "show-file").start()
        return true
    }

    /** The program explorer.exe would misread names with a comma, so Windows is asked directly. */
    private fun select(file: File): Boolean = runCatching {
        val ole = NativeLibrary.getInstance("ole32")
        val shell = NativeLibrary.getInstance("shell32")
        fun NativeLibrary.function(name: String): Function = getFunction(name, Function.ALT_CONVENTION)
        val started = ole.function("CoInitializeEx").invokeInt(arrayOf(null, SINGLE_THREAD)) >= 0
        try {
            val item: Pointer = shell.function("ILCreateFromPathW").invokePointer(arrayOf(WString(file.absolutePath))) ?: return false
            try {
                shell.function("SHOpenFolderAndSelectItems").invokeInt(arrayOf(item, 0, null, 0)) >= 0
            } finally {
                shell.function("ILFree").invokeVoid(arrayOf(item))
            }
        } finally {
            if (started) ole.function("CoUninitialize").invokeVoid(emptyArray())
        }
    }.getOrDefault(false)

    private const val SINGLE_THREAD = 2
}

/** What to show for a series: its folder, or its first file when it has none of its own. */
internal fun placeOf(files: List<DiskFile>): String {
    val first = files.minOf { it.path }
    val folders = files.map { it.path.split('/').dropLast(1) }
    if (folders.distinct().size == 1) return first
    val common = folders.reduce { shared, folder -> shared.zip(folder).takeWhile { (a, b) -> a == b }.map { it.first } }
    return common.joinToString("/").ifEmpty { first }
}
