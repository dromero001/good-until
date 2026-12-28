import { readFile } from 'node:fs/promises';
import { expect, test } from '@playwright/test';

const STATIC = new URL('../service/src/main/resources/static/', import.meta.url);
const TYPES = { html: 'text/html', js: 'text/javascript', css: 'text/css' };

/** A bank with one customer. `fail` decides what happens to each request: nothing, a lost answer or an error. */
async function open(page, { fail = () => undefined, delay = () => 0 } = {}) {
  const bank = { quotes: [], exchanges: new Map(), wallets: { EUR: '1000.00' } };
  await page.clock.install();
  await page.route('**/*', async route => {
    const url = new URL(route.request().url());
    const body = route.request().postDataJSON();
    const path = url.pathname;
    const file = path === '/' ? 'index.html' : path.slice(1);
    if (TYPES[file.split('.').pop()]) {
      return route.fulfill({ contentType: TYPES[file.split('.').pop()], body: await readFile(new URL(file, STATIC)) });
    }
    const kind = path.includes('acceptance') ? 'accept' : path.split('/').pop();
    const failure = fail(kind, bank);
    const wait = delay(kind, bank);
    let answer = {};
    if (failure !== 'before') {
      if (kind === 'customers') answer = { id: 'c1' };
      if (kind === 'wallets') answer = bank.wallets;
      if (kind === 'quotes') {
        answer = { id: `q${bank.quotes.length + 1}`, gives: Number(body.amount).toFixed(2), sell: body.sell, gets: '115.06', buy: body.buy,
          rate: '1.150627924', marginPercent: '0.3', goodForMillis: 30000 };
        bank.quotes.push({ ...answer, asked: body.amount });
      }
      if (kind === 'accept') {
        const id = path.split('/')[2];
        const quote = bank.quotes.find(q => q.id === id);
        if (!bank.exchanges.has(id)) {
          bank.exchanges.set(id, quote);
          bank.wallets = { EUR: '900.00', USD: '115.06' };
        }
        answer = { id, gave: quote.gives, sold: quote.sell, got: quote.gets, bought: quote.buy };
      }
    }
    if (wait) await new Promise(resolve => { bank.release = resolve; });
    if (failure === 'before' || failure === 'after') return route.abort();
    if (failure) return route.fulfill({ status: failure.status, json: failure.body ?? {} });
    return route.fulfill({ json: answer });
  });
  await page.goto('/');
  return bank;
}

const askFor = async (page, amount) => { await page.locator('#amount').fill(amount); await page.locator('#ask button').click(); };

test('asks for a price, accepts it and shows the money', async ({ page }) => {
  await open(page);
  await askFor(page, '100');
  await expect(page.locator('#deal')).toHaveText('You give €100.00 and get $115.06');
  await page.locator('#yes').click();
  await expect(page.locator('#message')).toHaveText('Done: €100.00 for $115.06.');
  await expect(page.locator('#wallets li')).toHaveText(['€900.00', '$115.06']);
});

test('shows the whole rate, so that the sum can be checked, and how much we keep', async ({ page }) => {
  await open(page);
  await askFor(page, '100');
  await expect(page.locator('#rate')).toContainText('1.150627924');
  await expect(page.locator('#rate')).toContainText('0.3%');
});

test('a yes at second 29 whose answer gets lost: repeating it is the only way on, and exchanges once', async ({ page }) => {
  let lost = 0;
  const bank = await open(page, { fail: kind => (kind === 'accept' && lost++ < 1 ? 'after' : undefined) });
  await askFor(page, '100');
  await expect(page.locator('#yes')).toBeVisible();
  await page.clock.runFor(29_000);
  await page.locator('#yes').click();
  await expect(page.locator('#message')).toContainText('Try again');
  await page.clock.runFor(10_000);
  await expect(page.locator('#yes')).toBeVisible();
  await expect(page.locator('#ask button')).toBeDisabled();
  await page.locator('#yes').click();
  await expect(page.locator('#message')).toContainText('Done');
  expect(bank.exchanges.size).toBe(1);
  await expect(page.locator('#ask button')).toBeEnabled();
});

