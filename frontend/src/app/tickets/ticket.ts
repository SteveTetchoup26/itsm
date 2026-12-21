/** Types of the ticket API (schemas of api/openapi.json) and the words shown for their values. */

export type TicketType = 'INCIDENT' | 'SERVICE_REQUEST';
export type TicketStatus =
  'NEW' | 'ASSIGNED' | 'IN_PROGRESS' | 'ON_HOLD' | 'RESOLVED' | 'CLOSED' | 'CANCELLED';
export type Priority = 'P1' | 'P2' | 'P3' | 'P4';
export type Level = 'HIGH' | 'MEDIUM' | 'LOW';

export interface TicketSummary {
  reference: string;
  type: TicketType;
  title: string;
  status: TicketStatus;
  priority: Priority;
  createdAt: string;
}

export interface TicketPage {
  content: TicketSummary[];
  page: number;
  size: number;
  totalElements: number;
}

export interface Ticket extends TicketSummary {
  description: string;
  categoryId: number;
  assignedGroupId: number;
  impact: Level;
  urgency: Level;
  requesterId: string;
  createdBy: string;
}

export interface TicketEvent {
  type: 'CREATED';
  visibility: 'PUBLIC' | 'INTERNAL';
  actorId: string;
  occurredAt: string;
  details: Record<string, string>;
}

export interface TicketDetail {
  ticket: Ticket;
  history: TicketEvent[];
}

export interface OpenTicketRequest {
  type: TicketType;
  title: string;
  description: string;
  categoryId: number;
  impact: Level;
  urgency: Level;
}

/** Cahier fonctionnel §8.4: the labels are part of the specification. */
export const STATUS_LABELS: Record<TicketStatus, string> = {
  NEW: 'Nouveau',
  ASSIGNED: 'Assigné',
  IN_PROGRESS: 'En cours',
  ON_HOLD: 'En attente',
  RESOLVED: 'Résolu',
  CLOSED: 'Clôturé',
  CANCELLED: 'Annulé',
};

export const STATUSES = Object.keys(STATUS_LABELS) as TicketStatus[];

/** Not closed: still expected to move (a resolved ticket waits for the requester). */
export const OPEN_STATUSES: TicketStatus[] = [
  'NEW',
  'ASSIGNED',
  'IN_PROGRESS',
  'ON_HOLD',
  'RESOLVED',
];

export const PRIORITY_LABELS: Record<Priority, string> = {
  P1: 'P1 Critique',
  P2: 'P2 Haute',
  P3: 'P3 Moyenne',
  P4: 'P4 Basse',
};

export const TYPE_LABELS: Record<TicketType, string> = {
  INCIDENT: 'Incident',
  SERVICE_REQUEST: 'Demande',
};

/** §8.3: the requester answers two questions in everyday words, never "impact" or "urgency". */
export const IMPACT_ANSWERS: Record<Level, string> = {
  LOW: 'Moi seul',
  MEDIUM: 'Mon équipe',
  HIGH: "Un site ou toute l'entreprise",
};

export const URGENCY_ANSWERS: Record<Level, string> = {
  HIGH: 'Non, je suis bloqué',
  MEDIUM: "Oui, mais c'est gênant",
  LOW: 'Oui, sans problème',
};

const PRIORITY_MATRIX: Record<Level, Record<Level, Priority>> = {
  HIGH: { HIGH: 'P1', MEDIUM: 'P2', LOW: 'P3' },
  MEDIUM: { HIGH: 'P2', MEDIUM: 'P3', LOW: 'P4' },
  LOW: { HIGH: 'P3', MEDIUM: 'P4', LOW: 'P4' },
};

/**
 * Preview only, shown while the form is filled in: the backend computes the real priority
 * (RG-01). Third copy of the §8.3 matrix, after the domain and Oracle: its test lists the 9 cases.
 */
export function estimatePriority(impact: Level, urgency: Level): Priority {
  return PRIORITY_MATRIX[impact][urgency];
}
