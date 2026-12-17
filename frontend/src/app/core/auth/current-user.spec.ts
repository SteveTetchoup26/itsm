import { CurrentUser, displayName, Role, roleLabels } from './current-user';

describe('CurrentUser', () => {
  function userWith(name: string | null, ...roles: Role[]): CurrentUser {
    return { id: '1', username: 'karim', name, email: null, roles };
  }

  it('shows the username when Keycloak gives no name', () => {
    expect(displayName(userWith('Karim Benali'))).toBe('Karim Benali');
    expect(displayName(userWith(null))).toBe('karim');
  });

  it('hides the USER role behind a more specific one', () => {
    expect(roleLabels(userWith(null, 'USER'))).toBe('Collaborateur');
    expect(roleLabels(userWith(null, 'USER', 'TECHNICIAN', 'MANAGER'))).toBe(
      'Technicien, Responsable',
    );
  });
});
