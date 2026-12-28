const TEXTS = {
  en: {
    intro: 'Ask for a price. For thirty seconds it is yours, whatever the market does.', yourMoney: 'Your invented money', change: 'Change',
    from: 'From', to: 'To', askPrice: 'Ask for a price', accept: 'Accept', left: s => `Good for ${s} more seconds`, over: 'This price is over. Ask for another.',
    deal: (a, b) => `You give ${a} and get ${b}`, rate: (a, r, b, m) => `1 ${a} is ${r} ${b}. We keep ${m} of the market’s price`, done: (a, b) => `Done: ${a} for ${b}.`,
    TOO_LATE: 'Too late: this price is over. Ask for another.', REPLACED: 'You asked for another price, so this one no longer counts.',
    UNKNOWN: 'We do not have that price any more. Ask for another.', NOT_ENOUGH_MONEY: 'You do not have that much.', TOO_SMALL: 'That is worth less than the smallest coin.',
    SAME_CURRENCY: 'Choose two different currencies.', PRICE_TOO_OLD: 'We have no news from the market. Try again in a moment.',
    badAmount: 'That is not an amount in that currency.', trouble: 'No answer. Try again in a moment.',
    unsure: 'No answer: we do not know whether it was done. Try again: accepting twice only exchanges once.', wait: 'One moment…',
  },
  es: {
    intro: 'Pide un precio. Durante treinta segundos es tuyo, haga lo que haga el mercado.', yourMoney: 'Tu dinero inventado', change: 'Cambiar',
    from: 'De', to: 'A', askPrice: 'Pedir precio', accept: 'Aceptar', left: s => `Vale ${s} segundos más`, over: 'Este precio ha terminado. Pide otro.',
    deal: (a, b) => `Das ${a} y recibes ${b}`, rate: (a, r, b, m) => `1 ${a} son ${r} ${b}. Nos quedamos el ${m} del precio del mercado`, done: (a, b) => `Hecho: ${a} por ${b}.`,
    TOO_LATE: 'Demasiado tarde: este precio ha terminado. Pide otro.', REPLACED: 'Has pedido otro precio, así que este ya no vale.',
    UNKNOWN: 'Ya no tenemos ese precio. Pide otro.', NOT_ENOUGH_MONEY: 'No tienes tanto.', TOO_SMALL: 'Eso vale menos que la moneda más pequeña.',
    SAME_CURRENCY: 'Elige dos monedas distintas.', PRICE_TOO_OLD: 'No tenemos noticias del mercado. Prueba en un momento.',
    badAmount: 'Eso no es una cantidad en esa moneda.', trouble: 'No hay respuesta. Prueba en un momento.',
    unsure: 'No hay respuesta: no sabemos si se ha hecho. Prueba otra vez: aceptar dos veces solo cambia una.', wait: 'Un momento…',
  },
};
const language = navigator.language.startsWith('es') ? 'es' : 'en';
const text = TEXTS[language];
const $ = id => document.getElementById(id);
document.documentElement.lang = language;
document.querySelectorAll('[data-text]').forEach(e => { e.textContent = text[e.dataset.text]; });
for (const [id, chosen] of [['sell', 'EUR'], ['buy', 'USD']]) {
  $(id).append(...['EUR', 'USD', 'GBP', 'JPY', 'KWD'].map(c => new Option(c, c, c === chosen, c === chosen)));
}

const money = (amount, currency) => new Intl.NumberFormat(language, { style: 'currency', currency }).format(amount);
const number = (value, digits) => new Intl.NumberFormat(language, { maximumSignificantDigits: digits, useGrouping: false }).format(value);
const askButton = $('ask').querySelector('button');
let customer;
let offer;
let clock;

/** `refused` is an answer; without it, nobody knows whether the bank did it. */
async function call(path, body) {
  let response;
  try {
    response = await fetch(path, body === undefined ? {} : { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    const answer = await response.json();
    if (response.ok) return answer;
    if (response.status < 500 || text[answer.reason]) {
      throw Object.assign(new Error(), { refused: true, text: text[answer.reason] ?? text.badAmount });
    }
  } catch (problem) {
    if (problem.refused) throw problem;
  }
  throw Object.assign(new Error(), { refused: false, text: text.trouble });
}

/** "1,000" is a thousand in English and one in Spanish. What can be read in two ways, or in none, is not sent. */
function amountIn(typed) {
  const [thousands, decimal] = language === 'es' ? ['.', ','] : [',', '.'];
  const grouped = new RegExp(`^\\d{1,3}(\\${thousands}\\d{3})+(\\${decimal}\\d{1,3})?$`);
  if (grouped.test(typed)) return typed.replaceAll(thousands, '').replace(decimal, '.');
  return /^\d+([.,]\d{1,3})?$/.test(typed) ? typed.replace(',', '.') : null;
}

async function showWallets() {
  const wallets = await call(`customers/${customer}/wallets`);
  $('wallets').replaceChildren(...Object.entries(wallets).map(([currency, amount]) => {
    const item = document.createElement('li');
    item.textContent = money(amount, currency);
    return item;
  }));
}

async function enter() {
  if (customer) return;
  customer = (await call('demo/customers', {})).id;
  await showWallets().catch(() => {});
}

function endOffer() {
  clearInterval(clock);
  $('offer').hidden = true;
}

/** The countdown uses this device's stopwatch, not its clock: a clock can be wrong by minutes. */
function countDown(start) {
  const left = offer.goodForMillis - (performance.now() - start);
  if (left <= 0) {
    endOffer();
    $('message').textContent = text.over;
    return;
  }
  $('time').value = left / offer.goodForMillis;
  $('left').textContent = text.left(Math.ceil(left / 1000));
}

$('ask').addEventListener('submit', async event => {
  event.preventDefault();
  if (askButton.disabled) return;
  endOffer();
  const amount = amountIn($('amount').value.trim());
  $('message').textContent = amount ? '' : text.badAmount;
  if (!amount) return;
  askButton.disabled = true;
  try {
    await enter();
    const start = performance.now();
    offer = await call('quotes', { customer, amount, sell: $('sell').value, buy: $('buy').value });
    $('deal').textContent = text.deal(money(offer.gives, offer.sell), money(offer.gets, offer.buy));
    const margin = new Intl.NumberFormat(language, { style: 'percent', maximumFractionDigits: 2 }).format(offer.marginPercent / 100);
    $('rate').textContent = text.rate(offer.sell, number(offer.rate, 10), offer.buy, margin);
    $('left').hidden = $('time').hidden = false;
    $('yes').disabled = false;
    $('offer').hidden = false;
    countDown(start);
    clock = setInterval(countDown, 200, start);
    $('yes').focus();
  } catch (problem) {
    $('message').textContent = problem.text;
  } finally {
    askButton.disabled = false;
  }
});

/** From the yes on, the price no longer runs out here: it is the bank that says. Until we know, asking for another one could be exchanging twice. */
$('yes').addEventListener('click', async () => {
  clearInterval(clock);
  $('left').hidden = $('time').hidden = true;
  $('yes').disabled = askButton.disabled = true;
  $('message').textContent = text.wait;
  try {
    const done = await call(`quotes/${offer.id}/acceptance`, {});
    endOffer();
    $('message').textContent = text.done(money(done.gave, done.sold), money(done.got, done.bought));
  } catch (problem) {
    if (!problem.refused) {
      $('message').textContent = text.unsure;
      $('yes').disabled = false;
      return;
    }
    endOffer();
    $('message').textContent = problem.text;
  }
  askButton.disabled = false;
  await showWallets().catch(() => {});
});

await enter().catch(problem => { $('message').textContent = problem.text; });
