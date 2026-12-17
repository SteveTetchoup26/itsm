import { httpResource } from '@angular/common/http';
import { Injectable } from '@angular/core';

/** Response of GET /api/v1/me (schema CurrentUser of api/openapi.json). */
export interface CurrentUser {
  id: string;
  username: string;
  name: string | null;
  email: string | null;
  roles: Role[];
}

export type Role = 'USER' | 'TECHNICIAN' | 'MANAGER' | 'ADMIN';

const ROLE_LABELS: Record<Role, string> = {
  USER: 'Collaborateur',
  TECHNICIAN: 'Technicien',
  MANAGER: 'Responsable',
  ADMIN: 'Administrateur',
};

export function displayName(user: CurrentUser): string {
  return user.name ?? user.username;
}

/** Everyone is a USER: that role is shown only when it is the only one. */
export function roleLabels(user: CurrentUser): string {
  const others = user.roles.filter((role) => role !== 'USER');
  return (others.length > 0 ? others : user.roles).map((role) => ROLE_LABELS[role]).join(', ');
}

/** The signed-in user, loaded once and shared. Inject it only behind the authentication guard. */
@Injectable({ providedIn: 'root' })
export class CurrentUserStore {
  readonly user = httpResource<CurrentUser>(() => '/api/v1/me');
}
