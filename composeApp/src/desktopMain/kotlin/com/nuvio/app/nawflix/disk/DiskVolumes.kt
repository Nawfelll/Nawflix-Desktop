package com.nuvio.app.nawflix.disk

import com.nuvio.app.features.servers.ServerMediaKind
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** A disk, or a folder the user chose, whose films Nawflix can show. */
data class DiskVolume(
    val id: String,
    val name: String,
    val root: File,
    /** A drive that comes and goes, as opposed to one that lives inside the computer. */
    val external: Boolean = false,
)

/** What Windows says of a drive letter. */
internal data class Drive(
    val root: File,
    val id: String,
    val label: String,
    val kind: Kind,
    /** Another key or card can take its place without its letter ever going away. */
    val changeable: Boolean,
) {
    enum class Kind { EXTERNAL, INTERNAL, NETWORK }

    val letter: String get() = root.path.take(2)
    val name: String get() = label.ifBlank { "Disque $letter" }
}

internal object DiskVolumes {
    private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    /** The drive Windows is on. It is never offered as a whole. */
    val systemLetter: String = (System.getenv("SystemDrive") ?: "C:").take(2).uppercase()

    /** The letters in use. Asks the disks nothing, so none is woken up. */
    fun roots(): List<File> = if (isWindows) File.listRoots().orEmpty().toList() else emptyList()

    /** Null for an empty card reader, a CD or a locked drive. Can take long for a network drive that is gone. */
    fun describe(root: File): Drive? {
        val type = driveType(root)
        val kind = when (type) {
            DRIVE_REMOVABLE -> Drive.Kind.EXTERNAL
            DRIVE_REMOTE -> Drive.Kind.NETWORK
            DRIVE_FIXED -> if (busType(root) in EXTERNAL_BUSES) Drive.Kind.EXTERNAL else Drive.Kind.INTERNAL
            else -> return null
        }
        return try {
            val store = Files.getFileStore(root.toPath())
            // The number written on the disk when it was formatted recognises it whatever letter it gets.
            val number = (store.getAttribute("volume:vsn") as? Int)?.takeIf { it != 0 }?.let { "%08x".format(it) }
            Drive(root, number ?: "drive${root.path.take(1).lowercase()}", store.name().orEmpty(), kind, changeable = type == DRIVE_REMOVABLE)
        } catch (_: IOException) {
            null
        }
    }

    fun isNetwork(root: File): Boolean = driveType(root) == DRIVE_REMOTE

    /** The videos under [root]. Null when it can no longer be read, for instance unplugged halfway. */
    fun files(root: File): List<DiskFile>? {
        if (root.listFiles() == null) return null
        val found = mutableListOf<DiskFile>()
        val base = root.toPath()
        Files.walkFileTree(base, emptySet(), MAX_DEPTH, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult = when {
                dir == base -> FileVisitResult.CONTINUE
                // isOther: a shortcut to another folder, which could go round in circles.
                attrs.isOther || DiskNames.isSkippedFolder(dir.fileName.toString()) -> FileVisitResult.SKIP_SUBTREE
                else -> FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isDirectory && DiskNames.isVideo(file.fileName.toString())) {
                    found += describe(base.relativize(file).joinToString("/"), attrs.size(), attrs.lastModifiedTime().toMillis())
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, error: IOException): FileVisitResult = FileVisitResult.CONTINUE

            override fun postVisitDirectory(dir: Path, error: IOException?): FileVisitResult = FileVisitResult.CONTINUE
        })
        return found.takeIf { root.listFiles() != null }?.sortedBy { it.path }
    }

    private fun describe(path: String, size: Long, modified: Long): DiskFile {
        val name = DiskNames.read(path)
        return DiskFile(
            path = path,
            size = size,
            modified = modified,
            kind = if (name.isEpisode) ServerMediaKind.SERIES else ServerMediaKind.MOVIE,
            title = name.title.ifBlank { path.substringAfterLast('/').substringBeforeLast('.') },
            year = name.year,
            season = name.season,
            episode = name.episode,
            lastEpisode = name.lastEpisode,
            searchable = name.searchable,
        )
    }

    private fun driveType(root: File): Int =
        runCatching { kernel("GetDriveTypeW").invokeInt(arrayOf(WString(root.path))) }.getOrDefault(DRIVE_FIXED)

    /** How the drive is connected. An external hard drive calls itself a fixed disk: only this tells it from an internal one. */
    private fun busType(root: File): Int? = runCatching {
        val share = FILE_SHARE_READ or FILE_SHARE_WRITE
        // No access to the content is asked for, so no administrator rights are needed.
        val device = kernel("CreateFileW").invokePointer(arrayOf(WString("\\\\.\\${root.path.take(2)}"), 0, share, null, OPEN_EXISTING, 0, null))
        if (device == null || Pointer.nativeValue(device) == INVALID_HANDLE) return null
        try {
            Memory(12).use { query ->
                query.clear()
                Memory(1024).use { answer ->
                    answer.clear()
                    val arguments = arrayOf<Any?>(
                        device, IOCTL_STORAGE_QUERY_PROPERTY, query, query.size().toInt(), answer, answer.size().toInt(), IntByReference(), null,
                    )
                    if (kernel("DeviceIoControl").invokeInt(arguments) != 0) answer.getInt(BUS_TYPE_OFFSET) else null
                }
            }
        } finally {
            kernel("CloseHandle").invokeInt(arrayOf(device))
        }
    }.getOrNull()

    private fun kernel(name: String): Function = NativeLibrary.getInstance("kernel32").getFunction(name, Function.ALT_CONVENTION)

    private const val MAX_DEPTH = 9

    private const val DRIVE_REMOVABLE = 2
    private const val DRIVE_FIXED = 3
    private const val DRIVE_REMOTE = 4

    private const val FILE_SHARE_READ = 1
    private const val FILE_SHARE_WRITE = 2
    private const val OPEN_EXISTING = 3
    private const val INVALID_HANDLE = -1L
    private const val IOCTL_STORAGE_QUERY_PROPERTY = 0x2D1400
    private const val BUS_TYPE_OFFSET = 28L

    /** FireWire, USB, SD and MMC. */
    private val EXTERNAL_BUSES = setOf(4, 7, 12, 13)
}
