import { estimatePriority, Level, Priority } from './ticket';

describe('estimatePriority', () => {
  // Cahier fonctionnel §8.3, row by row: impact, then urgency high, medium, low.
  const matrix: [Level, Priority[]][] = [
    ['HIGH', ['P1', 'P2', 'P3']],
    ['MEDIUM', ['P2', 'P3', 'P4']],
    ['LOW', ['P3', 'P4', 'P4']],
  ];
  const urgencies: Level[] = ['HIGH', 'MEDIUM', 'LOW'];

  for (const [impact, priorities] of matrix) {
    urgencies.forEach((urgency, column) => {
      it(`gives ${priorities[column]} for impact ${impact} and urgency ${urgency}`, () => {
        expect(estimatePriority(impact, urgency)).toBe(priorities[column]);
      });
    });
  }
});
