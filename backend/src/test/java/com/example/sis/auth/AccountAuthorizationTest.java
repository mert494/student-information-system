package com.example.sis.auth;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
/** Policy tests only; store is a test double, not a PostgreSQL verification. */
class AccountAuthorizationTest {
    final Clock clock=Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"),ZoneOffset.UTC);
    final AccountSessionStore store=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    AccountAuthorizationService authorization;
    @BeforeEach void setup(){when(manager.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());authorization=new AccountAuthorizationService(store,clock,manager);}
    Authentication context(AccountRole claimed,AccountRole persisted,Long student,Long instructor) {
        var reference=new AccountPrincipal(1L,2L,999L,claimed,999L);
        when(store.current(reference,clock.instant())).thenReturn(Optional.of(new AccountPrincipal(1L,2L,student,persisted,instructor)));
        return new UsernamePasswordAuthenticationToken(reference,null,List.of());
    }
    @ParameterizedTest @EnumSource(AccountRole.class)
    void onlyLiveAdminCanProvisionOrManageStudentCourseRecords(AccountRole role) {
        var context=context(AccountRole.ADMIN,role,5L,7L);
        if(role==AccountRole.ADMIN)assertEquals(AccountRole.ADMIN,authorization.requireAdmin(context).role());
        else assertThrows(AccessDeniedException.class,()->authorization.requireAdmin(context));
    }
    @Test void studentOwnRecordAllowedCrossStudentDeniedEvenWithTamperedPrincipalRole() {
        var context=context(AccountRole.ADMIN,AccountRole.STUDENT,5L,null);
        assertEquals(5L,authorization.ownStudent(context));assertEquals(5L,authorization.requireStudentOwner(context,5L));
        assertThrows(AccessDeniedException.class,()->authorization.requireStudentOwner(context,999L));
        assertThrows(AccessDeniedException.class,()->authorization.requireAdmin(context));
    }
    @Test void adminMaySelectStudentOwnerWithoutGainingInstructorGradePermission() {
        var context=context(AccountRole.ADMIN,AccountRole.ADMIN,null,null);
        assertEquals(5L,authorization.requireStudentOwner(context,5L));
        assertThrows(AccessDeniedException.class,()->authorization.requireAssignedOffering(context,4L));
    }
    @Test void instructorMustHaveCurrentBindingAndAssignedOffering() {
        var context=context(AccountRole.INSTRUCTOR,AccountRole.INSTRUCTOR,null,7L);
        when(store.assignedOffering(4L,7L)).thenReturn(true);
        assertEquals(7L,authorization.requireAssignedOffering(context,4L));
        assertThrows(AccessDeniedException.class,()->authorization.requireAssignedOffering(context,9L));
        var unbound=context(AccountRole.INSTRUCTOR,AccountRole.INSTRUCTOR,null,null);
        assertThrows(AccessDeniedException.class,()->authorization.requireAssignedOffering(unbound,4L));
    }
    @Test void revokedInactiveOrAbsentSessionCannotAuthorize() {
        var reference=new AccountPrincipal(1L,2L,5L,AccountRole.ADMIN,null);
        when(store.current(reference,clock.instant())).thenReturn(Optional.empty());
        var context=new UsernamePasswordAuthenticationToken(reference,null,List.of());
        assertThrows(AuthenticationFailed.class,()->authorization.requireAdmin(context));
        assertThrows(AuthenticationFailed.class,()->authorization.requireAdmin(null));
    }
    @Test void studentWithoutServerSideLinkCannotDeriveAnOwnerFromClientInput() {
        var context=context(AccountRole.STUDENT,AccountRole.STUDENT,null,null);
        assertThrows(AccessDeniedException.class,()->authorization.ownStudent(context));
        assertThrows(AccessDeniedException.class,()->authorization.requireStudentOwner(context,5L));
    }
    @Test void roleIsRequiredAndCannotRepresentMultipleValues() {
        assertThrows(NullPointerException.class,()->new AccountPrincipal(1L,2L,null,null,null));
        assertThrows(IllegalArgumentException.class,()->AccountRole.valueOf("ADMIN,STUDENT"));
    }
}
