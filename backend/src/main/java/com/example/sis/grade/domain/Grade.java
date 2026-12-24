package com.example.sis.grade.domain;

import java.time.Instant;
import java.util.*;

/** #60 common accepted invariants. Immutable domain aggregate only: callers must
 * enforce live authorization, DB uniqueness/versioning and atomic durable audit.
 * No HTTP route, persisted status enum or migration decision is chosen here.
 */
public final class Grade {
    public static final class VersionConflict extends RuntimeException { }
    public static final class InvalidState extends RuntimeException { }
    public enum Action {CREATE,UPDATE,PUBLISH}
    public record Publication(GradeValue value,Instant at) { }
    public record AuditEvent(long actorAccountId,Action action,GradeValue oldValue,
                             GradeValue newValue,String reason,Instant at,long version) {
        @Override public String toString(){return "GradeAuditEvent[REDACTED]";}
    }
    private final long registrationId,version;
    private final GradeValue draftValue;
    private final Publication published;
    private final boolean unpublishedChanges;
    private final List<AuditEvent> history;
    private Grade(long registrationId,long version,GradeValue value,Publication published,
                  boolean unpublishedChanges,List<AuditEvent> history) {
        this.registrationId=registrationId;this.version=version;this.draftValue=value;
        this.published=published;this.unpublishedChanges=unpublishedChanges;this.history=List.copyOf(history);
    }
    public static Grade create(long registrationId,GradeValue value,long actorAccountId,Instant at) {
        if(registrationId<1)throw new IllegalArgumentException("Registration is required");
        requireActor(actorAccountId,at);Objects.requireNonNull(value);
        return new Grade(registrationId,0,value,null,true,List.of(new AuditEvent(actorAccountId,Action.CREATE,null,value,null,at,0)));
    }
    public Grade revise(GradeValue value,long expectedVersion,String reason,long actorAccountId,Instant at) {
        requireVersion(expectedVersion);requireActor(actorAccountId,at);Objects.requireNonNull(value);
        if(published==null && reason!=null)throw new IllegalArgumentException("Reason is forbidden before first publication");
        String normalizedReason=reason==null?null:stripReason(reason);
        if(published!=null && (normalizedReason==null || normalizedReason.isEmpty()))throw new IllegalArgumentException("Published correction requires a reason");
        return next(value,published,published==null || !value.equals(published.value()),new AuditEvent(actorAccountId,Action.UPDATE,draftValue,value,normalizedReason,at,Math.addExact(version,1)));
    }
    public Grade publish(long expectedVersion,long actorAccountId,Instant at) {
        requireVersion(expectedVersion);requireActor(actorAccountId,at);
        if(!unpublishedChanges)throw new InvalidState();
        return next(draftValue,new Publication(draftValue,at),false,
                new AuditEvent(actorAccountId,Action.PUBLISH,draftValue,draftValue,null,at,Math.addExact(version,1)));
    }
    private Grade next(GradeValue value,Publication publication,boolean pending,AuditEvent event) {
        var events=new ArrayList<>(history);events.add(event);
        return new Grade(registrationId,event.version(),value,publication,pending,events);
    }
    /** Reconstitute an already validated database row without inventing audit events. */
    public static Grade restore(long registrationId,long version,GradeValue draft,Publication published) {
        if(registrationId<1 || version<0)throw new IllegalArgumentException("Invalid persisted identity/version");
        Objects.requireNonNull(draft);
        if(published!=null){Objects.requireNonNull(published.value());Objects.requireNonNull(published.at());}
        return new Grade(registrationId,version,draft,published,published==null || !draft.equals(published.value()),List.of());
    }
    private void requireVersion(long expected) {if(expected!=version)throw new VersionConflict();}
    private static boolean reasonSpace(int point){return Character.isWhitespace(point) || Character.isSpaceChar(point) || point==0x85;}
    private static String stripReason(String reason) {
        int start=0,end=reason.length();
        while(start<end && reasonSpace(reason.codePointAt(start)))start+=Character.charCount(reason.codePointAt(start));
        while(end>start && reasonSpace(reason.codePointBefore(end)))end-=Character.charCount(reason.codePointBefore(end));
        return reason.substring(start,end);
    }
    private static void requireActor(long actor,Instant at) {if(actor<1 || at==null)throw new IllegalArgumentException("Audit actor and timestamp required");}
    public long registrationId(){return registrationId;}
    public long version(){return version;}
    public GradeValue draftValue(){return draftValue;}
    public Optional<Publication> published(){return Optional.ofNullable(published);}
    public boolean hasUnpublishedChanges(){return unpublishedChanges;}
    public List<AuditEvent> history(){return history;}
    @Override public String toString(){return "Grade[REDACTED]";}
}