test('while the yes is on its way, the page does not say that the price is over', async ({ page }) => {
  const bank = await open(page, { delay: kind => kind === 'accept' });
  await askFor(page, '100');
  await page.clock.runFor(29_000);
  await page.locator('#yes').click();
  await expect.poll(() => bank.exchanges.size).toBe(1);
  await page.clock.runFor(5_000);
  await expect(page.locator('#message')).not.toContainText('over');
  await expect(page.locator('#ask button')).toBeDisabled();
  bank.release();
  await expect(page.locator('#message')).toContainText('Done');
});

test('pressing twice asks for one price, and the next one lasts its thirty seconds', async ({ page }) => {
  const bank = await open(page, { delay: (kind, b) => kind === 'quotes' && b.quotes.length === 0 });
  await page.locator('#ask button').click();
  await page.locator('#amount').press('Enter');
  await expect.poll(() => bank.quotes.length).toBe(1);
  bank.release();
  await expect(page.locator('#yes')).toBeVisible();
  expect(bank.quotes.length).toBe(1);
  await page.clock.runFor(31_000);
  await expect(page.locator('#message')).toContainText('over');
  await askFor(page, '100');
  await expect(page.locator('#yes')).toBeVisible();
  await page.clock.runFor(5_000);
  await expect(page.locator('#yes')).toBeVisible();
});

test('if the wallets do not come, the exchange is still done', async ({ page }) => {
  const bank = await open(page, { fail: (kind, b) => (kind === 'wallets' && b.exchanges.size ? 'before' : undefined) });
  await askFor(page, '100');
  await page.locator('#yes').click();
  await expect(page.locator('#message')).toContainText('Done');
  expect(bank.exchanges.size).toBe(1);
});

test('without a customer it tries again, and does not blame the amount', async ({ page }) => {
  let times = 0;
  await open(page, { fail: kind => (kind === 'customers' && times++ < 1 ? { status: 503 } : undefined) });
  await expect(page.locator('#message')).toContainText('No answer');
  await askFor(page, '100');
  await expect(page.locator('#deal')).toContainText('€100.00');
});

test('says why when the bank refuses', async ({ page }) => {
  await open(page, { fail: kind => (kind === 'accept' ? { status: 422, body: { reason: 'NOT_ENOUGH_MONEY' } } : undefined) });
  await askFor(page, '100');
  await page.locator('#yes').click();
  await expect(page.locator('#message')).toHaveText('You do not have that much.');
  await expect(page.locator('#ask button')).toBeEnabled();
});

for (const [locale, typed, sent] of [
  ['en-GB', '1,000', '1000'], ['en-GB', '1,234.50', '1234.50'], ['en-GB', '10.5', '10.5'], ['en-GB', '10,5', '10.5'],
  ['es-ES', '1.000', '1000'], ['es-ES', '1.234,50', '1234.50'], ['es-ES', '10,5', '10.5'], ['es-ES', '10.5', '10.5'],
]) {
  test(`${typed} in ${locale} is ${sent}`, async ({ browser }) => {
    const page = await (await browser.newContext({ locale, baseURL: 'http://bank.test' })).newPage();
    const bank = await open(page);
    await askFor(page, typed);
    await expect.poll(() => bank.quotes.at(-1)?.asked).toBe(sent);
    await page.context().close();
  });
}

for (const typed of ['1,00,0', '1.000.00', 'ten', '-5']) {
  test(`${typed} is not sent to be guessed`, async ({ page }) => {
    const bank = await open(page);
    await askFor(page, typed);
    await expect(page.locator('#message')).toContainText('amount');
    expect(bank.quotes.length).toBe(0);
  });
}
