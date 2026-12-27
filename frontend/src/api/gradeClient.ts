import {
  gradeRoutes,
  type AssignedOffering,
  type GradePublicationRequest,
  type GradeUpsertRequest,
  type InstructorGradeResponse,
  type InstructorStudent,
  type Items,
  type StudentPublishedGrade,
} from './gradeContract';

export interface GradeErrorBody {
  code?: string;
  message?: string;
  details?: unknown;
  requestId?: string;
}

export class GradeApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: unknown;
  readonly requestId?: string;
  readonly requiresReload: boolean;

  constructor(status: number, body: GradeErrorBody, fallbackMessage: string) {
    super(body.message ?? fallbackMessage);
    this.name = 'GradeApiError';
    this.status = status;
    this.code = body.code ?? `HTTP_${status}`;
    this.details = body.details ?? null;
    this.requestId = body.requestId;
    this.requiresReload = status === 409 || status === 428;
  }
}

export interface GradeClientOptions {
  baseUrl?: string;
  getToken: () => string | null | undefined;
  fetchImpl?: typeof fetch;
}

function buildUrl(baseUrl: string, template: string, params?: Record<string, string | number>): string {
  let path = template;
  if (params) {
    for (const [key, val] of Object.entries(params)) {
      path = path.replace(`{${key}}`, encodeURIComponent(String(val)));
    }
  }
  let end = baseUrl.length;
  while (end > 0 && baseUrl.charCodeAt(end - 1) === 47) end--;
  const normalizedBase = baseUrl.slice(0, end);
  return normalizedBase ? `${normalizedBase}${path}` : path;
}

function assertTwoDecimalGradeValue(value: number): void {
  if (!Number.isFinite(value) || value < 0 || value > 100) {
    throw new RangeError('Grade value must be between 0 and 100.');
  }
  const scaled = value * 100;
  if (Math.abs(scaled - Math.round(scaled)) > 1e-9) {
    throw new RangeError('Grade value supports at most two fractional digits.');
  }
}

export function createGradeClient(options: GradeClientOptions) {
  const baseUrl = options.baseUrl ?? '';
  const fetchImpl = options.fetchImpl ?? fetch;

  async function requestJson<T>(
    method: 'GET' | 'PUT' | 'POST',
    url: string,
    body?: unknown,
  ): Promise<T> {
    const token = options.getToken()?.trim();
    if (!token) {
      throw new GradeApiError(401, { code: 'UNAUTHORIZED', message: 'Bearer token is required.' }, 'Unauthorized');
    }

    const headers: Record<string, string> = {
      Authorization: `Bearer ${token}`,
      Accept: 'application/json',
    };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }

    const response = await fetchImpl(url, {
      method,
      headers,
      cache: 'no-store',
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });

    let parsed: unknown = null;
    const text = await response.text();
    if (text.length > 0) {
      try {
        parsed = JSON.parse(text);
      } catch {
        parsed = { message: text };
      }
    }

    if (!response.ok) {
      const errBody = (parsed && typeof parsed === 'object' ? parsed : {}) as GradeErrorBody;
      throw new GradeApiError(response.status, errBody, `Request failed with status ${response.status}.`);
    }

    return parsed as T;
  }

  return {
    async listAssignedOfferings(): Promise<AssignedOffering[]> {
      const res = await requestJson<Items<AssignedOffering>>('GET', buildUrl(baseUrl, gradeRoutes.offerings));
      return Array.isArray(res?.items) ? res.items : [];
    },

    async listOfferingStudents(offeringId: number): Promise<InstructorStudent[]> {
      const res = await requestJson<Items<InstructorStudent>>(
        'GET',
        buildUrl(baseUrl, gradeRoutes.students, { offeringId }),
      );
      return Array.isArray(res?.items) ? res.items : [];
    },

    async getGrade(offeringId: number, registrationId: number): Promise<InstructorGradeResponse> {
      return requestJson<InstructorGradeResponse>(
        'GET',
        buildUrl(baseUrl, gradeRoutes.grade, { offeringId, registrationId }),
      );
    },

    async upsertGrade(
      offeringId: number,
      registrationId: number,
      payload: GradeUpsertRequest,
      opts?: { isExistingGrade?: boolean; isPublishedBefore?: boolean },
    ): Promise<InstructorGradeResponse> {
      assertTwoDecimalGradeValue(payload.value);

      const requestBody: GradeUpsertRequest = { value: payload.value };

      if (opts?.isExistingGrade) {
        if (typeof payload.version !== 'number' || !Number.isInteger(payload.version)) {
          throw new GradeApiError(
            428,
            { code: 'PRECONDITION_REQUIRED', message: 'Current Grade version is required.' },
            'Version required',
          );
        }
        requestBody.version = payload.version;
      } else if (typeof payload.version === 'number') {
        requestBody.version = payload.version;
      }

      if (opts?.isPublishedBefore) {
        const trimmedReason = payload.reason?.trim() ?? '';
        if (!trimmedReason) {
          throw new GradeApiError(
            400,
            { code: 'REASON_REQUIRED', message: 'Correction reason is required after publication.' },
            'Reason required',
          );
        }
        requestBody.reason = trimmedReason;
      } else if (payload.reason !== undefined) {
        const trimmedReason = payload.reason.trim();
        if (trimmedReason.length > 0) {
          requestBody.reason = trimmedReason;
        }
      }

      return requestJson<InstructorGradeResponse>(
        'PUT',
        buildUrl(baseUrl, gradeRoutes.grade, { offeringId, registrationId }),
        requestBody,
      );
    },

    async publishGrade(
      offeringId: number,
      registrationId: number,
      payload: GradePublicationRequest,
    ): Promise<InstructorGradeResponse> {
      if (!Number.isInteger(payload.version)) {
        throw new GradeApiError(400, { code: 'BAD_REQUEST', message: 'Publication requires integer version.' }, 'Invalid version');
      }
      return requestJson<InstructorGradeResponse>(
        'POST',
        buildUrl(baseUrl, gradeRoutes.publication, { offeringId, registrationId }),
        { version: payload.version } satisfies GradePublicationRequest,
      );
    },

    async listOwnPublishedGrades(): Promise<StudentPublishedGrade[]> {
      const res = await requestJson<Items<StudentPublishedGrade>>('GET', buildUrl(baseUrl, gradeRoutes.own));
      return Array.isArray(res?.items) ? res.items : [];
    },
  };
}
