package desktop

import com.sun.jna.Native
import com.sun.jna.platform.win32.*
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.slf4j.LoggerFactory
import java.awt.Window
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.*

internal object WindowsDesktop {
    val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
    private val logger = LoggerFactory.getLogger(WindowsDesktop::class.java)
    private val foreground by lazy { Native.load("user32", ForegroundApi::class.java) }
    private const val SYSTEM_SID = "S-1-5-18"
    private val additionalWritePermissions = setOf(
        AclEntryPermission.WRITE_DATA,
        AclEntryPermission.APPEND_DATA,
        AclEntryPermission.WRITE_NAMED_ATTRS,
        AclEntryPermission.WRITE_ATTRIBUTES,
        AclEntryPermission.DELETE,
        AclEntryPermission.DELETE_CHILD,
        AclEntryPermission.WRITE_ACL,
        AclEntryPermission.WRITE_OWNER,
    )
    private val fullControlPermissions = AclEntryPermission.entries.toSet()

    fun sessionId(pid: Long): Int? {
        if (!isWindows || pid !in 1..0xffffffffL) return null
        val session = IntByReference()
        return if (Kernel32.INSTANCE.ProcessIdToSessionId(pid.toInt(), session)) session.value else null
    }

    fun allowForeground(pid: Long) {
        if (!isWindows || pid !in 1..0xffffffffL) return
        try {
            foreground.AllowSetForegroundWindow(pid.toInt())
        } catch (failure: RuntimeException) {
            logger.debug("Could not transfer foreground permission", failure)
        }
    }

    fun bringToFront(window: Window, taskbarWindow: Window) {
        if (!isWindows || !window.isShowing) return
        try {
            val handle = HWND(Native.getWindowPointer(window))
            if (!User32.INSTANCE.SetForegroundWindow(handle)) {
                val flash = WinUser.FLASHWINFO().apply {
                    hWnd = HWND(Native.getWindowPointer(taskbarWindow))
                    dwFlags = WinUser.FLASHW_TRAY
                    uCount = 3
                }
                User32.INSTANCE.FlashWindowEx(flash)
            }
        } catch (failure: RuntimeException) {
            logger.debug("Could not activate the Windows window", failure)
        }
    }

    fun ensurePrivateDirectory(directory: Path) {
        val account = currentAccount()
        if (Files.notExists(directory, NOFOLLOW_LINKS)) {
            createPrivateDirectory(directory, account.sidString)
        }

        val attributes = Kernel32.INSTANCE.GetFileAttributes(directory.toString())
        check(Files.isDirectory(directory, NOFOLLOW_LINKS) && attributes and WinNT.FILE_ATTRIBUTE_REPARSE_POINT == 0) {
            "Invalid runtime directory: $directory"
        }
        val principals = directory.fileSystem.userPrincipalLookupService
        val user = principals.lookupPrincipalByName(account.fqn)
        val system = principals.lookupPrincipalByName(Advapi32Util.getAccountBySid(SYSTEM_SID).fqn)
        val acl = Files.getFileAttributeView(directory, AclFileAttributeView::class.java, NOFOLLOW_LINKS)
            ?: error("ACL view is unavailable: $directory")
        check(isAcceptableRuntimeAcl(acl.owner, user, system, acl.acl)) {
            "Runtime directory is not private: $directory"
        }
    }

    /**
     * Read access from a managed security or development group is harmless for the directory itself.
     * Write-capable entries would let another principal replace the lock or endpoint, so those remain forbidden.
     */
    internal fun isAcceptableRuntimeAcl(
        owner: UserPrincipal?,
        user: UserPrincipal,
        system: UserPrincipal,
        entries: List<AclEntry>,
    ): Boolean {
        if (owner == null || !samePrincipal(owner, user)) return false
        return entries.none { entry ->
            entry.type() == AclEntryType.ALLOW &&
                !samePrincipal(entry.principal(), user) &&
                !samePrincipal(entry.principal(), system) &&
                entry.permissions().any(additionalWritePermissions::contains)
        }
    }

