export interface Money {
  amountMinor: number;
  currency: string;
}

const formatter = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' });

export function formatMoney(money: Money): string {
  return formatter.format(money.amountMinor / 100);
}
