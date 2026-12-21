import { Category } from '../app/tickets/categories';
import { Ticket, TicketDetail, TicketSummary } from '../app/tickets/ticket';

export const SOPHIE = {
  id: 'sophie-id',
  username: 'sophie',
  name: 'Sophie Martin',
  email: null,
  roles: ['USER'],
};

export const CATEGORIES: Category[] = [
  {
    id: 1,
    code: 'HARDWARE',
    label: 'Matériel',
    defaultGroup: { id: 10, code: 'WORKSTATION', label: 'Poste de travail' },
    subcategories: [
      {
        id: 11,
        code: 'HW_PC',
        label: 'Poste de travail',
        defaultGroup: { id: 10, code: 'WORKSTATION', label: 'Poste de travail' },
        subcategories: [],
      },
      {
        id: 12,
        code: 'HW_PRINTER',
        label: 'Imprimante',
        defaultGroup: { id: 10, code: 'WORKSTATION', label: 'Poste de travail' },
        subcategories: [],
      },
    ],
  },
  {
    id: 2,
    code: 'NETWORK',
    label: 'Réseau',
    defaultGroup: { id: 20, code: 'NETWORK_TELECOM', label: 'Réseau et télécom' },
    subcategories: [
      {
        id: 21,
        code: 'NET_VPN',
        label: 'VPN',
        defaultGroup: { id: 20, code: 'NETWORK_TELECOM', label: 'Réseau et télécom' },
        subcategories: [],
      },
    ],
  },
];

export function summary(number: number, overrides: Partial<TicketSummary> = {}): TicketSummary {
  return {
    reference: `INC-2026-${String(number).padStart(6, '0')}`,
    type: 'INCIDENT',
    title: `Ticket ${number}`,
    status: 'NEW',
    priority: 'P3',
    createdAt: '2026-09-24T07:10:00Z',
    ...overrides,
  };
}

export function ticket(overrides: Partial<Ticket> = {}): Ticket {
  return {
    ...summary(123, { title: 'Écran noir au démarrage', status: 'IN_PROGRESS' }),
    description: "L'écran reste noir.\nLes voyants clignotent.",
    categoryId: 11,
    assignedGroupId: 10,
    impact: 'LOW',
    urgency: 'HIGH',
    requesterId: SOPHIE.id,
    createdBy: 'karim-id',
    ...overrides,
  };
}

export function detail(overrides: Partial<Ticket> = {}): TicketDetail {
  return {
    ticket: ticket(overrides),
    history: [
      {
        type: 'CREATED',
        visibility: 'PUBLIC',
        actorId: 'karim-id',
        occurredAt: '2026-09-24T07:10:00Z',
        details: { status: 'NEW', priority: 'P3' },
      },
    ],
  };
}
