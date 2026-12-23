package com.example.sis.enrollment.persistence;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.sis.auth.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;

class InstructorReferenceServiceTest {
    final InstructorRepository rows=mock(InstructorRepository.class);
    final AccountSessionStore accounts=mock(AccountSessionStore.class,withSettings().mockMaker(org.mockito.MockMakers.INLINE));
    final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    final Instant now=Instant.parse("2026-12-22T00:00:00Z");
    InstructorReferenceService service;
    @BeforeEach void setup(){when(manager.getTransaction(any())).thenAnswer(x->new SimpleTransactionStatus());service=new InstructorReferenceService(rows,new AccountAuthorizationService(accounts,Clock.fixed(now,ZoneOffset.UTC),manager),manager);}
    UsernamePasswordAuthenticationToken actor(AccountRole claimed,AccountRole live,Long instructor){
        var reference=new AccountPrincipal(1L,2L,null,claimed,instructor);
        when(accounts.current(reference,now)).thenReturn(Optional.of(new AccountPrincipal(1L,2L,null,live,instructor)));
        return new UsernamePasswordAuthenticationToken(reference,null,List.of());
    }
    @Test void adminReadsOnlyReferenceIds(){var row=mock(Instructor.class);when(row.getId()).thenReturn(7L);when(rows.findAll()).thenReturn(List.of(row));assertEquals(List.of(7L),service.listIds(actor(AccountRole.ADMIN,AccountRole.ADMIN,null)));verify(row).getId();verify(row,never()).getAccountId();}
    @Test void studentCannotReadCatalog(){assertThrows(AccessDeniedException.class,()->service.listIds(actor(AccountRole.STUDENT,AccountRole.STUDENT,null)));verifyNoInteractions(rows);}
    @Test void boundInstructorCannotReadAdminLookup(){assertThrows(AccessDeniedException.class,()->service.listIds(actor(AccountRole.INSTRUCTOR,AccountRole.INSTRUCTOR,7L)));verifyNoInteractions(rows);}
    @Test void unboundInstructorCannotReadAdminLookup(){assertThrows(AccessDeniedException.class,()->service.listIds(actor(AccountRole.INSTRUCTOR,AccountRole.INSTRUCTOR,null)));verifyNoInteractions(rows);}
    @Test void forgedAdminRoleDoesNotOverrideLiveInstructor(){assertThrows(AccessDeniedException.class,()->service.listIds(actor(AccountRole.ADMIN,AccountRole.INSTRUCTOR,7L)));verifyNoInteractions(rows);}
    @Test void revokedSessionCannotQueryReferences(){var a=actor(AccountRole.ADMIN,AccountRole.ADMIN,null);when(accounts.current((AccountPrincipal)a.getPrincipal(),now)).thenReturn(Optional.empty());assertThrows(AuthenticationFailed.class,()->service.listIds(a));verifyNoInteractions(rows);}
    @Test void missingAuthenticationCannotQueryReferences(){assertThrows(AuthenticationFailed.class,()->service.listIds(null));verifyNoInteractions(rows);}
}
