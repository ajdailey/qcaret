package io.github.ajdailey.qcaret.app.ipc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** {@link AclCheck}: which ACL entries on {@code instance.endpoint} refuse it. */
class AclCheckTest {
  private static final String REFUSED = "instance.endpoint has an allow entry for another account";

  private static final UserPrincipal USER = principal("mock-user");
  private static final UserPrincipal OTHER = principal("mock-other");
  private static final Set<UserPrincipal> TRUSTED = Set.of(USER);

  private static UserPrincipal principal(final String name) {
    return new UserPrincipal() {
      @Override
      public String getName() {
        return name;
      }
    };
  }

  private static AclEntry entry(AclEntryType type, UserPrincipal principal, AclEntryFlag... flags) {
    return AclEntry.newBuilder()
        .setType(type)
        .setPrincipal(principal)
        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
        .setFlags(flags)
        .build();
  }

  @Test
  void anAllowEntryForAnotherAccountIsRefused() {
    assertNull(AclCheck.refusal(List.of(entry(AclEntryType.ALLOW, USER)), TRUSTED));
    assertEquals(
        REFUSED,
        AclCheck.refusal(
            List.of(entry(AclEntryType.ALLOW, USER), entry(AclEntryType.ALLOW, OTHER)), TRUSTED));
  }

  /** A deny entry narrows access, so one for any account leaves the file trusted. */
  @Test
  void aDenyEntryForAnotherAccountIsAccepted() {
    assertNull(
        AclCheck.refusal(
            List.of(entry(AclEntryType.DENY, OTHER), entry(AclEntryType.ALLOW, USER)), TRUSTED));
  }

  /** An inherit-only entry gives no right on the file itself. */
  @Test
  void anInheritOnlyAllowEntryForAnotherAccountIsAccepted() {
    assertNull(
        AclCheck.refusal(
            List.of(
                entry(AclEntryType.ALLOW, USER),
                entry(
                    AclEntryType.ALLOW,
                    OTHER,
                    AclEntryFlag.INHERIT_ONLY,
                    AclEntryFlag.FILE_INHERIT)),
            TRUSTED));
  }

  @Test
  void auditAndAlarmEntriesAreAccepted() {
    assertNull(
        AclCheck.refusal(
            List.of(entry(AclEntryType.AUDIT, OTHER), entry(AclEntryType.ALARM, OTHER)), TRUSTED));
  }
}
