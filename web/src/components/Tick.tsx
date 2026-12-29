/** The small square of a list he ticks. The row around it is the checkbox. */
export const Tick = ({ on }: { on: boolean }) => (
  <span className="tick" aria-hidden="true">{on && <svg width="14" height="14" viewBox="0 0 14 14" fill="none" stroke="#fff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"><path d="M2 7.5 5.5 11 12 3.5" /></svg>}</span>
);
