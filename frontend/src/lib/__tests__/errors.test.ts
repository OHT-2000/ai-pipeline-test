import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { GENERIC_ERROR_MESSAGE, messageForCode } from '../errors';

const contract = readFileSync(
  resolve(process.cwd(), '../specifications/contracts/error-codes.md'),
  'utf8',
);
const codes = [...new Set(contract.match(/MARKETPLACE_[A-Z_]+/g) ?? [])];

describe('FR-205 error copy', () => {
  it('reads the published contract', () => {
    expect(codes.length).toBeGreaterThanOrEqual(40);
  });

  it('has specific copy for every contract code except the internal one', () => {
    const fallbacks = codes.filter(
      (code) => code !== 'MARKETPLACE_INTERNAL_ERROR' && messageForCode(code) === GENERIC_ERROR_MESSAGE,
    );
    expect(fallbacks).toEqual([]);
  });

  it('names the rule the seller runs into', () => {
    expect(messageForCode('MARKETPLACE_SELF_PURCHASE')).toMatch(/own listing/i);
  });
});
