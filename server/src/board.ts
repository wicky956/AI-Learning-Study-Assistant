/** The shapes the app can draw. The AI picks one and writes its words, and the phone draws it. */
export const SHAPES = ['compare', 'parts', 'steps', 'cycle', 'timeline', 'graph', 'formula', 'tree'] as const;
export const CURVES = ['rise', 'fall', 'peak', 'dip', 'level_off', 'faster', 'line'] as const;

export interface Drawing {
  shape: (typeof SHAPES)[number] | 'none';
  title: string;
  /** The two sides, the whole, the axes, the formula or the root, depending on the shape. */
  labels: string[];
  items: string[];
  /** One for each item, or for a comparison the rows of the second side. */
  details: string[];
}

/** What a teacher draws and says about one page. */
export interface Board {
  page: number;
  say: string;
  simpler: string;
  /** Null when no shape fits. The app then writes the notes of the page on the board. */
  drawing: Drawing | null;
}

const text = { type: 'string' };
const texts = { type: 'array', items: text };

export const DRAWING_SCHEMA = {
  type: 'object',
  properties: { shape: { type: 'string', enum: ['none', ...SHAPES] }, title: text, labels: texts, items: texts, details: texts },
  required: ['shape', 'title', 'labels', 'items', 'details'],
  additionalProperties: false,
};

export const BOARD_RULES = `say is what a teacher says while pointing at the drawing: the central idea in 2 or 3 short sentences, at most 45 words.
simpler says the same in at most 40 words with much easier words and one comparison from the reader's daily life.
drawing is one small drawing on a blackboard that makes the central idea clear at one look. The app draws the shape, you only write its words. Pick the shape that fits the idea, and use different shapes where that makes sense:
- compare: two things side by side. labels has the 2 names. items has 2 to 4 facts about the first, and details has the same number about the second, row by row.
- parts: something and what is inside it. labels has the name of the whole. items has 2 to 4 parts, and details says for each what it does.
- steps: things that happen one after the other. items has 3 to 5 steps. labels and details are empty.
- cycle: steps that begin again. items has 3 to 5 stations in order. labels and details are empty.
- timeline: events in time. items has 3 to 5 dates, and details has the event for each.
- graph: how one thing changes with another. labels has the name of the horizontal axis and then of the vertical axis. items has exactly one of: ${CURVES.join(', ')}. details has at most one short remark about the most important place of the curve. level_off rises and then stays the same, and faster rises more and more steeply.
- formula: one formula. labels has the formula in one line. items says for 1 to 4 symbols what each means, such as "v: speed in m/s". details is empty.
- tree: one thing and its kinds. labels has the name of the group. items has 2 to 4 kinds, and details has one example for each.
Use none, with empty lists, when no shape would be right or helpful. A wrong drawing is worse than none.
title has at most 5 words. Each label has at most 3 words, a formula at most 30 characters. Each item has at most 4 words, and each detail at most 6. Never use numbers in front of items.`;

const words = (value: unknown, most: number): string[] =>
  Array.isArray(value) ? value.map((one) => (typeof one === 'string' ? one.trim() : '')).filter((one) => one && one.length <= most) : [];

const between = (list: string[], fewest: number, most: number) => list.length >= fewest && list.length <= most;

/** The drawing when the app can draw it, otherwise null. The app checks the same rules again. */
export function usableDrawing(drawing: any): Drawing | null {
  const shape = SHAPES.find((one) => one === drawing?.shape);
  if (!shape) return null;
  const labels = words(drawing.labels, 40);
  const items = words(drawing.items, 48);
  const details = words(drawing.details, 64);
  const paired = items.length === details.length;
  const fits: Record<(typeof SHAPES)[number], boolean> = {
    compare: labels.length === 2 && between(items, 2, 4) && paired,
    parts: labels.length === 1 && between(items, 2, 4) && paired,
    steps: between(items, 3, 5),
    cycle: between(items, 3, 5),
    timeline: between(items, 3, 5) && paired,
    graph: labels.length === 2 && items.length === 1 && (CURVES as readonly string[]).includes(items[0]) && details.length <= 1,
    formula: labels.length === 1 && between(items, 1, 4),
    tree: labels.length === 1 && between(items, 2, 4) && paired,
  };
  if (!fits[shape]) return null;
  return { shape, title: typeof drawing.title === 'string' ? drawing.title.trim().slice(0, 48) : '', labels, items, details };
}
