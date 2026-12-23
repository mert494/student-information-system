package com.example.sis.grade.domain;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GradeTest {
    final Instant now=Instant.parse("2026-12-23T00:00:00Z");
    GradeValue value(String text){return new GradeValue(new BigDecimal(text));}
    Grade draft(){return Grade.create(7,value("70"),2,now);}
    @ParameterizedTest @ValueSource(strings={"0","0.00","100","100.00","99.99","0.01","1E+2"})
    void acceptsExactRangeAndNormalizesScaleWithoutRounding(String text){assertEquals(2,value(text).value().scale());}
    @ParameterizedTest @ValueSource(strings={"-0.01","100.01","1.001","1.230","0.000","9999999999"})
    void rejectsOutOfRangeAndExcessScale(String text){assertThrows(IllegalArgumentException.class,()->value(text));}
    @Test void rejectsNullValue(){assertThrows(IllegalArgumentException.class,()->new GradeValue(null));}
    @Test void initialDraftIsNotPublished(){var grade=draft();assertTrue(grade.hasUnpublishedChanges());assertTrue(grade.published().isEmpty());assertEquals(Grade.Action.CREATE,grade.history().getFirst().action());}
    @Test void unpublishedDraftCanChangeWithoutReason(){var revised=draft().revise(value("75"),0,null,2,now);assertTrue(revised.published().isEmpty());assertEquals(value("75"),revised.draftValue());}
    @Test void publishExposesOnlyExplicitlyPublishedValue(){var grade=draft().publish(0,2,now);assertFalse(grade.hasUnpublishedChanges());assertEquals(value("70"),grade.published().orElseThrow().value());}
    @Test void correctionKeepsPreviousPublishedSnapshotUntilRepublication(){
        var original=draft().publish(0,2,now);
        var correction=original.revise(value("90"),1,"  corrected entry  ",2,now.plusSeconds(1));
        assertTrue(correction.hasUnpublishedChanges());assertEquals(value("70"),correction.published().orElseThrow().value());
        assertEquals(now,correction.published().orElseThrow().at());assertEquals("corrected entry",correction.history().getLast().reason());
        assertEquals(value("70"),correction.history().getLast().oldValue());assertEquals(value("90"),correction.history().getLast().newValue());
        assertEquals(now.plusSeconds(1),correction.history().getLast().at());
        var republished=correction.publish(2,2,now.plusSeconds(2));assertEquals(value("90"),republished.published().orElseThrow().value());
        assertEquals(value("70"),original.published().orElseThrow().value());assertEquals(2,original.history().size());
    }
    @Test void everyCorrectionAfterPublicationNeedsReason(){
        var grade=draft().publish(0,2,now);
        for(String reason:new String[]{null,"","  "})assertThrows(IllegalArgumentException.class,()->grade.revise(value("90"),1,reason,2,now));
        var pending=grade.revise(value("90"),1,"first correction",2,now);
        assertThrows(IllegalArgumentException.class,()->pending.revise(value("95"),2,null,2,now));
        assertEquals(value("70"),pending.published().orElseThrow().value());
    }
    @Test void rejectsStaleVersion(){var grade=draft().revise(value("80"),0,null,2,now);assertThrows(Grade.VersionConflict.class,()->grade.revise(value("90"),0,null,2,now));assertThrows(Grade.VersionConflict.class,()->grade.publish(0,2,now));}
    @Test void auditHistoryIsAppendOnlyAndCannotBeMutated(){var grade=draft().publish(0,2,now);assertThrows(UnsupportedOperationException.class,()->grade.history().clear());assertEquals(2,grade.history().size());assertEquals(2,grade.history().getLast().actorAccountId());}
    @Test void auditRequiresAnActorAndTime(){assertThrows(IllegalArgumentException.class,()->Grade.create(1,value("0"),0,now));assertThrows(IllegalArgumentException.class,()->Grade.create(1,value("0"),1,null));}
    @Test void reasonIsForbiddenBeforeFirstPublication(){assertThrows(IllegalArgumentException.class,()->draft().revise(value("80"),0,"",2,now));}
    @Test void repeatedPublicationIsRejectedWithoutChangingImmutableAggregate(){var grade=draft().publish(0,2,now);assertThrows(Grade.InvalidState.class,()->grade.publish(1,2,now));assertEquals(1,grade.version());assertEquals(2,grade.history().size());}
    @Test void restorePreservesPublishedSnapshotAndDoesNotInventAudit(){var grade=Grade.restore(7,3,value("90"),new Grade.Publication(value("70"),now));assertTrue(grade.history().isEmpty());assertTrue(grade.hasUnpublishedChanges());assertEquals(value("70"),grade.published().orElseThrow().value());}
    @Test void correctionBackToPublishedValueHasNoPendingDifference(){var grade=draft().publish(0,2,now).revise(value("70.0"),1,"revert",2,now);assertFalse(grade.hasUnpublishedChanges());}
    @Test void unicodeWhitespaceOnlyCorrectionReasonsAreRejected(){
        var published=draft().publish(0,2,now);
        for(int point:new int[]{0x09,0x0a,0x0b,0x0c,0x0d,0x20,0x85,0xa0,0x1680,0x2000,0x2001,0x2002,0x2003,0x2004,0x2005,0x2006,0x2007,0x2008,0x2009,0x200a,0x2028,0x2029,0x202f,0x205f,0x3000}) {
            String reason=" "+new String(Character.toChars(point))+"\t";
            assertThrows(IllegalArgumentException.class,()->published.revise(value("80"),1,reason,2,now),"U+"+Integer.toHexString(point));
        }
        assertEquals(1,published.version());assertEquals(2,published.history().size());
    }
    @Test void unicodePaddingIsTrimmedWithoutRestrictingValidReasonCharacters(){
        var published=draft().publish(0,2,now);
        for(String reason:new String[]{"!?","—","📌","Düzeltme: ١ / 修正"}) {
            var corrected=published.revise(value("80"),1,"\u00a0\u202f"+reason+"\u0085\u3000",2,now);
            assertEquals(reason,corrected.history().getLast().reason());
        }
    }
}
