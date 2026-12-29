package desktop

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.UserPrincipal

class WindowsDesktopTest {
    private val user = Principal("FORTESCARLET\\forte")
    private val system = Principal("NT AUTHORITY\\SYSTEM")
    private val sandbox = Principal("FORTESCARLET\\CodexSandboxUsers")

    @Test
    fun allowsAdditionalReadOnlyAccess() {
        val entries = listOf(
            allow(user, AclEntryPermission.entries.toSet()),
            allow(system, AclEntryPermission.entries.toSet()),
            allow(sandbox, setOf(
                AclEntryPermission.READ_DATA,
                AclEntryPermission.READ_ATTRIBUTES,
                AclEntryPermission.READ_NAMED_ATTRS,
                AclEntryPermission.EXECUTE,
                AclEntryPermission.SYNCHRONIZE,
            )),
        )

        assertTrue(WindowsDesktop.isAcceptableRuntimeAcl(user, user, system, entries))
    }

    @Test
    fun rejectsAdditionalWriteAccess() {
        val entries = listOf(
            allow(user, AclEntryPermission.entries.toSet()),
            allow(system, AclEntryPermission.entries.toSet()),
            allow(sandbox, setOf(AclEntryPermission.READ_DATA, AclEntryPermission.WRITE_DATA)),
        )

        assertFalse(WindowsDesktop.isAcceptableRuntimeAcl(user, user, system, entries))
    }

    @Test
    fun rejectsEveryDirectoryMutationPermissionForAdditionalAccess() {
        val mutationPermissions = listOf(
            AclEntryPermission.APPEND_DATA,
            AclEntryPermission.WRITE_NAMED_ATTRS,
            AclEntryPermission.WRITE_ATTRIBUTES,
            AclEntryPermission.DELETE,
            AclEntryPermission.DELETE_CHILD,
            AclEntryPermission.WRITE_ACL,
            AclEntryPermission.WRITE_OWNER,
        )

        mutationPermissions.forEach { permission ->
            val entries = listOf(
                allow(user, AclEntryPermission.entries.toSet()),
                allow(system, AclEntryPermission.entries.toSet()),
                allow(sandbox, setOf(permission)),
            )
            assertFalse(
                "permission $permission must remain forbidden for an additional principal",
                WindowsDesktop.isAcceptableRuntimeAcl(user, user, system, entries),
            )
        }
    }

    @Test
    fun rejectsUnexpectedOwner() {
        val otherOwner = Principal("FORTESCARLET\\other")
        val entries = listOf(allow(user, AclEntryPermission.entries.toSet()))

        assertFalse(WindowsDesktop.isAcceptableRuntimeAcl(otherOwner, user, system, entries))
    }

    @Test
    fun comparesWindowsPrincipalNamesWithoutCaseSensitivity() {
        val owner = Principal("fortescarlet\\FORTE")
        val entries = listOf(allow(owner, AclEntryPermission.entries.toSet()))

        assertTrue(WindowsDesktop.isAcceptableRuntimeAcl(owner, user, system, entries))
    }

    private fun allow(principal: UserPrincipal, permissions: Set<AclEntryPermission>): AclEntry =
        AclEntry.newBuilder()
            .setType(AclEntryType.ALLOW)
            .setPrincipal(principal)
            .setPermissions(permissions)
            .build()

    private data class Principal(private val value: String) : UserPrincipal {
        override fun getName(): String = value
    }
}
