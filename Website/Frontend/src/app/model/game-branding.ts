export const BRAIN_12 = 'Brain 12';
export const CLUE_JAM = 'Clue Jam';

export function turnClock(seconds: number): string {
  const minutes = Math.floor(seconds / 60);
  return `${String(minutes).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
}

export function gameTypeLabel(type: string): string {
  if (['Smart10', 'Quizbattle', 'Smart10 / Quizbattle'].includes(type)) return BRAIN_12;
  if (['JustOne', 'Just One'].includes(type)) return CLUE_JAM;
  return type;
}

const sampleTitles = new Map([
  ['Programmieren: Smart10 zum Ausprobieren', 'Programmieren: Brain 12 zum Ausprobieren'],
  ['Programmieren: Just One zum Ausprobieren', 'Programmieren: Clue Jam zum Ausprobieren'],
]);

export function gameTitleLabel(title: string): string {
  return sampleTitles.get(title) ?? gameTypeLabel(title);
}
