/*
 * What money can become. The same sum the fund houses show: a SIP is paid at the start of each month and grows by a twelfth
 * of the yearly return each month. One payment grows once a year. Only the growth uses decimals, amounts are whole paise.
 */
export type YearRow = { year: number; monthlyPaise: number; putInPaise: number; worthPaise: number };
export type SipPlan = { monthlyPaise: number; years: number; rate: number; /** % more each year, to whole rupees */ raise: number };

export function sipYears({ monthlyPaise, years, rate, raise }: SipPlan): YearRow[] {
  const grow = 1 + rate / 1200;
  const rows: YearRow[] = [];
  let monthly = monthlyPaise, worth = 0, putIn = 0;
  for (let year = 1; year <= years; year++) {
    for (let m = 0; m < 12; m++) worth = (worth + monthly) * grow;
    putIn += monthly * 12;
    rows.push({ year, monthlyPaise: monthly, putInPaise: putIn, worthPaise: Math.round(worth) });
    monthly = Math.round((monthly * (1 + raise / 100)) / 100) * 100;
  }
  return rows;
}

export const onceYears = (paise: number, years: number, rate: number): YearRow[] =>
  Array.from({ length: years }, (_, i) => ({ year: i + 1, monthlyPaise: 0, putInPaise: paise, worthPaise: Math.round(paise * Math.pow(1 + rate / 100, i + 1)) }));

/** The smallest whole amount a month that reaches a goal. */
export function monthlyFor(goalPaise: number, { years, rate, raise }: Omit<SipPlan, 'monthlyPaise'>): number {
  const ends = (rupees: number) => sipYears({ monthlyPaise: rupees * 100, years, rate, raise }).at(-1)!.worthPaise;
  let low = 0, high = Math.ceil(goalPaise / 100); // one payment of the whole goal is always enough
  while (high - low > 1) {
    const middle = Math.floor((low + high) / 2);
    if (ends(middle) >= goalPaise) high = middle; else low = middle;
  }
  return high * 100;
}

/** One payment today that reaches a goal, in whole rupees. */
export const onceFor = (goalPaise: number, years: number, rate: number) => Math.ceil(goalPaise / Math.pow(1 + rate / 100, years) / 100) * 100;

/** What something costs in some years, and what an amount of then would buy today. */
export const costLater = (paise: number, years: number, prices: number) => Math.round(paise * Math.pow(1 + prices / 100, years));
export const inTodaysMoney = (paise: number, years: number, prices: number) => Math.round(paise / Math.pow(1 + prices / 100, years));
