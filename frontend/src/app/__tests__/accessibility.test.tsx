import axe from 'axe-core';
import { describe, expect, it } from 'vitest';
import { renderApp } from '../../test/renderApp';

const widths = [360, 1280];

describe.each(widths)('AC-015 accessibility at %ipx', (width) => {
  it.each(['/', '/login'])('has no serious or critical violations on %s', async (path) => {
    Object.defineProperty(window, 'innerWidth', { configurable: true, value: width });

    const { container } = renderApp({ path });

    // jsdom has no layout or canvas, so axe can only return colour-contrast as "incomplete".
    // Contrast must be verified in a real browser; every other rule runs here.
    const results = await axe.run(container, {
      resultTypes: ['violations'],
      rules: { 'color-contrast': { enabled: false } },
    });
    const blocking = results.violations.filter(
      (violation) => violation.impact === 'serious' || violation.impact === 'critical',
    );

    expect(blocking.map((violation) => `${violation.id}: ${violation.help}`)).toEqual([]);
  });
});
