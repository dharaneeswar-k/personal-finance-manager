/** ₹1,00,000 for 10000000 paise. Paise are shown only when they are not zero. */
export function rupees(paise: number): string {
  const abs = Math.abs(paise);
  const rest = abs % 100;
  const whole = ((abs - rest) / 100).toLocaleString('en-IN');
  return `${paise < 0 ? '−' : ''}₹${whole}${rest ? `.${String(rest).padStart(2, '0')}` : ''}`;
}

/** Always with a sign: +₹350 or −₹150. */
export const signed = (paise: number) => (paise > 0 ? `+${rupees(paise)}` : rupees(paise));

/** Money out has no sign, money in has a plus, as in the Recent list. */
export const listAmount = (paise: number) => (paise > 0 ? `+${rupees(paise)}` : rupees(-paise));

/** What he typed, such as "1,250.5", as whole paise. Works on the text, never on a decimal number. */
export function toPaise(text: string): number | null {
  const match = /^(-?)(\d{1,9})(?:\.(\d{0,2}))?$/.exec(text.replace(/[₹,\s]/g, '').replace('−', '-'));
  if (!match) return null;
  const paise = Number(match[2]) * 100 + Number((match[3] ?? '').padEnd(2, '0'));
  return match[1] ? -paise : paise;
}

/** Whole rupees with Indian commas while he types: 50,000. Eight digits at most. */
export const commas = (text: string) => { const digits = text.replace(/\D/g, '').slice(0, 8); return digits ? Number(digits).toLocaleString('en-IN') : ''; };

/** The text for an input box: 1250.50 */
export function toInput(paise: number): string {
  return rupees(paise).replace('₹', '').replace('−', '-').replaceAll(',', '');
}

/** One key of the number pad. Returns the new text. */
export function press(text: string, key: string): string {
  if (key === 'back') return text.slice(0, -1);
  if (key === '.') return text.includes('.') ? text : `${text || '0'}.`;
  const [whole = '', part] = text.split('.');
  if (part !== undefined) return part.length < 2 ? text + key : text;
  if (whole.length >= 9) return text;
  return whole === '0' ? key : text + key;
}

/** The number pad's text with Indian commas, keeping a half-typed decimal. */
export function typedRupees(text: string): string {
  const [whole = '', part] = text.split('.');
  return `₹${Number(whole || 0).toLocaleString('en-IN')}${part === undefined ? '' : `.${part}`}`;
}