    /**
     * The endpoint contains the authentication token used to wake the primary process.
     * Keep it readable and writable only by the current user and SYSTEM even when the parent directory
     * has a benign read-only ACE inherited from the host environment.
     */
    fun ensurePrivateFile(file: Path) {
        if (!isWindows) return
        check(Files.isRegularFile(file, NOFOLLOW_LINKS)) { "Invalid runtime file: $file" }

        val account = currentAccount()
        val principals = file.fileSystem.userPrincipalLookupService
        val user = principals.lookupPrincipalByName(account.fqn)
        val system = principals.lookupPrincipalByName(Advapi32Util.getAccountBySid(SYSTEM_SID).fqn)
        val acl = Files.getFileAttributeView(file, AclFileAttributeView::class.java, NOFOLLOW_LINKS)
            ?: error("ACL view is unavailable: $file")

        val privateAcl = listOf(
            AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(user)
                .setPermissions(fullControlPermissions)
                .build(),
            AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(system)
                .setPermissions(fullControlPermissions)
                .build(),
        )
        acl.acl = privateAcl
        check(hasPrivateFileAcl(acl.acl, user, system)) { "Could not secure runtime file: $file" }
    }

    private fun hasPrivateFileAcl(
        entries: List<AclEntry>,
        user: UserPrincipal,
        system: UserPrincipal,
    ): Boolean = entries.size == 2 && entries.all { entry ->
        entry.type() == AclEntryType.ALLOW &&
            entry.permissions() == fullControlPermissions &&
            (samePrincipal(entry.principal(), user) || samePrincipal(entry.principal(), system))
    }

    private fun samePrincipal(left: UserPrincipal, right: UserPrincipal): Boolean {
        if (left.name.equals(right.name, ignoreCase = true)) return true
        return runCatching {
            Advapi32Util.getAccountByName(left.name).sidString ==
                Advapi32Util.getAccountByName(right.name).sidString
        }.getOrDefault(false)
    }

    private fun currentAccount(): Advapi32Util.Account {
        val token = WinNT.HANDLEByReference()
        if (!Advapi32.INSTANCE.OpenProcessToken(Kernel32.INSTANCE.GetCurrentProcess(), WinNT.TOKEN_QUERY, token)) {
            throw Win32Exception(Kernel32.INSTANCE.GetLastError())
        }
        return try {
            Advapi32Util.getTokenAccount(token.value)
        } finally {
            Kernel32.INSTANCE.CloseHandle(token.value)
        }
    }

    private fun createPrivateDirectory(directory: Path, sid: String) {
        val api = Native.load("advapi32", SecurityApi::class.java, W32APIOptions.UNICODE_OPTIONS)
        val descriptor = PointerByReference()
        val sddl = "O:${sid}D:P(A;OICI;FA;;;$sid)(A;OICI;FA;;;SY)"
        if (!api.ConvertStringSecurityDescriptorToSecurityDescriptor(sddl, 1, descriptor, null)) {
            throw Win32Exception(Kernel32.INSTANCE.GetLastError())
        }
        try {
            val attributes = WinBase.SECURITY_ATTRIBUTES().apply { lpSecurityDescriptor = descriptor.value }
            val kernel = Kernel32.INSTANCE
            if (!kernel.CreateDirectory(directory.toString(), attributes)) {
                val error = kernel.GetLastError()
                if (error != WinError.ERROR_ALREADY_EXISTS) throw Win32Exception(error)
            }
        } finally {
            Kernel32.INSTANCE.LocalFree(descriptor.value)
        }
    }

    interface ForegroundApi : StdCallLibrary {
        fun AllowSetForegroundWindow(pid: Int): Boolean
    }

    interface SecurityApi : StdCallLibrary {
        fun ConvertStringSecurityDescriptorToSecurityDescriptor(
            descriptor: String,
            revision: Int,
            result: PointerByReference,
            size: IntByReference?,
        ): Boolean
    }
}
