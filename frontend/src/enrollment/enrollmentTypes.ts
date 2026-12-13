export interface CourseOffering {
  readonly id: string;
  readonly courseCode: string;
  readonly title: string;
  readonly sectionCode: string;
  readonly termLabel: string;
  readonly enrolledCount: number;
  readonly capacity: number;
  readonly registrationWindowOpen: boolean;
  readonly registrationWindowNotice?: string;
}

export interface EnrollmentRequestInput {
  readonly offeringId: string;
  readonly studentId?: string;
}

export type EnrollmentOutcomeStatus = 'enrolled' | 'pending' | 'already-enrolled';

export interface EnrollmentResult {
  readonly enrollmentId: string;
  readonly offeringId: string;
  readonly status: EnrollmentOutcomeStatus;
  readonly message: string;
}

export type OfferingAvailability =
  | { readonly eligible: true; readonly reason?: undefined }
  | {
      readonly eligible: false;
      readonly reasonCode: 'closed-window' | 'full-capacity';
      readonly reason: string;
    };

export function getOfferingAvailability(offering: CourseOffering): OfferingAvailability {
  if (!offering.registrationWindowOpen) {
    return {
      eligible: false,
      reasonCode: 'closed-window',
      reason:
        offering.registrationWindowNotice?.trim() ||
        'Ders kayıt tarih aralığı şu anda kapalı.',
    };
  }

  if (offering.capacity <= 0 || offering.enrolledCount >= offering.capacity) {
    return {
      eligible: false,
      reasonCode: 'full-capacity',
      reason: 'Kontenjan dolu olduğu için bu şubeye kayıt yapılamıyor.',
    };
  }

  return { eligible: true };
}