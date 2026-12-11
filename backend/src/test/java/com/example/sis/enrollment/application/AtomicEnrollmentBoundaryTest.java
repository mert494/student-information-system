package com.example.sis.enrollment.application;

import static org.junit.jupiter.api.Assertions.*;

import com.example.sis.enrollment.domain.PolicyDecision;
import com.example.sis.enrollment.domain.RejectionReason;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Only internal decision/result invariants. No fake adapter or database/concurrency claim. */
class AtomicEnrollmentBoundaryTest {
    @Test
    void policyDecisionCopiesAndProtectsAllRejections() {
        var mutable = EnumSet.of(RejectionReason.OFFERING_FULL, RejectionReason.ALREADY_ENROLLED);
        var decision = new PolicyDecision(mutable);
        mutable.clear();
        assertFalse(decision.permitted());
        assertEquals(Set.of(RejectionReason.OFFERING_FULL, RejectionReason.ALREADY_ENROLLED), decision.rejections());
        assertThrows(UnsupportedOperationException.class, () -> decision.rejections().clear());
    }

    @Test
    void aRejectedWriteResultRetainsThePolicyReasonsWithoutPretendingToCommit() {
        var decision = new PolicyDecision(Set.of(RejectionReason.OFFERING_FULL, RejectionReason.ALREADY_ENROLLED));
        var result = AtomicEnrollmentPort.Result.rejected(decision);
        assertFalse(result.created());
        assertEquals(decision.rejections(), result.rejections());
        assertThrows(UnsupportedOperationException.class, () -> result.rejections().clear());
    }

    @Test
    void contradictoryCommitAndRejectionResultsCannotBeConstructed() {
        assertThrows(IllegalArgumentException.class,
                () -> new AtomicEnrollmentPort.Result(true, Set.of(RejectionReason.OFFERING_FULL)));
        assertThrows(IllegalArgumentException.class, () -> new AtomicEnrollmentPort.Result(false, Set.of()));
        assertThrows(IllegalArgumentException.class,
                () -> AtomicEnrollmentPort.Result.rejected(new PolicyDecision(Set.of())));
    }

    @Test
    void committedResultIsDistinctFromAPermittedSnapshotDecision() {
        var permitted = new PolicyDecision(Set.of());
        assertTrue(permitted.permitted());
        var receiptShape = AtomicEnrollmentPort.Result.committed();
        assertTrue(receiptShape.created());
        assertTrue(receiptShape.rejections().isEmpty());
        // Constructing a result shape is not an adapter implementation or evidence of a write.
    }

    @Test
    void absentOrNullReasonsAreNeverSilentlyConvertedIntoPermission() {
        assertThrows(NullPointerException.class, () -> new PolicyDecision(null));
        assertThrows(NullPointerException.class, () -> new AtomicEnrollmentPort.Result(true, null));
        assertThrows(NullPointerException.class, () -> AtomicEnrollmentPort.Result.rejected(null));
    }
}
