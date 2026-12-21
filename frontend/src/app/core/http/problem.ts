import { HttpErrorResponse } from '@angular/common/http';

/** RFC 9457 Problem Details, as the API returns them (ADR-008). Decide on code, never on text. */
export interface Problem {
  type: string;
  title: string;
  status: number;
  code: string;
  detail?: string;
  errors?: FieldProblem[];
}

export interface FieldProblem {
  field: string;
  code: string;
  message: string;
}

/** The Problem Details of a failed call, or null for a network error or another body. */
export function problemOf(error: unknown): Problem | null {
  if (error instanceof HttpErrorResponse && typeof error.error?.code === 'string') {
    return error.error as Problem;
  }
  return null;
}
